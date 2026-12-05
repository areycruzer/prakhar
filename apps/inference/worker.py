"""Optional offline observations. No persistent identities or outbound media."""

import argparse
import json
import math
import os
import re
import tempfile
from fractions import Fraction
from hashlib import sha256
from pathlib import Path
from urllib.request import urlopen

BASE = Path(__file__).resolve().parent
ROOT = BASE / "local-data"
PACK = ROOT / "model"
INPUT = ROOT / "input"
MANIFEST = json.loads((BASE / "checkpoint.json").read_text())
LABELS = {0: "person", 32: "sports ball"}
MAX_BYTES = 256 * 1024 * 1024


def local_file(folder, name):
    if not re.fullmatch(r"[a-zA-Z0-9][a-zA-Z0-9_.-]{0,119}", name):
        raise ValueError("Use a basename inside local-data")
    path = folder / name
    if path.resolve() != path or path.is_symlink() or folder not in (PACK, INPUT):
        raise ValueError("Linked or external files are unsupported")
    return path


def video_path(name):
    path = local_file(INPUT, name)
    if (
        path.suffix.lower() not in {".mp4", ".mov", ".webm"}
        or not path.is_file()
        or path.stat().st_nlink != 1
        or not 0 < path.stat().st_size <= MAX_BYTES
    ):
        raise ValueError("Expected a local MP4, MOV or WebM up to 256 MiB")
    return path


def verify(path, size, checksum):
    if not path.is_file() or path.stat().st_size != size:
        raise ValueError("Checkpoint missing or incomplete. Run prepare")
    digest = sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            digest.update(chunk)
    if digest.hexdigest() != checksum:
        raise ValueError("Checkpoint digest mismatch")


def checkpoint(fetch=False):
    for name, (size, digest) in MANIFEST["files"].items():
        path = local_file(PACK, name)
        if fetch and not path.exists():
            path.parent.mkdir(parents=True, exist_ok=True)
            url = f"https://huggingface.co/{MANIFEST['repo']}/resolve/{MANIFEST['revision']}/{name}"
            with tempfile.NamedTemporaryFile(dir=PACK, delete=False) as buf:
                temp = Path(buf.name)
            try:
                with urlopen(url, timeout=30) as source, temp.open("wb") as dest:
                    if not source.geturl().startswith("https://"):
                        raise ValueError("Untrusted checkpoint redirect")
                    while chunk := source.read(1024 * 1024):
                        if dest.tell() + len(chunk) > size:
                            raise ValueError("Model exceeds manifest size")
                        dest.write(chunk)
                verify(temp, size, digest)
                temp.replace(path)
            finally:
                temp.unlink(missing_ok=True)
        verify(path, size, digest)
    if {x.name for x in PACK.iterdir()} != set(MANIFEST["files"]):
        raise ValueError("Only manifest files are allowed in the model directory")


def timestamp_ms(pts, base, first, previous):
    if pts is None or base is None or base <= 0:
        raise ValueError("A presentation timestamp and time base are required")
    current = Fraction(pts) * Fraction(base)
    if previous is not None and current <= previous:
        raise ValueError("Expected increasing presentation timestamps")
    return current, round(
        float((current - (first if first is not None else current)) * 1000), 3
    )


def geometry(box, score, label, width, height, threshold):
    if label not in LABELS or not math.isfinite(score) or not threshold <= score <= 1:
        return None
    if len(box) != 4 or not all(math.isfinite(v) for v in box):
        return None
    x1, y1, x2, y2 = [
        round(min(max(0, v), bound), 3)
        for v, bound in zip(box, (width, height, width, height))
    ]
    if x2 <= x1 or y2 <= y1:
        return None
    return {
        "label": LABELS[label],
        "bbox_xyxy_px": [x1, y1, x2, y2],
        "confidence": round(score, 5),
    }


def observed_tracks(tracks, index):
    result = []
    for track in tracks:
        data = track.last_detection.data
        if data["frame"] == index and track.id is not None:
            result.append({"track_id": int(track.id), **data["geometry"]})
    return result


def run(name, limit, threshold):
    path = video_path(name)
    checkpoint()
    os.environ.update(
        HF_HUB_OFFLINE="1",
        TRANSFORMERS_OFFLINE="1",
        HF_HUB_DISABLE_TELEMETRY="1",
        HF_HUB_DISABLE_IMPLICIT_TOKEN="1",
        HF_HUB_DISABLE_PROGRESS_BARS="1",
    )
    import av
    import numpy as np
    import torch
    from norfair import Detection, Tracker
    from transformers import RTDetrForObjectDetection, RTDetrImageProcessor

    processor = RTDetrImageProcessor.from_pretrained(str(PACK), local_files_only=True)
    model = RTDetrForObjectDetection.from_pretrained(
        str(PACK), local_files_only=True, use_safetensors=True
    ).eval()
    if any(model.config.id2label[k] != v for k, v in LABELS.items()):
        raise ValueError("Unexpected model class mapping")
    tracker = Tracker(
        distance_function="iou", distance_threshold=0.7, initialization_delay=0
    )
    frames = []
    first = previous = None
    fmt = "matroska" if path.suffix.lower() == ".webm" else "mov"
    with (
        path.open("rb") as f,
        av.open(
            f, mode="r", format=fmt, options={"protocol_whitelist": "none"}
        ) as video,
        torch.inference_mode(),
    ):
        stream = video.streams.video[0]
        width, height = stream.width, stream.height
        if not 0 < width * height <= 1920 * 1080:
            raise ValueError("Unsupported dimensions")
        for i, frame in enumerate(video.decode(stream)):
            if (frame.width, frame.height) != (width, height):
                raise ValueError("Frame dimensions changed")
            current, ms = timestamp_ms(frame.pts, frame.time_base, first, previous)
            if first is None:
                first = current
            previous = current
            outputs = model(**processor(images=frame.to_image(), return_tensors="pt"))
            raw = processor.post_process_object_detection(
                outputs, threshold=threshold, target_sizes=[(height, width)]
            )[0]
            detections = []
            for box, score, label in zip(
                raw["boxes"].tolist(), raw["scores"].tolist(), raw["labels"].tolist()
            ):
                obj = geometry(box, score, label, width, height, threshold)
                if obj:
                    detections.append(
                        Detection(
                            points=np.array(obj["bbox_xyxy_px"], dtype=float).reshape(
                                2, 2
                            ),
                            label=obj["label"],
                            data={"frame": i, "geometry": obj},
                        )
                    )
            tracks = tracker.update(detections=detections)
            frames.append(
                {
                    "frame": i,
                    "timestamp_ms": ms,
                    "observations": observed_tracks(tracks, i),
                }
            )
            if len(frames) >= limit:
                break
    if not frames:
        raise ValueError("No decodable video frames")
    return {
        "schema": "prakhar.geometry.v1",
        "benchmark": "unverified",
        "review_required": True,
        "checkpoint_revision": MANIFEST["revision"],
        "width_px": width,
        "height_px": height,
        "threshold": threshold,
        "frame_limit": limit,
        "frames": frames,
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    commands.add_parser("prepare", help="Download and verify the pinned model only")
    detect = commands.add_parser(
        "run", help="Use a video basename under local-data/input"
    )
    detect.add_argument("video")
    detect.add_argument("--frames", type=int, default=60)
    detect.add_argument("--threshold", type=float, default=0.5)
    args = parser.parse_args()
    try:
        if args.command == "prepare":
            checkpoint(fetch=True)
            result = {"prepared": True, "revision": MANIFEST["revision"]}
        else:
            if not 1 <= args.frames <= 600 or not 0.05 <= args.threshold <= 1:
                raise ValueError("Invalid frame or threshold bound")
            result = run(args.video, args.frames, args.threshold)
        print(json.dumps(result, allow_nan=False, separators=(",", ":")))
    except (
        ValueError,
        ImportError,
        OSError,
        RuntimeError,
        IndexError,
        KeyError,
    ) as exc:
        print(
            json.dumps(
                {
                    "error": type(exc).__name__,
                    "hint": "Check runtime, model pack and input restrictions",
                }
            )
        )
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
