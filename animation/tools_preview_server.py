"""Live review page for the animation work: http://127.0.0.1:8790

  .venv/bin/python tools_preview_server.py [port]

Shows only what is waiting for review, refreshing every 3 s:
  - the status line (renders/status.txt)
  - "Next steps" and the review items from renders/review/manifest.json (tools_review.py):
      {"next_steps": "...", "items": [{"title": "...", "note": "what to look at",
                                       "before": "renders/review/x_before.png",
                                       "after": "renders/review/x_after.png"}, ...]}
    an item may also carry "clip": "output/<character>/<id>/preview.mp4" for a looping clip
When the owner approves, the items are cleared (tools_review.py clear), so the page always shows
the open feedback only. Local only (binds 127.0.0.1), standard library.
"""
import json
import sys
import time
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import unquote, urlparse

A = Path(__file__).resolve().parent
PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 8790
MANIFEST = A / "renders/review/manifest.json"
FEEDBACK = A / "renders/review/feedback.json"      # {"<character>/<id>": {"verdict": "ok|broken", "note": "...", "t": epoch}}


def _stamp(rel):
    p = A / rel
    return p.stat().st_mtime if p.exists() else 0


def verified(ch, cid):
    """A clip is shown only when it comes from the current pipeline and passed every check:
    rendered with 0 glitches, joints / loads / reach / torso inside their limits, packaged after
    that render, loop seam ok and not cropped."""
    d = A / "output" / ch / cid
    rj, lc, pv = d / "render.json", d / "loop-check.txt", d / "preview.mp4"
    try:
        if not (rj.exists() and lc.exists() and pv.exists()):
            return False
        start = float((A / "renders/run_start.txt").read_text()) if (A / "renders/run_start.txt").exists() else 0.0
        if rj.stat().st_mtime < start:
            return False                                   # rendered before the current run (older code): never shown
        if pv.stat().st_mtime < rj.stat().st_mtime or lc.stat().st_mtime < rj.stat().st_mtime:
            return False                                   # packaged before the latest render: stale
        r = json.loads(rj.read_text())
        if r.get("skipped") or r.get("glitches", 1) != 0 or "glitches" not in r:
            return False
        if (r.get("joint_deg", 99) > 2.0 or r.get("clip_mm", 99) > 8.0 or r.get("reach_mm", 99) > 5.0
                or r.get("torso_mm", 99) > 12.0):
            return False
        t = lc.read_text()
        return "seam ok: True" in t and "cropped at frame edge: False" in t
    except Exception:
        return False


def state():
    m = json.loads(MANIFEST.read_text()) if MANIFEST.exists() else {"next_steps": "", "items": []}
    items = []
    for it in m.get("items", []):
        it = dict(it)
        for k in ("before", "after", "clip"):
            if it.get(k):
                it[k] = {"url": "/" + it[k], "t": _stamp(it[k]), "ok": (A / it[k]).exists()}
        items.append(it)
    fbs = json.loads(FEEDBACK.read_text()) if FEEDBACK.exists() else {}
    rp = A / "renders/review/released.json"
    released = json.loads(rp.read_text()) if rp.exists() else {}
    gallery, hidden = [], 0
    for g in m.get("gallery", []):
        row = {"id": g["id"], "title": g.get("title", g["id"])}
        any_ok = False
        for ch in ("male", "female"):
            rel = f"output/{ch}/{g['id']}/preview.mp4"
            ok = verified(ch, g["id"])
            f = fbs.get(f"{ch}/{g['id']}")
            if ok and f and f.get("verdict") == "broken":
                rel_t = released.get(f"{ch}/{g['id']}", 0)
                rj = A / "output" / ch / g["id"] / "render.json"
                if not (rel_t > f.get("t", 0) and rj.exists() and rj.stat().st_mtime <= rel_t + 1):
                    ok = False                      # marked broken: hidden until the fix is released (renders/review/released.json)
            any_ok |= ok
            row[ch] = {"url": "/" + rel, "t": _stamp(rel), "ok": ok}
        if any_ok:
            gallery.append(row)
        else:
            hidden += 1
        early = []
    for cid in m.get("preview", []):
        rel = f"output/male/{cid}/preview.mp4"
        note = ""
        try:
            r = json.loads((A / "output/male" / cid / "render.json").read_text())
            bad = [n for n, k, lim in (("joint range", "joint_deg", 2.0), ("weight through body", "clip_mm", 8.0),
                                       ("hand off bar", "reach_mm", 5.0), ("torso", "torso_mm", 12.0))
                   if r.get(k, 0) > lim]
            note = ("glitches: %d" % r.get("glitches", 0)) + (" | over limit: " + ", ".join(bad) if bad else " | all checks ok")
            if r.get("joint_deg", 0) > 2.0:
                note += " (" + r.get("joint_where", "") + ")"
        except Exception:
            pass
        early.append({"id": cid, "note": note, "url": "/" + rel, "t": _stamp(rel), "ok": (A / rel).exists()})
    status = (A / "renders/status.txt").read_text().strip() if (A / "renders/status.txt").exists() else ""
    fb = json.loads(FEEDBACK.read_text()) if FEEDBACK.exists() else {}
    pending = sorted(({"key": k, "note": v.get("note", ""), "t": v.get("t", 0)} for k, v in fb.items()
                      if v.get("verdict") == "broken" and released.get(k, 0) <= v.get("t", 0)), key=lambda r: -r["t"])
    return {"pending": pending, "feedback": fb, "status": status, "next_steps": m.get("next_steps", ""), "items": items, "gallery": gallery, "hidden": hidden, "early": early,
            "gallery_title": m.get("gallery_title", "Clips"), "now": time.time()}


PAGE = """<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>RepIo animation review</title><style>
:root{--bg:#121212;--panel:#1c1a19;--line:#2c2826;--ink:#ece7df;--muted:#a39b90;--mint:#00bfa5}
body{margin:0;background:var(--bg);color:var(--ink);font:15px/1.5 system-ui,sans-serif}
main{max-width:1400px;margin:0 auto;padding:20px 16px 60px;display:flex;flex-direction:column;gap:18px}
h1{font-size:20px;margin:0}
.box{background:var(--panel);border:1px solid var(--line);border-radius:10px;padding:12px 16px}
#status{border-left:4px solid var(--mint)}
#next{border-left:4px solid #ffb347;white-space:pre-wrap}
.item{background:var(--panel);border:1px solid var(--line);border-radius:12px;overflow:hidden}
.item h2{font-size:16px;margin:0;padding:10px 14px 0}
.item p{margin:4px 14px 10px;color:var(--muted)}
.pair{display:grid;grid-template-columns:1fr 1fr;gap:2px;background:var(--line)}
.pair figure{margin:0;background:var(--bg);position:relative}
.pair img,.pair video{display:block;width:100%}
.pair figcaption{position:absolute;top:8px;left:10px;font-size:12px;font-weight:600;letter-spacing:.06em;
 text-transform:uppercase;background:rgba(0,0,0,.55);padding:2px 8px;border-radius:6px}
.after figcaption{color:var(--mint)}
.empty{color:var(--muted);text-align:center;padding:40px}
.clip{background:var(--panel);border:1px solid var(--line);border-radius:10px;overflow:hidden}
.clip .two{display:grid;grid-template-columns:1fr 1fr;gap:2px;background:var(--line)}
.clip video{display:block;width:100%;background:var(--bg)}
.clip .na{background:var(--bg);color:var(--muted);font-size:12px;display:grid;place-items:center;min-height:120px}
.clip .cap{padding:6px 10px;font-size:13px}
@media(max-width:700px){.pair{grid-template-columns:1fr}}
</style></head><body><main>
<h1>RepIo animation &middot; review</h1>
<div class="box" id="status">waiting...</div>
<div class="box" id="next"></div>
<div id="items"></div>
<h2 id="etitle" style="font-size:16px;margin:8px 0 0;color:#ffb347"></h2>
<div id="early" style="display:grid;grid-template-columns:repeat(auto-fill,minmax(260px,1fr));gap:12px"></div>
<div id="pending" class="box" style="display:none;border-left:4px solid #ff6b6b;font-size:13px"></div>
<h2 id="gtitle" style="font-size:16px;margin:8px 0 0;color:var(--muted)"></h2>
<div id="gallery" style="display:grid;grid-template-columns:repeat(auto-fill,minmax(300px,1fr));gap:12px"></div>
</main><script>
let last='';
function fig(cls,label,x){if(!x)return '';if(!x.ok)return `<figure class="${cls}"><figcaption>${label}</figcaption><div class="empty">rendering...</div></figure>`;
 const src=`${x.url}?t=${x.t}`;return x.url.endsWith('.mp4')?`<figure class="${cls}"><figcaption>${label}</figcaption><video src="${src}" autoplay loop muted playsinline></video></figure>`
 :`<figure class="${cls}"><figcaption>${label}</figcaption><a href="${x.url}" target="_blank"><img src="${src}"></a></figure>`}
async function tick(){
 const d=await (await fetch('/api/state')).json();
 document.getElementById('status').textContent=d.status||'idle';
 const n=document.getElementById('next');n.textContent=d.next_steps||'';n.style.display=d.next_steps?'block':'none';
 const key=JSON.stringify(d.items);if(key===last)return;last=key;
 document.getElementById('items').innerHTML=d.items.length?d.items.map(it=>`<div class="item"><h2>${it.title}</h2><p>${it.note||''}</p>
  <div class="pair">${fig('before','before',it.before)}${fig('after','after',it.after||it.clip)}</div></div>`).join('<div style="height:14px"></div>')
  :'<div class="box empty">Nothing waiting for review.</div>';
}
let lastg='',laste='';
function fbui(id,ch,fb){const k=ch+'/'+id,f=fb[k]||{};const c=f.verdict==='ok'?'#00bfa5':f.verdict==='broken'?'#ff6b6b':'#a39b90';
 return `<div style="margin-top:4px;font-size:12px"><span style="color:${c}">${ch}: ${f.verdict||'no feedback'}</span> <button onclick="sendfb('${k}','ok')">looks good</button> <button onclick="sendfb('${k}','broken')">broken</button> <input id="n_${k}" placeholder="what is wrong?" value="${(f.note||'').replace(/"/g,'&quot;')}" style="width:40%;background:#121212;color:#ece7df;border:1px solid #2c2826;border-radius:4px"></div>`}
async function sendfb(k,v){const n=document.getElementById('n_'+k);await fetch('/api/feedback',{method:'POST',body:JSON.stringify({key:k,verdict:v,note:n?n.value:''})});gtick()}
async function gtick(){
 const d=await (await fetch('/api/state')).json();
 const ek=JSON.stringify(d.early);if(ek!==laste){laste=ek;
  document.getElementById('etitle').textContent=d.early.length?'Early look (male, from the running render) - '+d.early.length+' clips, not yet fully verified; each shows its check result':'';
  document.getElementById('early').innerHTML=d.early.map(e=>`<div class="clip">${e.ok?`<video src="${e.url}?t=${e.t}" poster="${e.url.replace('preview.mp4','poster.webp')}?t=${e.t}" autoplay loop muted playsinline controls></video>`:'<div class="na">packaging...</div>'}<div class="cap"><b>${e.id}</b><br><span style="color:var(--muted)">${e.note}</span></div></div>`).join('')}
 document.getElementById('gtitle').textContent=d.gallery_title+' - verified clips only: '+d.gallery.length+' shown, '+d.hidden+' not shown (still rendering, failing a check, or marked broken and waiting for the fix)';
 const pe=document.getElementById('pending');pe.style.display=d.pending.length?'block':'none';
 pe.innerHTML=d.pending.length?'<b>Your reports - received and saved ('+d.pending.length+' waiting for a fix; the clips are hidden until fixed)</b><br>'+d.pending.map(r=>r.key+(r.note?': '+r.note:'')).join('<br>'):'';
 const root=document.getElementById('gallery');const want=new Set(d.gallery.map(g=>'c_'+g.id));
 [...root.children].forEach(el=>{if(!want.has(el.id))el.remove()});
 let prev=null;
 d.gallery.forEach(g=>{
  let el=document.getElementById('c_'+g.id);
  const sig=JSON.stringify(['male','female'].map(ch=>[g[ch].ok,g[ch].t]));
  if(!el){el=document.createElement('div');el.className='clip';el.id='c_'+g.id;el.innerHTML='<div class="two"></div><div class="cap"></div>';root.insertBefore(el,prev?prev.nextSibling:root.firstChild)}
  if(el.dataset.sig!==sig){el.dataset.sig=sig;
   el.firstChild.innerHTML=['male','female'].map(ch=>g[ch].ok?
    `<video src="${g[ch].url}?t=${g[ch].t}" poster="${g[ch].url.replace('preview.mp4','poster.webp')}?t=${g[ch].t}" autoplay loop muted playsinline controls></video>`:`<div class="na">${ch}: not verified</div>`).join('')}
  const fsig=JSON.stringify(['male','female'].map(ch=>d.feedback[ch+'/'+g.id]||null));
  const cap=el.lastChild;
  if(cap.dataset.fsig!==fsig && !cap.contains(document.activeElement)){cap.dataset.fsig=fsig;
   cap.innerHTML=`<b>${g.title}</b> ${['male','female'].map(ch=>fbui(g.id,ch,d.feedback)).join('')}`}
  prev=el});
}
tick();setInterval(tick,3000);gtick();setInterval(gtick,5000);
</script></body></html>"""


class H(SimpleHTTPRequestHandler):
    def __init__(self, *a, **k):
        super().__init__(*a, directory=str(A), **k)

    def log_message(self, *a):
        pass

    def do_POST(self):
        if urlparse(self.path).path != "/api/feedback":
            self.send_error(404)
            return
        try:
            d = json.loads(self.rfile.read(int(self.headers.get("Content-Length", 0))))
            fb = json.loads(FEEDBACK.read_text()) if FEEDBACK.exists() else {}
            fb[d["key"]] = {"verdict": d["verdict"], "note": d.get("note", ""), "t": time.time()}
            FEEDBACK.parent.mkdir(parents=True, exist_ok=True)
            FEEDBACK.write_text(json.dumps(fb, indent=1))
            self.send_response(200)
        except Exception:
            self.send_response(400)
        self.send_header("Content-Length", "0")
        self.end_headers()

    def do_GET(self):
        path = unquote(urlparse(self.path).path)
        if path in ("/", "/index.html"):
            body, ctype = PAGE.encode(), "text/html; charset=utf-8"
        elif path == "/api/state":
            body, ctype = json.dumps(state()).encode(), "application/json"
        else:
            if not (path.startswith("/renders/") or path.startswith("/output/")):
                self.send_error(404)
                return
            f = A / path.lstrip("/")
            rng = self.headers.get("Range")
            if f.is_file() and rng and rng.startswith("bytes="):           # browsers need Range for video
                size = f.stat().st_size
                a0, _, a1 = rng[6:].partition("-")
                start = int(a0) if a0 else max(0, size - int(a1))
                end = min(int(a1), size - 1) if (a0 and a1) else size - 1
                with f.open("rb") as fh:
                    fh.seek(start)
                    data = fh.read(end - start + 1)
                self.send_response(206)
                self.send_header("Content-Type", self.guess_type(str(f)))
                self.send_header("Content-Range", f"bytes {start}-{end}/{size}")
                self.send_header("Accept-Ranges", "bytes")
                self.send_header("Content-Length", str(len(data)))
                self.send_header("Cache-Control", "no-store")
                self.end_headers()
                self.wfile.write(data)
                return
            return super().do_GET()
        self.send_response(200)
        self.send_header("Content-Type", ctype)
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)


print(f"live review page: http://127.0.0.1:{PORT}")
ThreadingHTTPServer(("127.0.0.1", PORT), H).serve_forever()
