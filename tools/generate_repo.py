#!/usr/bin/env python3
import base64, hashlib, json, os, re, subprocess, sys, tempfile, urllib.request
from pathlib import Path

REPO_DIR = Path(__file__).resolve().parent.parent / "repo"
GRAPHENEOS_META = "https://apps.grapheneos.org/metadata.1.0.sjson"

# Apps to pull from GitHub releases (always latest)
GITHUB_APPS = [
    {
        "name": "org.akanework.gramophone",
        "repo": "FoedusProgramme/Gramophone",
        "asset_regex": r"Gramophone-.*release\.apk$",
        "source": "GitHub",
        "description": "Gramophone - reprodutor de música local simples e moderno.",
    },
    {
        "name": "com.google.android.gms",
        "repo": "microg/GmsCore",
        "asset_regex": r"com\.google\.android\.gms-\d+\.apk$",
        "source": "GitHub",
        "description": "microG Services - reimplementação aberta dos Google Play Services.",
    },
    {
        "name": "com.android.vending",
        "repo": "microg/GmsCore",
        "asset_regex": r"com\.android\.vending-\d+\.apk$",
        "source": "GitHub",
        "description": "microG Companion (Vending) - complemento para apps que dependem da Play Store.",
        "isTopLevel": False,
    },
]

# Apps from F-Droid (latest)
FDROID_APPS = [
    {
        "name": "com.aurora.store",
        "fdroid": "com.aurora.store",
        "source": "GitHub",
        "description": "Aurora Store - cliente alternativo para a Play Store, focado em privacidade.",
    },
]

# Packages to copy from GrapheneOS repo metadata (kept as-is)
COPY_FROM_GRAPHENEOS = [
    "com.google.android.markup",
    "app.vanadium.browser",
    "app.vanadium.config",
    "app.vanadium.webview",
    "app.accrescent.client",
]

def gh_get(url):
    req = urllib.request.Request(url, headers={
        "Accept": "application/vnd.github+json",
        "User-Agent": "repo-generator",
        **({"Authorization": f"Bearer {os.environ['GITHUB_TOKEN']}"} if os.environ.get("GITHUB_TOKEN") else {}),
    })
    with urllib.request.urlopen(req, timeout=60) as r:
        return json.loads(r.read())

def download(url, path):
    req = urllib.request.Request(url, headers={"User-Agent": "repo-generator"})
    with urllib.request.urlopen(req, timeout=300) as r, open(path, "wb") as f:
        while True:
            b = r.read(1024 * 256)
            if not b: break
            f.write(b)

def sha256_hex(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1024 * 256), b""):
            h.update(chunk)
    return h.hexdigest()

def run(*args):
    return subprocess.check_output(args, text=True).strip()

def aapt_badging(aapt, apk):
    out = run(aapt, "dump", "badging", apk)
    def m(pat):
        mm = re.search(pat, out)
        return mm.group(1) if mm else None
    return {
        "package": m(r"package: name='([^']+)'"),
        "versionCode": int(m(r"versionCode='(\d+)'")),
        "versionName": m(r"versionName='([^']*)'") or "",
        "label": m(r"application-label:'([^']*)'") or m(r"application: label='([^']*)'") or "",
        "minSdk": int(m(r"sdkVersion:'(\d+)'") or "0"),
    }

def cert_sha256(apksigner, apk):
    out = subprocess.check_output([apksigner, "verify", "--print-certs", "--verbose", apk], text=True, stderr=subprocess.STDOUT)
    m = re.search(r"certificate SHA-256 digest: ([0-9a-fA-F: ]+)", out)
    if not m:
        raise SystemExit(f"no cert digest for {apk}\n{out[:500]}")
    return m.group(1).replace(":", "").replace(" ", "").lower()

def build_fdroid_package(spec, aapt, apksigner, tmpdir):
    info = gh_get(f"https://f-droid.org/api/v1/packages/{spec['fdroid']}")
    # pick highest versionCode
    pkg = sorted(info.get("packages", []), key=lambda x: x.get("versionCode", 0))[-1]
    version_code = pkg["versionCode"]
    version_name = pkg.get("versionName", str(version_code))
    url = f"https://f-droid.org/repo/{spec['fdroid']}_{version_code}.apk"
    apk_path = os.path.join(tmpdir, f"{spec['name']}_{version_code}.apk")
    print(f"downloading fdroid {spec['fdroid']} {version_name} ({version_code})", file=sys.stderr)
    download(url, apk_path)
    badging = aapt_badging(aapt, apk_path)
    if badging["package"] != spec["name"]:
        raise SystemExit(f"package mismatch: expected {spec['name']} got {badging['package']}")
    cert = cert_sha256(apksigner, apk_path)
    apk_hash = sha256_hex(apk_path)
    size = os.path.getsize(apk_path)
    label = badging["label"] or spec["name"]
    return spec["name"], {
        "source": spec["source"],
        "description": spec.get("description", ""),
        "signatures": [cert],
        "noCode": False,
        "isTopLevel": spec.get("isTopLevel", True),
        "isSharedLibrary": False,
        "variants": {
            str(version_code): {
                "label": label,
                "versionName": version_name,
                "minSdk": badging["minSdk"] or 21,
                "channel": "stable",
                "apks": [url],
                "apkHashes": [apk_hash],
                "apkSizes": [size],
                "apkBrSizes": [size],
                "apkBrHashes": [apk_hash],
            }
        },
    }

def build_github_package(spec, aapt, apksigner, tmpdir):
    rel = gh_get(f"https://api.github.com/repos/{spec['repo']}/releases/latest")
    assets = rel.get("assets", [])
    asset = None
    for a in assets:
        if re.search(spec["asset_regex"], a["name"]):
            asset = a
            break
    if not asset:
        raise SystemExit(f"no asset matching {spec['asset_regex']} in {spec['repo']}")
    apk_path = os.path.join(tmpdir, asset["name"])
    print(f"downloading {spec['repo']} {rel['tag_name']} -> {asset['name']}", file=sys.stderr)
    download(asset["browser_download_url"], apk_path)
    badging = aapt_badging(aapt, apk_path)
    if badging["package"] != spec["name"]:
        raise SystemExit(f"package mismatch: expected {spec['name']} got {badging['package']}")
    cert = cert_sha256(apksigner, apk_path)
    digest = asset.get("digest") or ""
    apk_hash = digest.replace("sha256:", "") if digest.startswith("sha256:") else sha256_hex(apk_path)
    size = asset["size"]
    label = badging["label"] or spec["name"]
    version_code = badging["versionCode"]
    version_name = badging["versionName"] or rel.get("tag_name", "").lstrip("v")
    return spec["name"], {
        "source": spec["source"],
        "description": spec.get("description", ""),
        "signatures": [cert],
        "noCode": False,
        "isTopLevel": spec.get("isTopLevel", True),
        "isSharedLibrary": False,
        "variants": {
            str(version_code): {
                "label": label,
                "versionName": version_name,
                "minSdk": badging["minSdk"] or 21,
                "channel": "stable",
                "apks": [asset["browser_download_url"]],
                "apkHashes": [apk_hash],
                "apkSizes": [size],
                "apkBrSizes": [size],
                "apkBrHashes": [apk_hash],
            }
        },
    }

def fetch_grapheneos_packages():
    req = urllib.request.Request(GRAPHENEOS_META, headers={"User-Agent": "repo-generator"})
    data = urllib.request.urlopen(req, timeout=60).read()
    # sjson: json + \n + 100 bytes sig + \n
    obj = json.loads(data[:-102])
    base = "https://apps.grapheneos.org"
    out = {}
    for name in COPY_FROM_GRAPHENEOS:
        if name not in obj["packages"]:
            print(f"warning: {name} not found in grapheneos metadata", file=sys.stderr)
            continue
        pkg = obj["packages"][name]
        # rewrite icon to absolute URL so it works when hosted on our repo
        icon_type = pkg.get("iconType")
        if icon_type:
            pkg["iconUrl"] = f"{base}/packages/{name}/icon.{icon_type}"
        # rewrite apk names to absolute URLs
        for v in pkg.get("variants", {}).values():
            v["apks"] = [f"{base}/packages/{name}/{v.get('versionCode')}/{apk}" if not str(apk).startswith("https://") else apk for apk in v.get("apks", [])]
            # direct full-apk downloads: make br size/hash reflect the actual downloaded file
            if v.get("apkSizes"):
                v["apkBrSizes"] = list(v["apkSizes"])
                v["apkBrHashes"] = list(v.get("apkHashes", []))
        out[name] = pkg
    return out

def main():
    aapt = os.environ.get("AAPT2", "aapt2")
    apksigner = os.environ.get("APKSIGNER", "apksigner")
    packages = fetch_grapheneos_packages()
    with tempfile.TemporaryDirectory() as tmpdir:
        for spec in GITHUB_APPS:
            name, pkg = build_github_package(spec, aapt, apksigner, tmpdir)
            packages[name] = pkg
        for spec in FDROID_APPS:
            name, pkg = build_fdroid_package(spec, aapt, apksigner, tmpdir)
            packages[name] = pkg
    meta = {
        "time": int(__import__("time").time()),
        "packages": packages,
    }
    REPO_DIR.mkdir(parents=True, exist_ok=True)
    out = REPO_DIR / "metadata.1.json"
    # keep previous timestamp when package content is unchanged (avoids noisy commits)
    if out.exists():
        try:
            old = json.loads(out.read_text())
            if old.get("packages") == packages and isinstance(old.get("time"), int):
                meta["time"] = old["time"]
        except Exception:
            pass
    out.write_text(json.dumps(meta, ensure_ascii=False, separators=(",", ":")) + "\n")
    print(f"wrote {out} ({len(packages)} packages)", file=sys.stderr)

if __name__ == "__main__":
    main()
