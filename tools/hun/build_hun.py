#!/usr/bin/env python3
"""Build the offline Korean readings from rutopio/Korean-Name-Hanja-Charset's
data-naver.csv at 12df1ba1b4dfaa095813e4ddfba424e816f94c53 plus supplementary
Naver Hanja Dictionary entries in tools/hun/naver-extra.tsv.

Usage:
  python tools/hun/build_hun.py /path/to/data-naver.csv
  python tools/hun/build_hun.py --apply-extra
korean-forms.tsv preserves this project's reviewed Japanese → Korean form links.
naver-extra.tsv fills Joyo, Jinmei, Kangxi radicals, origin.tsv parts, JMdict
kanji, and former 한국어문회 characters absent from the name-only index.
The name index can omit secondary readings. The reported 貸 entry includes
틀릴 특 in addition to the index's 빌릴 대 (Naver entry ebefabf71edb45fcb275c2b0a3ecd0ba).
"""
import csv
from pathlib import Path
import sys
import unicodedata

HERE = Path(__file__).resolve().parent
KANJI_TSV = HERE.parent.parent / "app" / "src" / "main" / "assets" / "kanji.tsv"


def load_extra():
    extra = {}
    path = HERE / "naver-extra.tsv"
    if not path.exists():
        return extra
    for line in path.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        f = line.split("\t")
        if len(f) >= 2 and f[0] and f[1].strip():
            extra[f[0]] = [item.strip() for item in f[1].split(", ") if item.strip()]
    return extra


def load_forms():
    return dict(
        line.split("\t")
        for line in (HERE / "korean-forms.tsv").read_text(encoding="utf-8").splitlines()
        if line.strip() and not line.startswith("#")
    )


def merge_extra(entries, equivalents, overwrite=False):
    for ch, items in load_extra().items():
        normalized = unicodedata.normalize("NFC", ch)
        if normalized != ch:
            equivalents[ch] = normalized
        if overwrite or normalized not in entries:
            entries[normalized] = items


def write_hun(entries, equivalents):
    forms = equivalents | load_forms()
    rows = []
    for ch in sorted(entries.keys() | forms.keys()):
        source_chars = forms.get(ch, ch)
        labels = dict.fromkeys(
            item for form in source_chars for item in entries.get(unicodedata.normalize("NFC", form), [])
        )
        if labels:
            rows.append("\t".join([ch, ", ".join(labels), forms.get(ch, "")]))
    (HERE / "hun.tsv").write_text("\n".join(rows) + "\n", encoding="utf-8")
    return len(rows)


def sync_kanji_tsv():
    hun = {}
    for line in (HERE / "hun.tsv").read_text(encoding="utf-8").splitlines():
        f = line.split("\t")
        if len(f) >= 2 and f[0]:
            hun[f[0]] = f[1]
    rows = []
    seen = set()
    for line in KANJI_TSV.read_text(encoding="utf-8").splitlines():
        if not line:
            continue
        f = line.split("\t")
        while len(f) < 11:
            f.append("")
        f[10] = hun.get(f[0], "")
        rows.append(f)
        seen.add(f[0])
    for ch in sorted(hun.keys() - seen):
        rows.append([ch] + [""] * 9 + [hun[ch]])
    rows.sort(key=lambda r: r[0].encode("utf-8"))
    KANJI_TSV.write_text("\n".join("\t".join(r) for r in rows) + "\n", encoding="utf-8")
    return len(rows)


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
    merge_extra(entries, equivalents, overwrite=False)
    write_hun(entries, equivalents)


def apply_extra():
    entries = {}
    equivalents = {}
    for line in (HERE / "hun.tsv").read_text(encoding="utf-8").splitlines():
        f = line.split("\t")
        if len(f) < 2 or not f[0]:
            continue
        ch, label = f[0], f[1]
        src = f[2] if len(f) >= 3 else ""
        if src and src == unicodedata.normalize("NFC", ch):
            equivalents[ch] = src
        entries[ch] = [item.strip() for item in label.split(", ") if item.strip()]
    merge_extra(entries, equivalents, overwrite=True)
    hun_count = write_hun(entries, equivalents)
    kanji_count = sync_kanji_tsv()
    print(f"hun.tsv: {hun_count} rows, kanji.tsv: {kanji_count} rows")


if __name__ == "__main__":
    if len(sys.argv) == 2 and sys.argv[1] == "--apply-extra":
        apply_extra()
    else:
        build(sys.argv[1])
