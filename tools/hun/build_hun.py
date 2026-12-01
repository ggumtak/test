#!/usr/bin/env python3
"""Build the offline Korean readings from rutopio/Korean-Name-Hanja-Charset's
data-naver.csv at 12df1ba1b4dfaa095813e4ddfba424e816f94c53.

Usage: python tools/hun/build_hun.py /path/to/data-naver.csv
korean-forms.tsv preserves this project's reviewed Japanese → Korean form links.
The name index can omit secondary readings. The reported 貸 entry includes
틀릴 특 in addition to the index's 빌릴 대 (Naver entry ebefabf71edb45fcb275c2b0a3ecd0ba).
"""
import csv
from pathlib import Path
import sys
import unicodedata

HERE = Path(__file__).resolve().parent


def build(source):
    entries = {}
    equivalents = {}
    with open(source, encoding="utf-8", newline="") as stream:
        for row in csv.DictReader(stream):
            if not row["meaning"].strip() or not row["id"]:
                continue
            ch = row["hanja"]
            normalized = unicodedata.normalize("NFC", ch)
            if normalized != ch:
                equivalents[ch] = normalized
            readings = entries.setdefault(normalized, [])
            for item in row["meaning"].split("/"):
                if item.strip() and item.strip() not in readings:
                    readings.append(item.strip())
    if entries["貸"][0] != "빌릴 대":
        raise ValueError("Recheck the 貸 dictionary entry before updating")
    if "틀릴 특" not in entries["貸"]:
        entries["貸"].append("틀릴 특")

    forms = dict(line.split("\t") for line in (HERE / "korean-forms.tsv").read_text().splitlines())
    forms = equivalents | forms
    rows = []
    for ch in sorted(entries.keys() | forms.keys()):
        source_chars = forms.get(ch, ch)
        labels = dict.fromkeys(item for form in source_chars for item in entries.get(unicodedata.normalize("NFC", form), []))
        if labels:
            rows.append("\t".join([ch, ", ".join(labels), forms.get(ch, "")]))
    (HERE / "hun.tsv").write_text("\n".join(rows) + "\n", encoding="utf-8")


if __name__ == "__main__":
    build(sys.argv[1])
