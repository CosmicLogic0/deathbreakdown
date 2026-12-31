"""Runs the add-on on a real Bedrock Dedicated Server with simulated players.
usage: bds.py <unpacked server folder> [test script name]. The pack under test is a copy whose menus and messages are also logged."""
import json, os, pathlib, shutil, struct, subprocess, sys, threading, time
root = pathlib.Path(__file__).resolve().parent.parent
srv = pathlib.Path(sys.argv[1]).resolve()
script = sys.argv[2] if len(sys.argv) > 2 else "test.js"
PORT = os.environ.get("BDS_PORT", "19732")
KEEP = "--keep-world" in sys.argv
world = srv / "worlds" / "Bedrock level"
(srv / "server.properties").write_text("server-name=t\nenable-lan-visibility=false\ngamemode=survival\ndifficulty=normal\nallow-cheats=true\nmax-players=5\nonline-mode=false\nserver-port=" + PORT + "\nserver-portv6=" + str(int(PORT) + 1) + "\nlevel-name=Bedrock level\nlevel-type=FLAT\ncontent-log-file-enabled=false\ncontent-log-console-output-enabled=true\ndefault-player-permission-level=member\nview-distance=8\ntick-distance=4\n")
if not KEEP: shutil.rmtree(srv / "worlds", ignore_errors=True)
for name, src in (("db", root / "pack"), ("dbtest", root / "tests" / "bds")):
    dst = srv / "development_behavior_packs" / name
    shutil.rmtree(dst, ignore_errors=True); shutil.copytree(src, dst)
m = srv / "development_behavior_packs/dbtest/manifest.json"; m.write_text(m.read_text().replace("scripts/test.js", "scripts/" + script))
if "--beta" in sys.argv: # 26.10 hides simulated players from packs that don't use the simulated player module themselves
    f = srv / "development_behavior_packs/db/manifest.json"; d = json.loads(f.read_text())
    d["dependencies"][0]["version"] = "beta"; d["dependencies"].append({"module_name": "@minecraft/server-gametest", "version": "beta"}); f.write_text(json.dumps(d))
    f = srv / "development_behavior_packs/db/scripts/main.js"; f.write_text('import "@minecraft/server-gametest";\n' + f.read_text())
if "--as-is" not in sys.argv:
    f = srv / "development_behavior_packs/db/scripts/main.js"; s = f.read_text()
    # what the player would see goes to the log too
    s = s.replace("async function menu(viewer, title, body, buttons) {", 'async function menu(viewer, title, body, buttons) {\n  console.warn("MENU " + JSON.stringify([title, body, buttons.map((b) => b[0])]));', 1)
    s = s.replace("  const recap = {\n", '  const recap = {\n', 1).replace("  remember(p, recap);", '  remember(p, recap);\n  console.warn("RECAP " + JSON.stringify(recap)); console.warn("TEXT " + JSON.stringify(core.recapText(recap, set))); console.warn("LOST " + JSON.stringify(core.dropsText(recap, set))); console.warn("BACK " + history(p).length + " " + (JSON.stringify(history(p)[0]) === JSON.stringify(recap)));', 1)
    s = s.replace("p.onScreenDisplay.setActionBar(", 'globalThis.__bar ??= 0; if (globalThis.__bar++ < 3) console.warn("BAR " + core.killer(spot.recap) + " " + where + items); p.onScreenDisplay.setActionBar(', 1)
    f.write_text(s)
    c = srv / "development_behavior_packs/db/scripts/core.js"; c.write_text(c.read_text().replace('marker: "off", markerMinutes: 5, hud: false', 'marker: "beam", markerMinutes: 5, hud: true', 1))

def start():
    p = subprocess.Popen(["./bedrock_server"], cwd=srv, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, env={**os.environ, "LD_LIBRARY_PATH": "."})
    lines = []
    def read():
        for l in p.stdout: lines.append(l.rstrip()); print(l.rstrip(), flush=True)
    threading.Thread(target=read, daemon=True).start()
    return p, lines
def wait(lines, text, secs, p):
    end = time.time() + secs
    while time.time() < end and p.poll() is None:
        if any(text in l for l in lines): return True
        time.sleep(0.2)
    return any(text in l for l in lines)
def stop(p):
    try: p.stdin.write("stop\n"); p.stdin.flush(); p.wait(20)
    except Exception: p.kill()

if not KEEP:
    p, lines = start(); wait(lines, "Server started", 40, p); stop(p)
    # switch on Beta APIs: only the test pack needs it (for simulated players)
    dat = world / "level.dat"; b = dat.read_bytes(); body = b[8:]
    tag = lambda n: b"\x01" + struct.pack("<H", len(n)) + n.encode() + b"\x01"
    exp = b"\x0a" + struct.pack("<H", 11) + b"experiments" + tag("experiments_ever_used") + tag("gametest") + tag("saved_with_toggled_experiments") + b"\x00"
    i = body.find(b"\x0a" + struct.pack("<H", 11) + b"experiments")
    if i >= 0:
        j = i + 14
        while body[j] != 0: j += 3 + struct.unpack("<H", body[j+1:j+3])[0] + 1
        body = body[:i] + exp + body[j+1:]
    else: body = body[:3] + exp + body[3:]
    dat.write_bytes(b[:4] + struct.pack("<i", len(body)) + body)
    ids = [json.loads((srv / "development_behavior_packs" / n / "manifest.json").read_text())["header"] for n in ("db", "dbtest")]
    (world / "world_behavior_packs.json").write_text(json.dumps([{"pack_id": h["uuid"], "version": h["version"]} for h in ids]))
print("=== TEST RUN", flush=True)
p, lines = start()
ok = wait(lines, "TESTS DONE", 100, p); stop(p)
bad = [l for l in lines if "FAIL" in l or "[Death Breakdown]" in l and "loaded" not in l]
print("RESULT", "PASS" if ok and not bad and any("[Death Breakdown] loaded" in l for l in lines) else "FAIL", *bad, sep="\n")
sys.exit(0 if ok and not bad else 1)
