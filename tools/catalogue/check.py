"""Télécharge chaque appli du catalogue chez son éditeur et compare sa signature à catalogue.json."""
import glob, json, os, re, subprocess, sys, urllib.request
from urllib.parse import urljoin
ROOT = os.path.join(os.path.dirname(__file__), "..", "..")
TOOLS = sorted(glob.glob(os.environ["ANDROID_HOME"] + "/build-tools/*"))[-1]
UA = {"User-Agent": "Mozilla/5.0 (Linux; Android 14) FUGA"}


def get(u):
    h = dict(UA)
    if u.startswith("https://api.github.com/") and os.environ.get("GH_TOKEN"):
        h["Authorization"] = "Bearer " + os.environ["GH_TOKEN"]
    return urllib.request.urlopen(urllib.request.Request(u, headers=h), timeout=120)


def resolve(s, abi):
    """Même logique que Catalogue.kt."""
    want = s.get(abi) or s.get("any")
    if s["type"] == "direct":
        return want
    if s["type"] == "json":
        return json.load(get(want))[s["field"]]
    if s["type"] == "github":
        for r in json.load(get(s["url"])):
            if r["prerelease"] or r["draft"]:
                continue
            for a in r["assets"]:
                if re.search(want, a["name"]):
                    return a["browser_download_url"]
        raise Exception("aucun fichier ; vus : " + ", ".join(a["name"] for r in json.load(get(s["url"]))[:3] for a in r["assets"] if a["name"].endswith(".apk"))[:400])
    if s["type"] == "index":
        page = get(s["url"]).read().decode("utf8", "replace").replace("\\/", "/").replace("\\u0026", "&").replace("&amp;", "&")
        hits = set(re.findall(want, page))
        if not hits:
            raise Exception("aucun lien ; vus : " + " ".join(sorted(set(re.findall(r'[^"\s<>]+\.apk', page)))[-6:])[:400])
        return urljoin(s["url"], max(hits, key=lambda x: [int(n) for n in re.findall(r"\d+", x)]))


def github_page(s, abi):
    """Chemin de secours de Catalogue.kt, sans l'API."""
    repo = s["url"].split("/repos/")[1].split("/releases")[0]
    tag = get(f"https://github.com/{repo}/releases/latest").url.split("/releases/tag/")[1]
    page = get(f"https://github.com/{repo}/releases/expanded_assets/{tag}").read().decode("utf8", "replace").replace("&amp;", "&")
    for u in re.findall(rf'/{repo}/releases/download/[^"]+', page):
        if re.search(s.get(abi) or s.get("any"), urllib.request.unquote(u.split("/")[-1])):
            return "https://github.com" + u
    raise Exception("rien dans " + tag)


bad = 0
only = sys.argv[1]
apps = json.load(open(ROOT + "/app/src/main/assets/catalogue.json"))["apps"]
for app in apps:
    out = []
    if only == "play":
        for p in app["packages"]:
            try:
                t = re.search("<title[^>]*>(.*?)</title>", get(f"https://play.google.com/store/apps/details?id={p}&hl=fr").read().decode("utf8", "replace"))
                out.append(f"{p} = {t and t[1]}")
            except Exception as e:
                out.append(f"{p} : {e}")
        if app.get("site"):
            try:
                r = get(app["site"])
                out.append(f"SITE {r.status} {r.url}")
            except Exception as e:
                out.append(f"SITE {app['site']} : {e}")
        print(" ; ".join(out))
        continue
    if "source" not in app:
        continue
    for abi in ("arm64-v8a", "armeabi-v7a"):
        try:
            u = resolve(app["source"], abi)
            if app["source"]["type"] == "github":
                try:
                    v = github_page(app["source"], abi)
                    out.append("secours " + ("identique" if v == u else v))
                except Exception as e:
                    out.append(f"secours absent ({e})")
            with get(u) as r, open("/tmp/a.apk", "wb") as f:
                while b := r.read(1 << 20):
                    f.write(b)
            badge = subprocess.run([TOOLS + "/aapt2", "dump", "badging", "/tmp/a.apk"], capture_output=True, text=True).stdout
            pkg = re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']*)'", badge)
            abis = re.search(r"native-code: (.*)", badge)
            sdk = re.search(r"(?:minSdkVersion|sdkVersion):'(\d+)'", badge)
            sig = subprocess.run([TOOLS + "/apksigner", "verify", "--print-certs", "--min-sdk-version", "29", "/tmp/a.apk"], capture_output=True, text=True)
            certs = sorted(set(re.findall(r"certificate SHA-256 digest: ([0-9a-f]{64})", sig.stdout)))
            known = app.get("certs", [])
            ok = pkg[1] in app["packages"] and certs and set(certs) <= set(known)
            bad += not ok
            out.append(f"{'OK' if ok else 'A VERIFIER'} {abi} {u} {pkg[1]} v{pkg[3]} sdk{sdk and sdk[1]} {os.path.getsize('/tmp/a.apk')//10**6}Mo [{abis and abis[1]}] certs={certs}")
        except Exception as e:
            bad += 1
            out.append(f"ERREUR {abi} {type(e).__name__} {e}")
        if not any(k in app["source"] for k in ("arm64-v8a",)):
            break
    print(f"::notice::{app['name']} | " + " | ".join(out))
if only == "apk" and bad:
    print(f"::error::{bad} source(s) à vérifier")
    sys.exit(1)
