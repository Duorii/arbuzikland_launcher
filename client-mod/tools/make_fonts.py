import sys
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont
from fontTools.merge import Merger
src, out = sys.argv[1], sys.argv[2]
fams = {"unbounded": 700, "nunito": 700}
for fam, w in fams.items():
    for sub in ("latin", "cyrillic"):
        f = TTFont(f"{src}/{fam}-{sub}-wght-normal.woff2")
        f.flavor = None
        f = instantiateVariableFont(f, {"wght": w})
        f.save(f"{out}/{fam}-{sub}.ttf")
