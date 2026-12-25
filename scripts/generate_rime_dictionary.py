#!/usr/bin/env python3
"""Generate InkTalk's Rime dictionary from the pinned Apache-2.0 AOSP source."""

from __future__ import annotations

import argparse
import base64
import hashlib
import pathlib
import urllib.request


SOURCE_REVISION = "49aebad1c1cfbbcaa9288ffed5161e79e57c3679"
SOURCE_SHA256 = "408700f28a56091fa07f3b849a0f134fbfc71e6b2ae9b3f52973a5b076f599ff"
EXPECTED_SOURCE_ROWS = 65_105
SOURCE_URL = (
    "https://android.googlesource.com/platform/packages/inputmethods/PinyinIME/+/"
    f"{SOURCE_REVISION}/jni/data/rawdict_utf16_65105_freq.txt?format=TEXT"
)


def load_source(source: pathlib.Path | None) -> str:
    if source is not None:
        encoded = source.read_bytes()
    else:
        request = urllib.request.Request(
            SOURCE_URL,
            headers={"User-Agent": "InkTalk-Rime-Dictionary-Generator/1.0"},
        )
        with urllib.request.urlopen(request, timeout=60) as response:
            encoded = base64.b64decode(response.read())
    actual_sha256 = hashlib.sha256(encoded).hexdigest()
    if actual_sha256 != SOURCE_SHA256:
        raise ValueError(
            f"AOSP source SHA-256 mismatch: expected {SOURCE_SHA256}, found {actual_sha256}"
        )
    return encoded.decode("utf-16").lstrip("\ufeff")


def convert(source_text: str) -> tuple[list[str], int]:
    rows: list[str] = []
    rejected = 0
    for raw_line in source_text.splitlines():
        parts = raw_line.strip().split()
        if len(parts) < 4:
            rejected += 1
            continue
        text, raw_weight, _enabled, *syllables = parts
        if not text or not syllables or any(not syllable.isascii() for syllable in syllables):
            rejected += 1
            continue
        try:
            weight = max(1, round(float(raw_weight)))
        except ValueError:
            rejected += 1
            continue
        rows.append(f"{text}\t{' '.join(syllables)}\t{weight}")
    return rows, rejected


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--source", type=pathlib.Path)
    parser.add_argument(
        "--output",
        type=pathlib.Path,
        default=pathlib.Path("app/src/main/assets/rime/inktalk_pinyin.dict.yaml"),
    )
    args = parser.parse_args()

    rows, rejected = convert(load_source(args.source))
    header = f"""# Rime dictionary
# encoding: utf-8
#
# Generated from AOSP PinyinIME rawdict_utf16_65105_freq.txt at
# revision {SOURCE_REVISION}; source SHA-256 {SOURCE_SHA256}.
# The source data is Apache-2.0; see THIRD_PARTY_NOTICES.md and
# licenses/AOSP-PINYINIME-NOTICE.txt.

---
name: inktalk_pinyin
version: "{SOURCE_REVISION[:12]}"
sort: by_weight
use_preset_vocabulary: false
columns:
  - text
  - code
  - weight
...

"""
    if len(rows) != EXPECTED_SOURCE_ROWS or rejected != 0:
        raise ValueError(
            f"unexpected source coverage: rows={len(rows)} rejected={rejected}; "
            f"expected rows={EXPECTED_SOURCE_ROWS} rejected=0"
        )
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(header + "\n".join(rows) + "\n", encoding="utf-8")
    print(f"generated={len(rows)} rejected={rejected} output={args.output}")
    return 0 if rows else 1


if __name__ == "__main__":
    raise SystemExit(main())
