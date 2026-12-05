# Optional laptop video worker

This CPU baseline uses [PekingU RT-DETR R18](https://huggingface.co/PekingU/rtdetr_r18vd/tree/ac77a11ff0170a41b771c03264987f8ce2b0d753) for COCO person and sports-ball detections. [Norfair 2.3.0](https://github.com/tryolabs/norfair/blob/v2.3.0/norfair/distances.py#L348-L393) links boxes by intersection over union. An ID lasts only for the clip. It cannot identify an athlete, confirm possession or adjudicate an event.

**Benchmark unverified.** Unit tests cover the adapter with synthetic values. A smoke test ran the pinned checkpoint on six frames from a synthetic video. It returned person observations with clip-local IDs. Venue accuracy, throughput and performance on athlete recordings need validation.

## Prepare once on a laptop

From this directory, create a Python 3.12 environment. Installation needs package access. Only the explicit worker preparation command downloads the model. It obtains three files from a fixed revision and checks their sizes and SHA-256 digests against [checkpoint.json](checkpoint.json). The weights are approximately 81 MB. PyTorch and the other runtime packages are considerably larger.

```sh
uv venv --python 3.12
uv pip install --torch-backend=cpu -r requirements.txt
mkdir -p local-data/input
.venv/bin/python worker.py prepare
```

Use a permitted local clip. Place it directly in `local-data/input` under a simple filename. Run offline from the same directory.

```sh
.venv/bin/python worker.py run practice.mp4 --frames 60 --threshold 0.5 > evidence.json
```

The worker accepts MP4, MOV or WebM up to 256 MiB and 2,073,600 pixels per frame. Only a basename is accepted. Linked inputs, URLs and playlist formats are rejected. The frame cap is 1–600 and the score threshold is 0.05–1. Treat media as trusted local input. The decoder runs in the current process. No server, remote media loading, tracking embeddings or database writes are involved.

## Read the output

A successful run emits a single JSON object with schema `prakhar.geometry.v1`, review and benchmark flags, checkpoint revision, source dimensions, threshold, frame limit and frames. Each frame has a zero-based `frame`, `timestamp_ms` relative to the first presentation timestamp, and `observations`. The worker uses the source time base and rejects missing or non-increasing timestamps. It never estimates elapsed time from a nominal frame rate.

Each observation contains a clip-local `track_id`, `label` of `person` or `sports ball`, `confidence`, and `bbox_xyxy_px` with left, top, right and bottom source pixels. Coordinates refer to the decoded frame before any display rotation. Predictions without a matching detection are omitted. Empty observations describe a frame with no retained detections. Treat geometry and timing as potentially sensitive even without names. Keep the resulting JSON private.

Run `python3 -B -m unittest -v test_worker` without optional packages or weights. The [model card](https://huggingface.co/PekingU/rtdetr_r18vd/blob/ac77a11ff0170a41b771c03264987f8ce2b0d753/README.md) lists Apache-2.0. Norfair lists [BSD-3-Clause](https://github.com/tryolabs/norfair/blob/v2.3.0/pyproject.toml). Footage permissions and packaging obligations for installed dependencies are separate.
