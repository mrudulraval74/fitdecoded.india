#!/usr/bin/env python3
"""Gzip the finished offline food database for APK/AAB storage without dropping any rows."""
import argparse
import gzip
import os
import shutil
from pathlib import Path


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", help="Finished SQLite database built by build_food_db.py")
    parser.add_argument("destination", help="Output asset path, normally foodlib.db.gz")
    parser.add_argument("--remove-source", action="store_true", help="Delete the raw database after a successful compression")
    args = parser.parse_args()
    source, destination = Path(args.source), Path(args.destination)
    if not source.is_file():
        parser.error(f"database not found: {source}")
    raw_size = source.stat().st_size
    destination.parent.mkdir(parents=True, exist_ok=True)
    temporary = destination.with_suffix(destination.suffix + ".tmp")
    try:
        with source.open("rb") as src, temporary.open("wb") as raw_out:
            with gzip.GzipFile(filename="", mode="wb", compresslevel=9, fileobj=raw_out, mtime=0) as compressed:
                while block := src.read(1024 * 1024):
                    compressed.write(block)
        os.replace(temporary, destination)
    finally:
        if temporary.exists():
            temporary.unlink()
    version = source.parent / "foodlib.version"
    target_version = destination.parent / "foodlib.version"
    if version.is_file() and version.resolve() != target_version.resolve():
        shutil.copyfile(version, target_version)
    if args.remove_source:
        source.unlink()
    gzip_size = destination.stat().st_size
    print(f"Compressed {source.name} to {destination} ({gzip_size:,} bytes)")
    print(f"Saved {raw_size - gzip_size:,} bytes ({100 * (raw_size - gzip_size) / raw_size:.1f}%)")


if __name__ == "__main__":
    main()
