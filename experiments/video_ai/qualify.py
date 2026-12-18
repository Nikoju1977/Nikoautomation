#!/usr/bin/env python3
"""Developer-only offline qualification driver; not an Android inference engine."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile

UPSTREAM_COMMIT = "e31a86ce9110b11a98bd5990c329093244c2d1e3"
# Pack identity from SaientAI/saient engine/wan/MODEL_PACK_LOCK.json.
# Integrity data only, not Saient source or a license to redistribute the files.
PACK = (
    ("wan2.1_t2v_1.3B_Q4_K.gguf", 816061024,
     "65181afff758fba25cf311399ccb0638a746f8e0e6533e07a84a5a23e0c12318"),
    ("umt5-xxl-encoder-Q4_K_M.gguf", 3655145312,
     "17cf97a5bbbc60a646d6105b832b6f657ce904a8a1ad970e4b59df0c67584a40"),
    ("wan_2.1_vae.safetensors", 253815318,
     "2fc39d31359a4b0a64f55876d8ff7fa8d780956ae2cb13463b0223e15148976b"),
)
WIDTH, HEIGHT, FRAMES, FPS = 416, 240, 17, 8


class QualificationError(RuntimeError):
    pass


def verify_pack(root):
    root = root.resolve(strict=True)
    paths = []
    for name, size, expected in PACK:
        p = root / name
        if p.is_symlink() or not p.is_file():
            raise QualificationError(f"modèle absent ou lien non autorisé : {name}")
        if p.stat().st_size != size:
            raise QualificationError(f"taille incorrecte : {name}")
        with p.open("rb") as f:
            if hashlib.file_digest(f, "sha256").hexdigest() != expected:
                raise QualificationError(f"SHA-256 incorrect : {name}")
        paths.append(p)
    return paths


def generation_command(cli, models, prompt):
    diffusion, text, vae = models
    return [str(cli), "-M", "vid_gen", "--diffusion-model", str(diffusion),
            "--t5xxl", str(text), "--vae", str(vae), "-p", prompt,
            "--cfg-scale", "6", "--sampling-method", "euler", "--flow-shift", "8",
            "--steps", "8", "-s", "12345", "-W", str(WIDTH), "-H", str(HEIGHT),
            "--video-frames", str(FRAMES), "--output-begin-idx", "0",
            "-o", "frame_%03d.png"]


def check_frame_set(root):
    expected = {f"frame_{i:03}.png" for i in range(FRAMES)}
    files = list(root.glob("frame_*.png"))
    if {p.name for p in files} != expected or any(
        p.is_symlink() or not p.is_file() or p.stat().st_size == 0 for p in files
    ):
        raise QualificationError("17 images PNG non vides et consécutives attendues")


def encode_frames(root, output):
    check_frame_set(root)
    subprocess.run(["ffmpeg", "-nostdin", "-v", "error", "-n",
                    "-framerate", str(FPS), "-start_number", "0",
                    "-i", "frame_%03d.png", "-frames:v", str(FRAMES),
                    "-c:v", "libx264", "-pix_fmt", "yuv420p",
                    "-movflags", "+faststart", str(output.resolve())],
                   cwd=root, check=True, timeout=120)


def verify_video(output):
    probe = subprocess.run(["ffprobe", "-v", "error", "-select_streams", "v:0",
                            "-count_frames", "-show_entries",
                            "stream=codec_name,width,height,avg_frame_rate,nb_read_frames",
                            "-of", "json", str(output)],
                           capture_output=True, text=True, check=True, timeout=120)
    streams = json.loads(probe.stdout).get("streams", [])
    if len(streams) != 1:
        raise QualificationError("une piste vidéo attendue")
    s = streams[0]
    if (s.get("width"), s.get("height")) != (WIDTH, HEIGHT):
        raise QualificationError("dimensions incorrectes")
    if s.get("codec_name") != "h264" or s.get("avg_frame_rate") != f"{FPS}/1":
        raise QualificationError("format H264 ou cadence incorrecte")
    if s.get("nb_read_frames") != str(FRAMES):
        raise QualificationError("nombre de frames incorrect")
    decoded = subprocess.run(["ffmpeg", "-nostdin", "-v", "error", "-i", str(output),
                              "-map", "0:v:0", "-f", "framemd5", "-"],
                             capture_output=True, text=True, check=True, timeout=120)
    checksums = [line.rsplit(",", 1)[-1].strip() for line in decoded.stdout.splitlines()
                 if line and not line.startswith("#")]
    if len(checksums) != FRAMES or len(set(checksums)) < 2:
        raise QualificationError("frames statiques ou décodage incomplet")
    return {"frames": FRAMES, "fps": FPS, "width": WIDTH, "height": HEIGHT,
            "distinct_frames": len(set(checksums)), "codec": "h264"}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--models", type=Path, required=True)
    parser.add_argument("--cli", type=Path, required=True,
                        help="Trusted local sd-cli binary compiled by the developer")
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--prompt", required=True)
    parser.add_argument("--timeout", type=int, default=3600)
    args = parser.parse_args()
    if not args.prompt.strip() or len(args.prompt) > 2000 or args.timeout < 1:
        parser.error("prompt non vide (2000 caractères maximum) et délai positif requis")
    output = args.output.resolve()
    try:
        if output.suffix.lower() != ".mp4" or output.exists() or not output.parent.is_dir():
            raise QualificationError("MP4 inédit dans un dossier existant requis")
        cli = args.cli.resolve(strict=True)
        if not cli.is_file() or not os.access(cli, os.X_OK):
            raise QualificationError("binaire local sd-cli exécutable requis")
        for prog in ("ffmpeg", "ffprobe"):
            if not shutil.which(prog):
                raise QualificationError(f"{prog} absent")
        models = verify_pack(args.models)
        # Work in private staging; refuse partial outputs and overwrites. No network or shell.
        with tempfile.TemporaryDirectory(prefix="niko-wan-", dir=output.parent) as tmp:
            root = Path(tmp)
            subprocess.run(generation_command(cli, models, args.prompt), cwd=root,
                           check=True, timeout=args.timeout)
            staged = root / "verified.mp4"
            encode_frames(root, staged)
            result = verify_video(staged)
            # Atomic publication without replacing a pre-existing path (same filesystem).
            os.link(staged, output)
        print(json.dumps({"status": "media_checks_passed", **result,
                          "output": str(output), "target_upstream": UPSTREAM_COMMIT,
                          "warning": "Not proof of AI provenance or Android compatibility; review visually."}))
        return 0
    except (OSError, QualificationError, ValueError, subprocess.SubprocessError) as e:
        print(f"Qualification interrompue : {e}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
