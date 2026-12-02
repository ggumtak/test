#!/usr/bin/env python3
"""The 구성 line's part names: a name written as a 훈음 is the standard one (tools/hun/hun.tsv), nothing composed.

Use the Naver table for labels. Use legacy readings only to recognize old labels
in the manuscript. Plain descriptions of a shape or its function stay as written.

Usage: part_names.py            prints the names that are still not standard (none after a merge), exit 1 if any
       part_names.py --memo <origin.tsv from before>
                                prints the 외우기 lines that call a part by the name its 구성 line had there and no
                                longer has (memo-old-names.tsv: 159 lines, left as they are)
"""
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "..", "..", "app", "src", "main", "assets")
UNIT = re.compile(r"^([\^~]?)([^\[\]()]+?)(\[[^\]]+\])?(?:\(((?:[^()]|\([가-힣]\))*)\))?$")
HUN = re.compile(r"[가-힣]+( [가-힣]+)* [가-힣]")
SEP = re.compile(r"( · |, )")

_tables = None


def tables():
    """(part -> standard 훈음, part -> libhangul's 훈음), read once."""
    global _tables
    if _tables is None:
        std, lib = {}, {}
        for line in open(os.path.join(HERE, "hun.tsv"), encoding="utf-8"):
            f = line.rstrip("\n").split("\t")
            if len(f) >= 2 and f[1]:
                std[f[0]] = f[1].split(", ")
        for line in open(os.path.join(ASSETS, "kanji.tsv"), encoding="utf-8"):
            f = line.rstrip("\n").split("\t")
            if len(f) >= 2 and f[1]:
                lib[f[0]] = [x.strip() for x in re.split(r", | / ", f[1]) if HUN.fullmatch(x.strip())]
        _tables = (std, lib)
    return _tables


def squeeze(s):
    return s.replace(" ", "")


def standard_name(part, name):
    """[name] of [part] as the 구성 line may show it: unchanged unless it is a 훈음 of the part that is not standard."""
    std, lib = tables()
    s, l = std.get(part, []), lib.get(part, [])
    if name in s:
        return name
    # Some rare parts in the original manuscript had no row even in libhangul.
    old_sound = {"㐮":"양", "㕣":"연", "乇":"탁", "兑":"태", "兹":"자", "劦":"협",
                 "厷":"굉", "叚":"가", "咅":"부", "喿":"조", "垔":"인", "菐":"복",
                 "戠":"창", "陏":"달", "𢦏":"재"}
    # Plain descriptions whose last syllable coincides with the part's Korean sound (癶 등질 발 vs "두 발" two feet).
    plain_phrases = {("癶", "두 발")}
    if (part, name) in plain_phrases:
        return name
    sounds = {x.split("(")[0][-1] for x in s + l}
    if not HUN.fullmatch(name) or (name[-1] not in sounds and name[-1] != old_sound.get(part)):
        return name
    for item in s:
        if item.split("(")[0][-1] == name[-1]:
            return item
    return s[0] if s else ""


def standard_note(part, note):
    phrases = []
    for group in note.split(" · "):
        names = [standard_name(part, name.strip()) for name in group.split(", ")]
        if any(names):
            phrases.append(", ".join(filter(None, names)))
    return " · ".join(phrases)



def standard_spec(spec):
    """The 구성 line [spec] (origin.tsv's fourth column) with the notes of its one-shape units made standard."""
    if not spec or spec == "-":
        return spec
    free = spec.startswith("!")
    out = []
    for raw in spec.lstrip("!").split(" + "):
        m = UNIT.match(raw.strip())
        if not m or "+" in m.group(2) or len(m.group(2).strip()) != 1 or not m.group(4):
            out.append(raw.strip())
            continue
        note = standard_note(m.group(2).strip(), m.group(4))
        out.append(m.group(1) + m.group(2) + (m.group(3) or "") + (f"({note})" if note else ""))
    return ("!" if free else "") + " + ".join(out)


def rows():
    for line in open(os.path.join(ASSETS, "origin.tsv"), encoding="utf-8"):
        f = line.rstrip("\n").split("\t")
        if len(f) >= 4 and f[3] and f[3] != "-":
            yield f


def units(spec):
    """[(part, note)] of the one-shape units with a note."""
    for raw in spec.lstrip("!").split(" + "):
        m = UNIT.match(raw.strip())
        if m and len(m.group(2).strip()) == 1 and m.group(4):
            yield m.group(2).strip(), m.group(4)


def left():
    """[(kanji, part, name, standard name)] still not standard in origin.tsv."""
    out = []
    for f in rows():
        for part, note in units(f[3]):
            for name in SEP.split(note):
                if not SEP.fullmatch(name) and standard_name(part, name.strip()) != name.strip():
                    out.append((f[0], part, name.strip(), standard_name(part, name.strip())))
    return out


def main(*args):
    if "--memo" in args:
        return memo_report(args[args.index("--memo") + 1] if len(args) > args.index("--memo") + 1 else "")
    bad = left()
    for b in bad:
        print("\t".join(b))
    print("OK" if not bad else "%d names not standard" % len(bad))
    return 1 if bad else 0


def stem(hun):
    """The 훈 without its ending, for telling whether a 외우기 word is that 훈 (반대할 -> 반대, 돌이킬 -> 돌이)."""
    w = squeeze(hun[:-2])
    return w[:2] if len(w) > 2 else re.sub(r"[할을를은는한힐일릴질칠울길킬]$", "", w) or w


def memo_report(before_path):
    """The 외우기 lines that call a part by the name the 구성 line had in [before_path] (an origin.tsv from before the
    change) and no longer has: kanji, part, old name, new name, 외우기."""
    before = {}
    for line in open(before_path, encoding="utf-8"):
        f = line.rstrip("\n").split("\t")
        if len(f) >= 4:
            before[f[0]] = dict(units(f[3]))
    n = 0
    for f in rows():
        for part, note in units(f[3]):
            old = before.get(f[0], {}).get(part, note)
            if old == note:
                continue
            for word, inside in re.findall(r"([가-힣]*)\(([^()]*)\)", f[2].split("→")[0]):
                if inside != part or not word:
                    continue
                olds = [stem(x) for x in SEP.split(old) if HUN.fullmatch(x)]
                news = [stem(x) for x in SEP.split(note) if HUN.fullmatch(x)]
                if any(s and s in word for s in olds) and not any(s and s in word for s in news):
                    n += 1
                    print("\t".join((f[0], part, old, note, f[2])))
    print(n, "외우기 lines")
    return 0


if __name__ == "__main__":
    sys.exit(main(*sys.argv[1:]))
