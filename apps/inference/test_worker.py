import json
import unittest
from fractions import Fraction
from hashlib import sha256
from pathlib import Path
from tempfile import TemporaryDirectory
from types import SimpleNamespace
from unittest.mock import patch

import worker


class AdapterTests(unittest.TestCase):
    def test_relative_pts_variable_rate(self):
        base = Fraction(1, 90000)
        first, zero = worker.timestamp_ms(90000, base, None, None)
        second, t1 = worker.timestamp_ms(93003, base, first, first)
        _, t2 = worker.timestamp_ms(99009, base, first, second)
        self.assertEqual(json.loads(json.dumps([zero, t1, t2])), [0, 33.367, 100.1])
        for pts in [None, 90000, 88000]:
            with self.assertRaises(ValueError):
                worker.timestamp_ms(pts, base, first, first)

    def test_clamp_and_reject(self):
        good = worker.geometry([-1, 2, 36, 100], 0.84, 32, 30, 80, 0.5)
        self.assertEqual(
            good,
            {
                "label": "sports ball",
                "confidence": 0.84,
                "bbox_xyxy_px": [0, 2, 30, 80],
            },
        )
        for box, score, label in [
            ([1, 1, 2, 2], 0.1, 0),
            ([1, 1, 2, 2], 0.8, 3),
            ([1, 1, 1, 2], 0.8, 0),
            ([1, 1, float("nan"), 2], 0.8, 0),
            ([1, 1, 2, 2], float("inf"), 0),
        ]:
            self.assertIsNone(worker.geometry(box, score, label, 20, 20, 0.5))

    def test_unmatched_tracks_have_no_geometry(self):
        box = worker.geometry([1, 1, 2, 2], 0.8, 0, 20, 20, 0.5)
        t = SimpleNamespace(
            id=2, last_detection=SimpleNamespace(data={"frame": 1, "geometry": box})
        )
        self.assertEqual(worker.observed_tracks([t], 1), [{"track_id": 2, **box}])
        self.assertEqual(worker.observed_tracks([t], 2), [])

    def test_restricted_inputs(self):
        with TemporaryDirectory() as tmp:
            root = Path(tmp).resolve()
            with patch.object(worker, "INPUT", root):
                source = root / "clip.mov"
                source.write_bytes(b"placeholder")
                (root / "alias.mov").symlink_to(source)
                self.assertEqual(worker.video_path("clip.mov"), source)
                for name in (
                    "alias.mov",
                    "../clip.mov",
                    str(source),
                    "https://host/x.mp4",
                    "stream.m3u8",
                ):
                    with self.assertRaises(ValueError):
                        worker.video_path(name)

    def test_no_implicit_download_or_unverified_files(self):
        with TemporaryDirectory() as tmp, patch.object(worker, "urlopen") as network:
            root = Path(tmp).resolve()
            manifest = {"files": {"config.json": [2, sha256(b"{}").hexdigest()]}}
            with (
                patch.object(worker, "PACK", root),
                patch.object(worker, "MANIFEST", manifest),
            ):
                with self.assertRaises(ValueError):
                    worker.checkpoint()
                path = root / "config.json"
                path.write_bytes(b"[]")
                with self.assertRaises(ValueError):
                    worker.checkpoint()
                path.write_bytes(b"{}")
                worker.checkpoint()
                (root / "custom.py").write_bytes(b"x")
                with self.assertRaises(ValueError):
                    worker.checkpoint()
            network.assert_not_called()


if __name__ == "__main__":
    unittest.main()
