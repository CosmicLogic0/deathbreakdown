"""Prints the download URL of a Modrinth project's newest Fabric file for a Minecraft version ("" if none).
Usage: python3 ci/modrinth_jar.py <project slug> <minecraft version>. Used by CI to get the same Fabric API and Mod Menu
jars players download (Fabric API's own Maven jar for some old versions has no bundled modules)."""
import json, sys, urllib.parse, urllib.request

slug, mc = sys.argv[1], sys.argv[2]
q = urllib.parse.urlencode({'loaders': '["fabric"]', 'game_versions': json.dumps([mc])})
req = urllib.request.Request(f'https://api.modrinth.com/v2/project/{slug}/version?{q}',
                             headers={'User-Agent': 'CosmicLogic0/deathbreakdown CI'})
try:
    versions = json.load(urllib.request.urlopen(req, timeout=30))
except Exception:
    versions = []
for v in versions:
    if v.get('version_type') != 'release' and len(versions) > 1 and any(x.get('version_type') == 'release' for x in versions):
        continue
    files = v.get('files') or []
    f = next((x for x in files if x.get('primary')), files[0] if files else None)
    if f:
        print(f['url']); break
