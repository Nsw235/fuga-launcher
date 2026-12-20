"""Vérifie que chaque langue a tous les textes, avec les mêmes valeurs à insérer (%1$s...)."""
import glob, os, re, sys
import xml.etree.ElementTree as ET
RES = os.path.join(os.path.dirname(__file__), "..", "..", "app", "src", "main", "res")


def load(folder):
    out = {}
    for e in ET.parse(f"{RES}/{folder}/strings.xml").getroot():
        if e.get("translatable") != "false":
            out[e.get("name")] = [e.text or ""] if e.tag == "string" else [i.text or "" for i in e]
    return out


marks = lambda texts: [sorted(re.findall(r"%\d\$[sd]", t)) for t in texts]
ref, bad = load("values"), []
kt = open(glob.glob(f"{RES}/../java/tv/fuga/launcher/Languages.kt")[0]).read()
langs = [c for c in re.findall(r'"([a-z]{2})" to', kt) if c != "fr"]
for c in langs:
    t = load("values-" + c)
    bad += [f"{c} : {k} manque" for k in ref.keys() - t.keys()] + [f"{c} : {k} en trop" for k in t.keys() - ref.keys()]
    bad += [f"{c} : {k} vide ou mal formé" for k in ref.keys() & t.keys() if not all(t[k]) or marks(ref[k]) != marks(t[k])]
print(f"{len(ref)} textes, {len(langs) + 1} langues")
for b in bad:
    print("::error::" + b)
sys.exit(bool(bad))
