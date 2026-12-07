#!/usr/bin/env python3
"""
Shorts pipeline: scenario text -> TTS (edge-tts) -> vertical video with burned subtitles.

Usage:
  python make_short.py scenarios/001_example.txt

Output: output/<scenario-stem>.mp4
"""

import argparse
import asyncio
import os
import re
import shutil
import subprocess
import sys
import time
from pathlib import Path

try:
    import edge_tts
except ImportError:
    sys.exit("edge-tts is not installed. Run: pip install edge-tts")

VOICE = os.environ.get("SHORTS_VOICE", "ru-RU-SvetlanaNeural")
RATE = os.environ.get("SHORTS_RATE", "+8%")
W, H, FPS = 1080, 1920, 30
BG_C0 = os.environ.get("SHORTS_BG_C0", "0x0b1020")
BG_C1 = os.environ.get("SHORTS_BG_C1", "0x2b3a67")
FONTS_DIR = Path(__file__).resolve().parent / "fonts"
FONT_FILE = FONTS_DIR / "DejaVuSans-Bold.ttf"
FONT_SIZE = int(os.environ.get("SHORTS_FONT_SIZE", "58"))

MAX_LINE_CHARS = 24
MAX_LINE_SECONDS = 1.6


def find_ffmpeg() -> str:
    exe = shutil.which("ffmpeg")
    if exe:
        return exe
    try:
        import imageio_ffmpeg

        return imageio_ffmpeg.get_ffmpeg_exe()
    except ImportError:
        pass
    sys.exit("ffmpeg not found. Run: pkg install ffmpeg  (Termux)")


async def tts_to_audio_and_cues(
    text: str, audio_path: Path, cues_path: Path
) -> list[tuple[float, float, str]]:
    communicate = edge_tts.Communicate(
        text, VOICE, rate=RATE, boundary="WordBoundary"
    )
    words = []
    with open(audio_path, "wb") as f:
        async for chunk in communicate.stream():
            if chunk["type"] == "audio":
                f.write(chunk["data"])
            elif chunk["type"] == "WordBoundary":
                words.append(
                    (chunk["offset"] / 1e7, chunk["duration"] / 1e7, chunk["text"])
                )
    if not words:
        raise RuntimeError("TTS returned no audio")

    cues = []
    start, end, buf = words[0][0], 0.0, ""
    for w_start, w_dur, w_text in words:
        buf += (" " if buf else "") + w_text
        end = w_start + w_dur
        if len(buf) >= MAX_LINE_CHARS or end - start >= MAX_LINE_SECONDS:
            cues.append((start, end, buf))
            start, buf = end, ""
    if buf:
        cues.append((start, end + 0.4, buf))

    def fmt(t: float) -> str:
        ms = int(t * 1000)
        h, ms = divmod(ms, 3600000)
        m, ms = divmod(ms, 60000)
        s, ms = divmod(ms, 1000)
        return f"{h:02d}:{m:02d}:{s:02d},{ms:03d}"

    cues_path.write_text(
        "\n".join(
            f"{i}\n{fmt(a)} --> {fmt(b)}\n{text_}\n"
            for i, (a, b, text_) in enumerate(cues, 1)
        ),
        encoding="utf-8",
    )
    return cues


def build_video(
    ffmpeg: str, audio: Path, cues: list, tmp_dir: Path, out: Path, duration: float
) -> None:
    filters = []
    for i, (start, end, text_) in enumerate(cues):
        cue_file = tmp_dir / f"cue_{i:03d}.txt"
        cue_file.write_text(text_, encoding="utf-8")
        filters.append(
            f"drawtext=fontfile={FONT_FILE}:textfile={cue_file}"
            f":fontcolor=white:borderw=6:bordercolor=black:shadowx=3:shadowy=3:shadowcolor=black"
            f":fontsize={FONT_SIZE}:x=(w-text_w)/2:y=h-{int(H * 0.24)}"
            f":enable='between(t,{start:.3f},{end:.3f})'"
        )
    cmd = [
        ffmpeg, "-y",
        "-f", "lavfi",
        "-i", f"gradients=s={W}x{H}:c0={BG_C0}:c1={BG_C1}:speed=0.015:r={FPS}:d={duration:.2f}",
        "-i", str(audio),
        "-vf", ",".join(filters),
        "-shortest",
        "-c:v", "libx264", "-preset", "veryfast", "-crf", "23",
        "-pix_fmt", "yuv420p",
        "-c:a", "aac", "-b:a", "128k",
        "-movflags", "+faststart",
        str(out),
    ]
    result = subprocess.run(cmd, capture_output=True, text=True)
    if result.returncode != 0:
        print(result.stderr[-2000:])
        sys.exit("ffmpeg failed. See the error above.")


def probe_duration(ffmpeg: str, audio: Path) -> float:
    result = subprocess.run(
        [ffmpeg, "-i", str(audio), "-f", "null", "-"],
        capture_output=True, text=True,
    )
    match = re.search(r"time=(\d+):(\d+):(\d+\.\d+)", result.stderr)
    if not match:
        return 30.0
    h, m, s = match.groups()
    return int(h) * 3600 + int(m) * 60 + float(s)


async def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("scenario", help="path to scenario .txt file")
    args = parser.parse_args()

    scenario = Path(args.scenario)
    if not scenario.exists():
        sys.exit(f"Scenario not found: {scenario}")

    text = " ".join(scenario.read_text(encoding="utf-8").split())
    if not text:
        sys.exit("Scenario file is empty.")

    stem = scenario.stem
    out_dir = Path("output")
    tmp_dir = Path(".tmp")
    out_dir.mkdir(exist_ok=True)
    tmp_dir.mkdir(exist_ok=True)

    audio = tmp_dir / f"{stem}.mp3"
    cues_path = tmp_dir / f"{stem}.srt"
    out = out_dir / f"{stem}.mp4"

    print(f"[1/3] TTS voice={VOICE} rate={RATE} ...")
    for attempt in range(1, 4):
        try:
            cues = await tts_to_audio_and_cues(text, audio, cues_path)
            break
        except Exception as error:
            if attempt == 3:
                sys.exit(
                    "TTS failed 3 times. Wait 10-15 minutes, switch network "
                    "(Wi-Fi <-> mobile data), or try another voice."
                    f"\nLast error: {error}"
                )
            print(f"      attempt {attempt} failed ({error}), retrying in 20s...")
            time.sleep(20)
    print(f"      audio: {audio.stat().st_size} bytes, cues: {len(cues)}")

    ffmpeg = find_ffmpeg()
    duration = probe_duration(ffmpeg, audio) + 0.5
    print(f"[2/3] Building video ({duration:.1f}s) ...")
    build_video(ffmpeg, audio, cues, tmp_dir, out, duration)

    print(f"[3/3] Done: {out} ({out.stat().st_size // 1024} KB)")


if __name__ == "__main__":
    asyncio.run(main())
