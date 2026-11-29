"""Live preview page for the animation work: http://127.0.0.1:8790

  .venv/bin/python tools_preview_server.py [port]

Shows, newest first and refreshing every 3 s: the status line (renders/status.txt), the latest test
stills (renders/tests), every packaged clip per character (output/<character>/<id>/preview.mp4),
the QA table (output/qa.csv) and the review sheets. Local only (binds 127.0.0.1), standard library.
"""
import csv
import json
import sys
import time
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import unquote, urlparse

A = Path(__file__).resolve().parent
PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 8790


def state():
    tests = sorted((A / "renders/tests").glob("*.png"), key=lambda p: p.stat().st_mtime, reverse=True)[:36]
    clips = {}
    for p in sorted((A / "output").glob("*/*/preview.mp4")):
        char, eid = p.parent.parent.name, p.parent.name
        clips.setdefault(eid, {})[char] = {"url": "/" + str(p.relative_to(A)), "t": p.stat().st_mtime}
    qa = list(csv.DictReader((A / "output/qa.csv").open())) if (A / "output/qa.csv").exists() else []
    sheets = [s for s in ("output/muscles/atlas.png", "output/equipment/equipment-sheet.png",
                          "output/character/head.png") if (A / s).exists()]
    pairs = {}
    for p in sorted((A / "renders/compare").glob("*_*.png")):
        key, tag = p.stem.rsplit("_", 1)
        pairs.setdefault(key, {})[tag] = {"url": "/" + str(p.relative_to(A)), "t": p.stat().st_mtime}
    status = (A / "renders/status.txt").read_text().strip() if (A / "renders/status.txt").exists() else ""
    return {"status": status, "now": time.time(),
            "tests": [{"url": "/" + str(p.relative_to(A)), "name": p.stem, "t": p.stat().st_mtime} for p in tests],
            "clips": clips, "qa": qa, "compare": pairs,
            "sheets": [{"url": "/" + s, "t": (A / s).stat().st_mtime} for s in sheets]}


PAGE = """<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>RepIo animation - live</title><style>
:root{--bg:#121212;--panel:#1c1a19;--line:#2c2826;--ink:#ece7df;--muted:#a39b90;--mint:#00bfa5}
body{margin:0;background:var(--bg);color:var(--ink);font:14px/1.5 system-ui,sans-serif}
main{max-width:1500px;margin:0 auto;padding:20px 16px 60px;display:flex;flex-direction:column;gap:22px}
h1{font-size:20px;margin:0}h2{font-size:15px;margin:0 0 10px;color:var(--muted);font-weight:600;text-transform:uppercase;letter-spacing:.06em}
#status{background:var(--panel);border:1px solid var(--line);border-left:4px solid var(--mint);padding:10px 14px;border-radius:8px}
.grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(260px,1fr));gap:12px}
.card{background:var(--panel);border:1px solid var(--line);border-radius:10px;overflow:hidden}
.card img,.card video{display:block;width:100%;background:var(--bg)}
.cap{padding:6px 10px;font-size:12px;color:var(--muted);display:flex;justify-content:space-between;gap:8px}
.new{color:var(--mint);font-weight:600}
.pair{display:grid;grid-template-columns:1fr 1fr;gap:2px;background:var(--line)}
.pair div{background:var(--bg);min-height:80px;display:grid;place-items:center;color:var(--muted);font-size:12px}
table{border-collapse:collapse;width:100%;font-size:12px}td,th{border-bottom:1px solid var(--line);padding:4px 8px;text-align:left}
.pass{color:var(--mint)}.check{color:#ffb347}.wide img{width:100%}
</style></head><body><main>
<h1>RepIo animation &middot; live preview</h1><div id="status">waiting...</div>
<section><h2>Before | after</h2><div class="grid" id="compare"></div></section>
<section><h2>Latest test renders</h2><div class="grid" id="tests"></div></section>
<section><h2>Clips (male | female)</h2><div class="grid" id="clips"></div></section>
<section><h2>Quality checks</h2><div id="qa"></div></section>
<section><h2>Sheets</h2><div class="grid" id="sheets"></div></section>
</main><script>
let seen={};
function ago(t,now){const s=Math.round(now-t);return s<60?s+' s ago':s<3600?Math.round(s/60)+' min ago':Math.round(s/3600)+' h ago'}
async function tick(){
 const r=await fetch('/api/state');const d=await r.json();
 document.getElementById('status').textContent=d.status||'idle';
 const T=document.getElementById('tests');
 T.innerHTML=d.tests.map(x=>`<div class="card"><img src="${x.url}?t=${x.t}" loading="lazy"><div class="cap"><span>${x.name}</span><span class="${d.now-x.t<120?'new':''}">${ago(x.t,d.now)}</span></div></div>`).join('');
 document.getElementById('compare').innerHTML=Object.entries(d.compare).map(([k,c])=>`<div class="card"><div class="pair">${['before','after'].map(t=>c[t]?`<a href="${c[t].url}" target="_blank"><img src="${c[t].url}?t=${c[t].t}"></a>`:`<div>${t}: pending</div>`).join('')}</div><div class="cap"><span>${k}</span><span>before | after</span></div></div>`).join('')||'none yet';
 const C=document.getElementById('clips');const key=JSON.stringify(d.clips);
 if(seen.clips!==key){seen.clips=key;C.innerHTML=Object.entries(d.clips).map(([id,c])=>`<div class="card"><div class="pair">${['male','female'].map(ch=>c[ch]?`<video src="${c[ch].url}?t=${c[ch].t}" autoplay loop muted playsinline></video>`:`<div>${ch}: not rendered</div>`).join('')}</div><div class="cap"><span>${id}</span></div></div>`).join('')}
 document.getElementById('qa').innerHTML=d.qa.length?`<table><tr>${Object.keys(d.qa[0]).map(k=>`<th>${k}</th>`).join('')}</tr>${d.qa.map(r=>`<tr>${Object.entries(r).map(([k,v])=>`<td class="${k=='qa'?(v=='PASS'?'pass':'check'):''}">${v}</td>`).join('')}</tr>`).join('')}</table>`:'no batch yet';
 document.getElementById('sheets').innerHTML=d.sheets.map(x=>`<div class="card wide"><a href="${x.url}" target="_blank"><img src="${x.url}?t=${x.t}"></a></div>`).join('');
}
tick();setInterval(tick,3000);
</script></body></html>"""


class H(SimpleHTTPRequestHandler):
    def __init__(self, *a, **k):
        super().__init__(*a, directory=str(A), **k)

    def log_message(self, *a):
        pass

    def do_GET(self):
        path = unquote(urlparse(self.path).path)
        if path in ("/", "/index.html"):
            body = PAGE.encode()
            ctype = "text/html; charset=utf-8"
        elif path == "/api/state":
            body = json.dumps(state()).encode()
            ctype = "application/json"
        else:
            if not (path.startswith("/renders/") or path.startswith("/output/")):
                self.send_error(404)
                return
            return super().do_GET()
        self.send_response(200)
        self.send_header("Content-Type", ctype)
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)


print(f"live preview: http://127.0.0.1:{PORT}")
ThreadingHTTPServer(("127.0.0.1", PORT), H).serve_forever()
