#!/usr/bin/env python3
"""Create a ZIP containing synthetic, silent video files for library acceptance checks."""

import argparse
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
from zipfile import ZIP_DEFLATED, ZipFile


def build_clip(destination: Path, seconds: int) -> None:
    subprocess.run(
        [
            "ffmpeg", "-hide_banner", "-loglevel", "error", "-nostdin",
            "-f", "lavfi", "-i", "color=size=320x180:rate=2:color=0x202838",
            "-t", str(seconds),
            "-vf", "drawbox=x=50:y=50:w=220:h=80:color=0xf3ad6c:t=fill",
            "-c:v", "libx264", "-preset", "ultrafast", "-pix_fmt", "yuv420p",
            "-movflags", "+faststart", str(destination),
        ],
        check=True,
    )


def write_clip(archive: ZipFile, source: Path, name: str) -> None:
    # Store relative media paths, including leading dots.
    archive.writestr(name, source.read_bytes())


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    with TemporaryDirectory(prefix="ondalira-qa-") as directory:
        preview = Path(directory) / "preview.mp4"
        short = Path(directory) / "short.mp4"
        build_clip(preview, seconds=1200)
        build_clip(short, seconds=6)
        with ZipFile(args.output, "x", ZIP_DEFLATED) as archive:
            write_clip(archive, preview, "FilterFixture/Movies/a.mp4")
            for name in ("Movies/.b.mp4", ".hello/c.mp4", "Offline/d.mp4", "Offline/.e.mp4"):
                write_clip(archive, short, f"FilterFixture/{name}")
            archive.writestr("FilterFixture/Offline/.nomedia", b"")
            for number in range(1, 51):
                write_clip(archive, short, f"BatchFixture/clip-{number:02d}.mp4")
            archive.writestr(
                "README.txt",
                "Synthetic silent H.264 clips. Preserve dot-prefixed paths during extraction.\n"
                "Import FilterFixture and BatchFixture separately. Expected FilterFixture counts are 1, 3, 2 and 5.\n"
                "Movies/a.mp4 lasts 20 minutes. BatchFixture contains 50 independent media paths.\n",
            )


if __name__ == "__main__":
    main()
