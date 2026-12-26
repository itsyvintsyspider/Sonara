"""Builds the headphone list from a copy of https://github.com/jaakkopasanen/AutoEq

Usage: python3 tools/headphones.py path/to/AutoEq

Writes one line per headphone in AutoEq's recommended results: name, who measured it, kind, and ten filters as
"frequency gain q". The first filter is a low shelf, the sixth a high shelf and the others are peaks.
"""
import pathlib
import re
import sys
import urllib.parse

ORDER = ["LSC", "PK", "PK", "PK", "PK", "HSC", "PK", "PK", "PK", "PK"]
OUT = pathlib.Path(__file__).parent.parent / "core/src/main/resources/headphones.tsv"

results = pathlib.Path(sys.argv[1]) / "results"
# The index and the folders do not always agree on capital letters.
files = {str(f.relative_to(results)).lower(): f for f in results.rglob("*ParametricEQ.txt")}
lines = []
for name, link in re.findall(r"^- \[(.*)\]\(\./(.*)\)$", (results / "README.md").read_text("utf-8"), re.M):
    folder = urllib.parse.unquote(link)
    text = files[f"{folder}/{folder.split('/')[-1]} ParametricEQ.txt".lower()].read_text("utf-8")
    filters = re.findall(r"^Filter \d+: ON (\w+) Fc (\S+) Hz Gain (\S+) dB Q (\S+)$", text, re.M)
    assert [f[0] for f in filters] == ORDER, name
    source, kind = folder.split("/")[:2]
    lines.append("\t".join([name, source, kind.split()[-1], ",".join(" ".join(f[1:]) for f in filters)]))
OUT.write_text("\n".join(lines) + "\n", "utf-8")
print(len(lines), "headphones,", OUT.stat().st_size, "bytes")
