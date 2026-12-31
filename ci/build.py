"""Packs the add-on: dist/deathbreakdown-bedrock-<version>.mcaddon (and .mcpack). Same input, same bytes."""
import json, pathlib, zipfile
root = pathlib.Path(__file__).resolve().parent.parent
pack, dist = root / "pack", root / "dist"
version = ".".join(map(str, json.loads((pack / "manifest.json").read_text())["header"]["version"]))
dist.mkdir(exist_ok=True)
files = [f for f in sorted(pack.rglob("*")) if f.is_file() and f.suffix != ".ts"]
def write(name, prefix):
    with zipfile.ZipFile(dist / name, "w", zipfile.ZIP_DEFLATED) as z:
        for f in files:
            info = zipfile.ZipInfo(prefix + f.relative_to(pack).as_posix(), (2026, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(info, f.read_bytes())
    print(dist / name)
write(f"deathbreakdown-bedrock-{version}.mcpack", "")
write(f"deathbreakdown-bedrock-{version}.mcaddon", "DeathBreakdown_BP/")
