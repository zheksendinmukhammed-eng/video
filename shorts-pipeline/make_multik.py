#!/usr/bin/env python3
"""
Multik pipeline: scenario with scenes -> per-scene TTS -> scene visuals
(AI images or video clips) -> one vertical Short with subtitles and optional
background music.

Scenario format (scenes separated by a line with three dashes):
    Scene one text...
    ---
    Scene two text...

Visuals: frames/<scenario-stem>.urls  (one line per scene)
Each line: URL (http/https) or local path to .jpg/.png/.mp4.
Missing file / GRADIENT line -> animated gradient fallback.

Optional background music: put any .mp3 into music/.

Usage:
  python3 make_multik.py scenarios/005_time.txt
"""

import asyncio
import os
import random
import re
import shutil
import subprocess
import sys
import time
import urllib.request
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
RATE = os.environ.get("SHORTS_RATE", "+10%")
PITCH = os.environ.get("SHORTS_PITCH", "-2Hz")


def scene_mood(text: str) -> tuple[str, str]:
    """Subtle per-scene delivery changes for more emotional narration."""
    if text.rstrip().endswith("!"):
        return "+18%", "-4Hz"  # intense
    if "?" in text:
        return "+4%", "+3Hz"  # curious, softer
    if "..." in text:
        return "-6%", "-4Hz"  # slow, heavy
    return "+10%", "-2Hz"  # neutral


def pick_voice() -> str:
    """Probe voices once; the first that answers narrates the whole video."""
    probe_path = Path(".tmp") / "voice_probe.mp3"
    probe_path.parent.mkdir(exist_ok=True)
    for voice in VOICE_CHAIN:
        try:
            asyncio.run(tts_once("Проверка голоса.", voice, probe_path, RATE, PITCH))
            return voice
        except Exception as error:  # noqa: BLE001
            print(f"      voice {voice} unavailable: {error}")
            time.sleep(5)
    sys.exit("No TTS voice available. Try again in 10-15 minutes.")


W, H, FPS = 1080, 1920, 30
FONT_FILE = Path(__file__).resolve().parent / "fonts" / "DejaVuSans-Bold.ttf"
FONT_SIZE = int(os.environ.get("SHORTS_FONT_SIZE", "58"))
PAD_TAIL = 0.5

BG_COLORS = [
    os.environ.get("SHORTS_BG_C0", "0x0b1020"),
    os.environ.get("SHORTS_BG_C1", "0x2b3a67"),
    os.environ.get("SHORTS_BG_C2", "0x0f2027"),
    os.environ.get("SHORTS_BG_C3", "0x3a1c4f"),
    os.environ.get("SHORTS_BG_C4", "0x1b3a4b"),
]
BG_SPEED = os.environ.get("SHORTS_BG_SPEED", "0.02")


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


def download(url: str, dst: Path) -> None:
    print(f"      downloading {url[:70]}...")
    req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
    with urllib.request.urlopen(req, timeout=120) as r, open(dst, "wb") as f:
        f.write(r.read())


async def tts_once(text: str, voice: str, audio_path: Path, rate: str, pitch: str):
    words = []
    communicate = edge_tts.Communicate(
        text, voice, rate=rate, pitch=pitch, boundary="WordBoundary"
    )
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


def tts_scene(text: str, audio_path: Path, voice: str):
    rate, pitch = scene_mood(text)
    last_error = None
    for _attempt in range(3):
        try:
            return asyncio.run(tts_once(text, voice, audio_path, rate, pitch))
        except Exception as error:  # noqa: BLE001
            last_error = error
            print(f"      TTS failed: {error}; retry in 8s...")
            time.sleep(8)
    raise RuntimeError(f"TTS failed: {last_error}")


def words_to_cues(words):
    cues = []
    start, end, buf = words[0][0], 0.0, ""
    for w_start, w_dur, w_text in words:
        buf += (" " if buf else "") + w_text
        end = w_start + w_dur
        if len(buf) >= 24 or end - start >= 1.6:
            cues.append((start, end, buf))
            start, buf = end, ""
    if buf:
        cues.append((start, end + 0.4, buf))
    return cues


def probe_duration(ffmpeg: str, path: Path) -> float:
    result = subprocess.run(
        [ffmpeg, "-i", str(path), "-f", "null", "-"], capture_output=True, text=True
    )
    match = None
    for match in re.finditer(r"time=(\d+):(\d+):(\d+\.\d+)", result.stderr):
        pass
    if not match:
        return 0.0
    h, m, s = match.groups()
    return int(h) * 3600 + int(m) * 60 + float(s)


def drawtext_filters(cues, tmp_dir: Path) -> str:
    filters = []
    for i, (start, end, text_) in enumerate(cues):
        cue_file = tmp_dir / f"cue_{i:03d}.txt"
        cue_file.write_text(text_, encoding="utf-8")
        filters.append(
            f"drawtext=fontfile={FONT_FILE}:textfile={cue_file}"
            f":fontcolor=white:borderw=6:bordercolor=black"
            f":shadowx=3:shadowy=3:shadowcolor=black"
            f":fontsize={FONT_SIZE}:x=(w-text_w)/2:y=h-{int(H * 0.24)}"
            f":enable='between(t,{start:.3f},{end:.3f})'"
        )
    return ",".join(filters)


def build_scene_clip(
    ffmpeg: str,
    asset: Path | None,
    scene_index: int,
    cues,
    audio: Path,
    duration: float,
    tmp_dir: Path,
    out: Path,
) -> None:
    subs = drawtext_filters(cues, tmp_dir)
    if asset and asset.suffix.lower() == ".mp4":
        in_args = ["-stream_loop", "-1", "-i", str(asset)]
        visual = (
            f"scale={W}:{H}:force_original_aspect_ratio=increase,"
            f"crop={W}:{H},setsar=1"
        )
    elif asset:
        in_args = ["-loop", "1", "-i", str(asset)]
        visual = (
            f"scale={W}:{H}:force_original_aspect_ratio=increase,"
            f"crop={W}:{H},setsar=1,"
            f"zoompan=z='min(1.0+0.00030*in,1.12)':d=1"
            f":x='iw/2-(iw/zoom/2)':y='ih/2-(ih/zoom/2)':s={W}x{H}:fps={FPS}"
        )
    else:
        in_args = [
            "-f", "lavfi", "-i",
            f"gradients=s={W}x{H}:nb_colors=5"
            f":c0={BG_COLORS[0]}:c1={BG_COLORS[1]}:c2={BG_COLORS[2]}"
            f":c3={BG_COLORS[3]}:c4={BG_COLORS[4]}"
            f":speed={BG_SPEED}:r={FPS}:d={duration:.2f}",
        ]
        visual = (
            f"zoompan=z='min(1.0+0.00030*in,1.12)':d=1"
            f":x='iw/2-(iw/zoom/2)':y='ih/2-(ih/zoom/2)':s={W}x{H}:fps={FPS},"
            f"noise=alls=6:allf=t+u,vignette=PI/4.5"
        )

    cmd = [
        ffmpeg, "-y",
        *in_args,
        "-i", str(audio),
        "-t", f"{duration:.2f}",
        "-vf", f"{visual},{subs}",
        "-r", str(FPS),
        "-c:v", "libx264", "-preset", "veryfast", "-crf", "23",
        "-pix_fmt", "yuv420p",
        "-c:a", "aac", "-b:a", "128k", "-ar", "44100",
        "-shortest",
        str(out),
    ]
    result = subprocess.run(cmd, capture_output=True, text=True)
    if result.returncode != 0:
        print(result.stderr[-1500:])
        sys.exit(f"ffmpeg failed on scene {scene_index + 1}")


def concat_clips(ffmpeg: str, clips: list[Path], out: Path) -> None:
    list_file = out.parent / (out.stem + "_list.txt")
    list_file.write_text(
        "".join(f"file '{c.resolve()}'\n" for c in clips), encoding="utf-8"
    )
    result = subprocess.run(
        [ffmpeg, "-y", "-f", "concat", "-safe", "0", "-i", str(list_file),
         "-c", "copy", str(out)],
        capture_output=True, text=True,
    )
    if result.returncode != 0:
        print(result.stderr[-1500:])
        sys.exit("ffmpeg failed on concat")


def mix_music(ffmpeg: str, final: Path, music: Path, out: Path) -> None:
    cmd = [
        ffmpeg, "-y",
        "-i", str(final),
        "-stream_loop", "-1", "-i", str(music),
        "-filter_complex",
        f"[1:a]volume={MUSIC_VOLUME}[m];[0:a][m]amix=inputs=2:duration=first"
        ":dropout_transition=0[a]",
        "-map", "0:v", "-map", "[a]",
        "-c:v", "copy", "-c:a", "aac", "-b:a", "160k",
        "-shortest",
        str(out),
    ]
    result = subprocess.run(cmd, capture_output=True, text=True)
    if result.returncode != 0:
        print(result.stderr[-1500:])
        sys.exit("ffmpeg failed on music mix")


def main() -> None:
    if len(sys.argv) < 2:
        sys.exit("usage: python3 make_multik.py scenarios/<name>.txt")
    scenario = Path(sys.argv[1])
    if not scenario.exists():
        sys.exit(f"Scenario not found: {scenario}")

    stem = scenario.stem
    tmp_dir = Path(".tmp") / stem
    out_dir = Path("output")
    clips_dir = tmp_dir / "clips"
    assets_dir = tmp_dir / "assets"
    for d in (tmp_dir, out_dir, clips_dir, assets_dir):
        d.mkdir(parents=True, exist_ok=True)

    scenes = [
        " ".join(block.split())
        for block in scenario.read_text(encoding="utf-8").split("\n---\n")
        if block.strip()
    ]
    if not scenes:
        sys.exit("Scenario is empty.")

    urls_file = Path("frames") / f"{stem}.urls"
    sources = []
    if urls_file.exists():
        sources = [
            line.strip()
            for line in urls_file.read_text(encoding="utf-8").splitlines()
            if line.strip() and not line.strip().startswith("#")
        ]

    ffmpeg = find_ffmpeg()

    narrator = pick_voice()
    print(f"[voice] narrator: {narrator}")

    clips = []
    offset = 0.0
    for i, text in enumerate(scenes):
        print(f"[scene {i + 1}/{len(scenes)}] {text[:50]}...")
        audio = assets_dir / f"scene_{i:02d}.mp3"
        words = tts_scene(text, audio, narrator)
        cues = words_to_cues(words)
        speech = probe_duration(ffmpeg, audio)
        duration = speech + PAD_TAIL

        asset = None
        if sources:
            src = sources[i % len(sources)]
            if src.upper() != "GRADIENT":
                if Path(src).exists():
                    asset = Path(src)
                elif src.startswith("http"):
                    asset = assets_dir / f"scene_{i:02d}{'.mp4' if '.mp4' in src.lower() else '.jpg'}"
                    try:
                        download(src, asset)
                    except Exception as error:  # noqa: BLE001
                        print(f"      download failed ({error}); gradient fallback")
                        asset = None

        clip = clips_dir / f"scene_{i:02d}.mp4"
        build_scene_clip(ffmpeg, asset, i, cues, audio, duration, tmp_dir, clip)
        clips.append(clip)
        offset += duration

    joined = out_dir / f"{stem}.mp4"
    concat_clips(ffmpeg, clips, joined)

    music_dir = Path("music")
    if music_dir.exists():
        tracks = sorted(music_dir.glob("*.mp3"))
        if tracks:
            print("[music] mixing background track...")
            with_music = out_dir / f"{stem}_music.mp4"
            mix_music(ffmpeg, joined, random.choice(tracks), with_music)
            joined = with_music

    print(f"Done: {joined} ({joined.stat().st_size // 1024} KB, {len(scenes)} scenes)")


if __name__ == "__main__":
    main()
