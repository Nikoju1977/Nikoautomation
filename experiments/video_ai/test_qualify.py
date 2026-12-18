"""Qualification tests: synthetic FFmpeg fixtures, not AI output."""
import hashlib
import pathlib
import shutil
import subprocess
import tempfile
import unittest
from unittest.mock import patch

import qualify as q


class PackTests(unittest.TestCase):
    def test_hash_and_size(self):
        with tempfile.TemporaryDirectory() as d:
            root = pathlib.Path(d)
            p = root / "model.gguf"
            data = b"test-only"
            p.write_bytes(data)
            lock = (("model.gguf", len(data), hashlib.sha256(data).hexdigest()),)
            with patch.object(q, "PACK", lock):
                self.assertEqual(q.verify_pack(root), [p])
                p.write_bytes(b"TEST-ONLY")
                with self.assertRaisesRegex(q.QualificationError, "SHA"):
                    q.verify_pack(root)
                p.write_bytes(b"x")
                with self.assertRaisesRegex(q.QualificationError, "taille"):
                    q.verify_pack(root)
                p.unlink()
                with self.assertRaisesRegex(q.QualificationError, "absent"):
                    q.verify_pack(root)

    def test_profile_fixed_and_prompt_single_argument(self):
        prompt = 'a crane shot; "no shell"'
        cmd = q.generation_command(pathlib.Path("/trusted/sd-cli"),
                                   list(map(pathlib.Path, ["/m/d", "/m/t", "/m/v"])), prompt)
        self.assertEqual(cmd[cmd.index("-p") + 1], prompt)
        self.assertEqual(cmd[cmd.index("--video-frames") + 1], "17")
        self.assertEqual(cmd[cmd.index("-o") + 1], "frame_%03d.png")
        self.assertEqual(cmd[cmd.index("--output-begin-idx") + 1], "0")

    def test_missing_frame_rejected(self):
        with tempfile.TemporaryDirectory() as d:
            root = pathlib.Path(d)
            for i in range(16):
                (root / f"frame_{i:03}.png").write_bytes(b"fixture")
            with self.assertRaisesRegex(q.QualificationError, "17"):
                q.check_frame_set(root)


@unittest.skipUnless(shutil.which("ffmpeg") and shutil.which("ffprobe"), "FFmpeg required")
class MediaTests(unittest.TestCase):
    def make_frames(self, root, source, count=17):
        subprocess.run(["ffmpeg", "-nostdin", "-v", "error", "-f", "lavfi",
                        "-i", source, "-frames:v", str(count), "-threads", "1",
                        "-start_number", "0", str(root / "frame_%03d.png")], check=True)

    def test_motion_export_and_validation(self):
        with tempfile.TemporaryDirectory() as d:
            root = pathlib.Path(d)
            self.make_frames(root, "testsrc2=size=416x240:rate=8")
            output = root / "output.mp4"
            q.encode_frames(root, output)
            self.assertEqual(q.verify_video(output)["frames"], 17)
            self.assertGreater(q.verify_video(output)["distinct_frames"], 1)

    def test_static_rejected(self):
        with tempfile.TemporaryDirectory() as d:
            root = pathlib.Path(d)
            self.make_frames(root, "color=black:size=416x240:rate=8")
            output = root / "output.mp4"
            q.encode_frames(root, output)
            with self.assertRaisesRegex(q.QualificationError, "statiques"):
                q.verify_video(output)

    def test_bad_dimensions_rejected(self):
        with tempfile.TemporaryDirectory() as d:
            root = pathlib.Path(d)
            self.make_frames(root, "testsrc2=size=320x240:rate=8")
            output = root / "output.mp4"
            q.encode_frames(root, output)
            with self.assertRaisesRegex(q.QualificationError, "dimensions"):
                q.verify_video(output)


if __name__ == "__main__":
    unittest.main()
