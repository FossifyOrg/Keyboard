#!/usr/bin/env python3
"""Builds the Zhuyin lexicon asset from McBopomofo's data.txt.

McBopomofo (https://github.com/openvanilla/McBopomofo) is MIT licensed.
Generate data.txt in McBopomofo's Source/Data directory with `make data.txt`,
then run:

    python3 scripts/zhuyin/build_lexicon.py <path/to/data.txt> <mcbopomofo commit>

Output format (app/src/main/assets/zhuyin/lexicon.txt), one line per reading:

    <reading> <value> <score> [<value> <score> ...]

Lines are sorted by the UTF-8 bytes of the reading so that the app can binary
search the file without parsing it. Values are sorted by score, highest first.
"""

import sys
from pathlib import Path

OUTPUT = Path(__file__).resolve().parents[2] / "app/src/main/assets/zhuyin/lexicon.txt"
SKIPPED_VALUE_PREFIXES = ("MACRO@",)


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
    (OUTPUT.parent / "SOURCE").write_text(
        f"Generated from McBopomofo commit {commit} by scripts/zhuyin/build_lexicon.py\n",
        encoding="utf-8",
    )
    print(f"{len(lines)} readings written to {OUTPUT}")


if __name__ == "__main__":
    main()
