"""Construit codes.bin (SQLite compressé) à partir de la base LEGI de la DILA (Licence Ouverte).

Usage : build.py DOSSIER_EXTRAIT DATE(AAAAMMJJ) SORTIE
"""
import gzip, html, os, re, sqlite3, sys
import xml.etree.ElementTree as ET

CODES = [
    ("LEGITEXT000006070721", "Code civil"),
    ("LEGITEXT000006070719", "Code pénal"),
    ("LEGITEXT000006072050", "Code du travail"),
    ("LEGITEXT000005634379", "Code de commerce"),
    ("LEGITEXT000006070716", "Code de procédure civile"),
    ("LEGITEXT000006071154", "Code de procédure pénale"),
    ("LEGITEXT000006069565", "Code de la consommation"),
    ("LEGITEXT000006074228", "Code de la route"),
    ("LEGITEXT000006073189", "Code de la sécurité sociale"),
    ("LEGITEXT000006074096", "Code de la construction et de l'habitation"),
    ("LEGITEXT000006074075", "Code de l'urbanisme"),
    ("LEGITEXT000006069414", "Code de la propriété intellectuelle"),
]


def clean(s):
    return re.sub(r"\s+", " ", s or "").strip()


def to_text(el):
    if el is None:
        return ""
    raw = ET.tostring(el, encoding="unicode")
    raw = re.sub(r"\s*\n\s*", " ", raw)
    raw = re.sub(r"(?i)</t[dh]>", " | ", raw)
    raw = re.sub(r"(?i)<br[^>]*>|</(p|div|li|tr|h\d|blockquote)>", "\n", raw)
    t = html.unescape(re.sub(r"<[^>]+>", "", raw))
    t = re.sub(r"[ \t\xa0]+", " ", t)
    t = re.sub(r"( \|)+ ?(?=\n|$)", "", t)
    return re.sub(r"\s*\n\s*", "\n", t).strip()


def main(src, day, out):
    iso = f"{day[:4]}-{day[4:6]}-{day[6:]}"
    found = {}
    for base, dirs, _ in os.walk(src):
        for d in list(dirs):
            if d.startswith("LEGITEXT"):
                found.setdefault(d, []).append(os.path.join(base, d))
                dirs.remove(d)
    tmp = out + ".db"
    os.makedirs(os.path.dirname(os.path.abspath(out)), exist_ok=True)
    if os.path.exists(tmp):
        os.remove(tmp)
    db = sqlite3.connect(tmp)
    db.executescript("""
        CREATE TABLE meta(k TEXT PRIMARY KEY, v TEXT);
        CREATE TABLE code(id INTEGER PRIMARY KEY, title TEXT, root INTEGER);
        CREATE TABLE node(id INTEGER PRIMARY KEY, code INTEGER, parent INTEGER, pos INTEGER, title TEXT, n INTEGER);
        CREATE TABLE art(id INTEGER PRIMARY KEY, code INTEGER, node INTEGER, pos INTEGER, num TEXT, numkey TEXT,
                         since TEXT, body TEXT);
        CREATE VIRTUAL TABLE fts USING fts4(content="", num, body, tokenize=unicode61);
    """)
    live = lambda e: (e.get("debut") or "") <= iso < (e.get("fin") or "2999-01-01")
    nid = aid = 0
    for ci, (cid, title) in enumerate(CODES, 1):
        files = {}
        for root in found.get(cid, []):
            for base, _, names in os.walk(root):
                for n in names:
                    kind = "struct" if "/struct" in base else "version" if "/version" in base else n[4:8]
                    files.setdefault((kind, n[:-4]), os.path.join(base, n))
        load = lambda kind, i: ET.parse(files[(kind, i)]).getroot() if (kind, i) in files else None
        ver = load("version", cid)
        official = clean(ver.findtext(".//TITRE") or ver.findtext(".//TITREFULL")) if ver is not None else "?"
        assert official.lower().replace("’", "'").startswith(title.lower()), f"{cid} : attendu {title}, trouvé {official}"
        missing = 0

        def walk(struct, parent, seen):
            """Ajoute le contenu d'une section ; renvoie son nombre d'articles."""
            nonlocal nid, aid, missing
            total = 0
            links = [e for e in struct if e.tag in ("LIEN_ART", "LIEN_SECTION_TA")]
            levels = [int(e.get("niv")) for e in links if (e.get("niv") or "").isdigit()]
            top = min(levels) if levels else None
            for pos, e in enumerate(links):
                i = e.get("id")
                if not live(e) or i in seen:
                    continue
                if e.tag == "LIEN_ART":
                    a = load("ARTI", i)
                    if a is None:
                        missing += 1
                        continue
                    num = clean(a.findtext(".//META_ARTICLE/NUM") or e.get("num"))
                    body = to_text(a.find("./BLOC_TEXTUEL/CONTENU"))
                    since = a.findtext(".//META_ARTICLE/DATE_DEBUT") or e.get("debut")
                    aid += 1
                    key = re.sub(r"[^a-z0-9-]", "", num.lower())
                    db.execute("INSERT INTO art VALUES(?,?,?,?,?,?,?,?)", (aid, ci, parent, pos, num, key, since, body))
                    db.execute("INSERT INTO fts(docid,num,body) VALUES(?,?,?)", (aid, num, body))
                    total += 1
                else:
                    if top is not None and (e.get("niv") or "").isdigit() and int(e.get("niv")) != top:
                        continue
                    s = load("SCTA", i)
                    if s is None:
                        missing += 1
                        continue
                    nid += 1
                    me = nid
                    db.execute("INSERT INTO node VALUES(?,?,?,?,?,0)", (me, ci, parent, pos, clean(s.findtext("TITRE_TA") or e.text)))
                    c = walk(s.find("STRUCTURE_TA") if s.find("STRUCTURE_TA") is not None else [], me, seen | {i})
                    if c:
                        db.execute("UPDATE node SET n=? WHERE id=?", (c, me))
                    else:
                        db.execute("DELETE FROM node WHERE id=?", (me,))
                    total += c
            return total

        nid += 1
        root_id = nid
        db.execute("INSERT INTO node VALUES(?,?,NULL,0,?,0)", (root_id, ci, title))
        st = load("struct", cid)
        assert st is not None, f"{title} : structure absente"
        count = walk(st.find("STRUCT"), root_id, frozenset())
        db.execute("UPDATE node SET n=? WHERE id=?", (count, root_id))
        db.execute("INSERT INTO code VALUES(?,?,?)", (ci, title, root_id))
        print(f"::notice::{title} : {count} articles, {missing} fichiers manquants")
        assert count > 300, f"{title} : seulement {count} articles"
    db.execute("INSERT INTO meta VALUES('date',?)", (iso,))
    db.executescript("""
        CREATE INDEX node_parent ON node(parent, pos);
        CREATE INDEX art_node ON art(node, pos);
        CREATE INDEX art_num ON art(numkey);
        INSERT INTO fts(fts) VALUES('optimize');
    """)
    db.commit()
    db.execute("VACUUM")
    db.close()
    with open(tmp, "rb") as f, open(out, "wb") as raw, gzip.GzipFile("", "wb", 9, raw, 0) as g:
        g.write(f.read())
    print(f"::notice::Base : {os.path.getsize(tmp)/1e6:.1f} Mo, compressée : {os.path.getsize(out)/1e6:.1f} Mo, date {iso}")
    os.remove(tmp)


main(*sys.argv[1:4])
