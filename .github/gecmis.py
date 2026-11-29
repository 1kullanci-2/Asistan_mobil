"""Sürüm geçmişini birleştirir: yayındaki eski notlar + surum_notlari/<sürüm>.md dosyaları (dosya önceliklidir).
Kullanım: eski_govde | python3 gecmis.py <şimdiki_sürüm>"""
import os, re, sys

simdiki = sys.argv[1]
bolumler = {}
ad = None
for sat in sys.stdin.read().split("\n"):
    if sat.startswith("## "):
        ad = sat[3:].strip()
        bolumler[ad] = []
    elif ad and sat.startswith("- "):
        bolumler[ad].append(sat)

if os.path.isdir("surum_notlari"):
    for f in os.listdir("surum_notlari"):
        if f.endswith(".md"):
            s = f[:-3]
            maddeler = [x for x in open(os.path.join("surum_notlari", f), encoding="utf-8").read().strip().split("\n") if x.startswith("- ")]
            if maddeler:
                bolumler[s] = maddeler

def sira(s):
    return [int(x) if x.isdigit() else 0 for x in re.split(r"[.]", s)]

ILK = 15   # sürüm geçmişi 0.3.15'ten başlar; daha eskiler hiçbir zaman gösterilmez
cikti = []
for s in sorted(bolumler, key=sira, reverse=True):
    if s == simdiki or sira(s)[-1] < ILK:
        continue
    cikti.append("## " + s)
    cikti.extend(bolumler[s])
    cikti.append("")
print("\n".join(cikti).rstrip())
