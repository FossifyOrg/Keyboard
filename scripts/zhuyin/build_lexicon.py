#!/usr/bin/env python3
"""Builds the Zhuyin lexicon and associated phrase assets from McBopomofo's data.txt.

McBopomofo (https://github.com/openvanilla/McBopomofo) is MIT licensed.
Generate data.txt in McBopomofo's Source/Data directory with `make data.txt`,
then run:

    python3 scripts/zhuyin/build_lexicon.py <path/to/data.txt> <mcbopomofo commit>

Output format (app/src/main/assets/zhuyin/lexicon.txt), one line per reading:

    <reading> <value> <score> [<value> <score> ...]

Lines are sorted by the UTF-8 bytes of the reading so that the app can binary
search the file without parsing it. Values are sorted by score, highest first.

The associated phrases (app/src/main/assets/zhuyin/associated.txt) suggest what
may follow committed text. They are the endings of the lexicon's Chinese phrases,
keyed by the phrase's first one or two characters, best scored first:

    <key> <ending> [<ending> ...]
"""

import re
import sys
from pathlib import Path

OUTPUT = Path(__file__).resolve().parents[2] / "app/src/main/assets/zhuyin/lexicon.txt"
ASSOCIATED_OUTPUT = OUTPUT.parent / "associated.txt"
SKIPPED_VALUE_PREFIXES = ("MACRO@",)
HAN_PHRASE = re.compile(r"[\u3400-\u4dbf\u4e00-\u9fff\uf900-\ufaff]{2,}")
MAX_ASSOCIATED_KEY_LENGTH = 2
MAX_ASSOCIATED_PHRASES = 30


def build_associated(entries: dict[str, dict[str, float]]) -> list[str]:
    best: dict[str, float] = {}
    for values in entries.values():
        for value, raw_score in values.items():
            # Rank by the score as written to lexicon.txt, so the result can be rebuilt from it.
            score = float(f"{raw_score:.4g}")
            if HAN_PHRASE.fullmatch(value) and best.get(value, float("-inf")) < score:
                best[value] = score

    endings: dict[str, list[tuple[str, float]]] = {}
    for phrase, score in best.items():
        for length in range(1, min(MAX_ASSOCIATED_KEY_LENGTH, len(phrase) - 1) + 1):
            endings.setdefault(phrase[:length], []).append((phrase[length:], score))

    lines = []
    for key in sorted(endings, key=lambda k: k.encode("utf-8")):
        ranked = sorted(endings[key], key=lambda kv: (-kv[1], kv[0]))[:MAX_ASSOCIATED_PHRASES]
        lines.append(f"{key} {' '.join(ending for ending, _ in ranked)}\n")
    return lines


def main() -> None:
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    source, commit = Path(sys.argv[1]), sys.argv[2]

    entries: dict[str, dict[str, float]] = {}
    with source.open(encoding="utf-8") as f:
        for line in f:
            if line.startswith("#") or line.startswith("_"):
                continue
            parts = line.split()
            if len(parts) != 3:
                continue
            reading, value, score = parts[0], parts[1], float(parts[2])
            if value.startswith(SKIPPED_VALUE_PREFIXES):
                continue
            values = entries.setdefault(reading, {})
            # Keep the highest score when a value appears more than once.
            if value not in values or values[value] < score:
                values[value] = score

    lines = []
    for reading in sorted(entries, key=lambda r: r.encode("utf-8")):
        ranked = sorted(entries[reading].items(), key=lambda kv: -kv[1])
        pairs = " ".join(f"{value} {score:.4g}" for value, score in ranked)
        lines.append(f"{reading} {pairs}\n")

    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    with OUTPUT.open("w", encoding="utf-8", newline="\n") as f:
        f.writelines(lines)
    associated = build_associated(entries)
    with ASSOCIATED_OUTPUT.open("w", encoding="utf-8", newline="\n") as f:
        f.writelines(associated)
    (OUTPUT.parent / "SOURCE").write_text(
        f"Generated from McBopomofo commit {commit} by scripts/zhuyin/build_lexicon.py\n",
        encoding="utf-8",
    )
    print(f"{len(lines)} readings written to {OUTPUT}")
    print(f"{len(associated)} associated phrase keys written to {ASSOCIATED_OUTPUT}")


if __name__ == "__main__":
    main()
