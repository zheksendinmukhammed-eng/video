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

VOICE_CHAIN = [
    v.strip()
    for v in os.environ.get(
        "SHORTS_VOICE", "ru-RU-DmitryNeural,ru-RU-SvetlanaNeural"
    ).split(",")
    if v.strip()
]
RATE = os.environ.get("SHORTS_RATE", "+12%")
PITCH = os.environ.get("SHORTS_PITCH", "-2Hz")
W, H, FPS = 1080, 1920, 30
BG_COLORS = [
    os.environ.get("SHORTS_BG_C0", "0x0b1020"),
    os.environ.get("SHORTS_BG_C1", "0x2b3a67"),
    os.environ.get("SHORTS_BG_C2", "0x0f2027"),
    os.environ.get("SHORTS_BG_C3", "0x3a1c4f"),
    os.environ.get("SHORTS_BG_C4", "0x1b3a4b"),
]
BG_SPEED = os.environ.get("SHORTS_BG_SPEED", "0.02")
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


async def tts_one_attempt(
    text: str, voice: str, audio_path: Path
) -> list[tuple[float, float, str]]:
    communicate = edge_tts.Communicate(
        text, voice, rate=RATE, pitch=PITCH, boundary="WordBoundary"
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
        raise RuntimeError(f"voice {voice}: no audio")
    return words


def words_to_cues(words: list[tuple[float, float, str]]) -> list[tuple[float, float, str]]:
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

    return cues


def write_srt(cues_path: Path, cues: list[tuple[float, float, str]]) -> None:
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
    bg = (
        f"gradients=s={W}x{H}:nb_colors=5"
        f":c0={BG_COLORS[0]}:c1={BG_COLORS[1]}:c2={BG_COLORS[2]}"
        f":c3={BG_COLORS[3]}:c4={BG_COLORS[4]}"
        f":speed={BG_SPEED}:x0={int(W * 0.1)}:y0=0:x1={int(W * 0.9)}:y1={H}"
        f":r={FPS}:d={duration:.2f}"
    )
    motion = (
        f"zoompan=z='min(1.0+0.00035*in,1.15)':d=1"
        f":x='iw/2-(iw/zoom/2)':y='ih/2-(ih/zoom/2)'"
        f":s={W}x{H}:fps={FPS}"
    )
    texture = "noise=alls=6:allf=t+u,vignette=PI/4.5"
    pre_filters = f"{motion},{texture},"
    cmd = [
        ffmpeg, "-y",
        "-f", "lavfi",
        "-i", bg,
        "-i", str(audio),
        "-vf", pre_filters + ",".join(filters),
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

    print(f"[1/3] TTS chain={VOICE_CHAIN} rate={RATE} pitch={PITCH} ...")
    cues = None
    for attempt in range(1, 5):
        voice = VOICE_CHAIN[(attempt - 1) % len(VOICE_CHAIN)]
        try:
            cues = words_to_cues(await tts_one_attempt(text, voice, audio))
            break
        except Exception as error:
            if attempt == 4:
                sys.exit(
                    "TTS failed 4 times. Wait 10-15 minutes, switch network "
                    "(Wi-Fi <-> mobile data), or set SHORTS_VOICE to another voice."
                    f"\nLast error: {error}"
                )
            print(f"      attempt {attempt} ({voice}) failed: {error}; retry in 15s...")
            time.sleep(15)
    print(f"      audio: {audio.stat().st_size} bytes, cues: {len(cues)}")

    ffmpeg = find_ffmpeg()
    duration = probe_duration(ffmpeg, audio) + 0.5
    print(f"[2/3] Building video ({duration:.1f}s) ...")
    build_video(ffmpeg, audio, cues, tmp_dir, out, duration)
    write_srt(cues_path, cues)

    print(f"[3/3] Done: {out} ({out.stat().st_size // 1024} KB)")


if __name__ == "__main__":
    asyncio.run(main())
