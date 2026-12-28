#!/usr/bin/env python3
"""Inventory APK payloads and record their checksums for release review."""

import argparse
import hashlib
import json
import pathlib
import re
import zipfile


def sha256(stream):
    digest = hashlib.sha256()
    for block in iter(lambda: stream.read(128 * 1024), b""):
        digest.update(block)
    return digest.hexdigest()


def record_apk(apk):
    with apk.open("rb") as stream:
        apk_digest = sha256(stream)
    files = []
    with zipfile.ZipFile(apk) as archive:
        seen = set()
        for entry in sorted(archive.infolist(), key=lambda item: item.filename):
            if entry.filename in seen:
                raise ValueError(f"Duplicate entry in {apk.name}")
            seen.add(entry.filename)
            if entry.is_dir() or entry.filename.startswith("META-INF/"):
                continue
            with archive.open(entry) as content:
                files.append(
                    {
                        "path": entry.filename,
                        "bytes": entry.file_size,
                        "sha256": sha256(content),
                    }
                )
    return {"apk": apk.name, "sha256": apk_digest, "files": files}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory", type=pathlib.Path)
    parser.add_argument("revision")
    args = parser.parse_args()
    if not re.fullmatch(r"[a-f0-9]{40}", args.revision):
        parser.error("Pass the 40-character release commit SHA")
    apks = sorted(args.directory.glob("Ondalira-*.apk"))
    if len(apks) != 5:
        parser.error("Expected one universal and four ABI APKs")
    inventory = {"schemaVersion": 1, "revision": args.revision, "artifacts": [record_apk(apk) for apk in apks]}
    (args.directory / "apk-inventory.json").write_text(json.dumps(inventory, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
