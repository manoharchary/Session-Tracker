/**
 * server.js — Session Tracking Demo (Node.js / Express)
 *
 * Demonstrates three session-tracking mechanisms:
 *   1. Cookies       → GET /cookie?item=Book&action=add
 *   2. URL Rewriting → GET /urlrewrite?item=Book&history=...&visits=N
 *   3. HttpSession   → GET /session?item=Book&action=add   (server-side Map)
 *
 * Run:  node server.js
 * Open: http://localhost:3000
 */

const express    = require('express');
const cookieParser = require('cookie-parser');
const path       = require('path');
const crypto     = require('crypto');

const app  = express();
const PORT = 3000;

app.use(cookieParser());
app.use(express.static(__dirname));   // serve index.html

// ── In-memory session store (equivalent to Tomcat's HttpSession store) ──────
const sessionStore = new Map();   // sessionId → { history, visitCount, createdAt, username }
const SESSION_MAX_MS = 30 * 60 * 1000;  // 30 minutes

function getOrCreateSession(req, res) {
    let sid = req.cookies['JSESSIONID'];
    let sess = sid ? sessionStore.get(sid) : null;

    // Expire stale sessions
    if (sess && Date.now() - sess.lastAccessed > SESSION_MAX_MS) {
        sessionStore.delete(sid);
        sess = null;
    }

    if (!sess) {
        sid  = crypto.randomBytes(24).toString('hex');
        sess = {
            history:     [],          // [ { item, ts } ]
            visitCount:  0,
            createdAt:   fmt(new Date()),
            username:    'Guest',
            lastAccessed: Date.now()
        };
        sessionStore.set(sid, sess);
        res.cookie('JSESSIONID', sid, { httpOnly: true, maxAge: SESSION_MAX_MS });
    } else {
        sess.lastAccessed = Date.now();
    }
    return { sid, sess };
}

// ── Shared HTML helpers ───────────────────────────────────────────────────────
function ts() { return new Date().toTimeString().slice(0, 8); }
function fmt(d) { return d.toISOString().replace('T', ' ').slice(0, 19); }
function esc(s) { return String(s ?? '').replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;'); }

const sharedCSS = `
<link href="https://fonts.googleapis.com/css2?family=Inter:wght@300;400;500;600;700&display=swap" rel="stylesheet">
<style>
*, *::before, *::after{box-sizing:border-box;margin:0;padding:0}
:root{--bg:#0f1117;--surface:#1a1d27;--border:#2a2d3e;--text:#e2e8f0;--muted:#94a3b8;--radius:14px}
body{font-family:'Inter',sans-serif;background:var(--bg);color:var(--text);min-height:100vh;padding-bottom:3rem}
.topbar{padding:2rem;text-align:center;margin-bottom:2rem}
.topbar h1{font-size:1.8rem;font-weight:700;color:#fff}
.container{max-width:860px;margin:0 auto;padding:0 1rem}
.stats-row{display:grid;grid-template-columns:repeat(auto-fit,minmax(190px,1fr));gap:1rem;margin-bottom:1.6rem}
.stat-card{background:var(--surface);border:1px solid var(--border);border-radius:var(--radius);padding:1.1rem 1.4rem;display:flex;align-items:center;gap:1rem}
.stat-icon{font-size:1.8rem}
.stat-label{color:var(--muted);font-size:.78rem;font-weight:500;margin-bottom:.15rem}
.stat-value{font-size:1.1rem;font-weight:700}
.card{background:var(--surface);border:1px solid var(--border);border-radius:var(--radius);padding:1.6rem;margin-bottom:1.4rem}
.card h2{font-size:1.1rem;font-weight:600;margin-bottom:1rem}
table{width:100%;border-collapse:collapse;font-size:.88rem}
th{text-align:left;padding:.55rem .8rem;background:rgba(255,255,255,.04);color:var(--muted);font-weight:500}
td{padding:.55rem .8rem;border-top:1px solid var(--border)}
tr:hover td{background:rgba(255,255,255,.03)}
.empty{color:var(--muted);font-size:.9rem;padding:.5rem 0}
.alert{padding:.85rem 1.1rem;border-radius:10px;margin-bottom:1.2rem;font-size:.9rem}
.alert.success{background:rgba(16,185,129,.12);border:1px solid rgba(16,185,129,.35);color:#34d399}
.how-it-works{background:rgba(255,255,255,.03);border:1px solid var(--border);border-radius:var(--radius);padding:1.3rem 1.6rem;margin-bottom:1.4rem}
.how-it-works h3{font-size:.95rem;font-weight:600;margin-bottom:.8rem;color:#22d3ee}
.how-it-works ol{margin-left:1.2rem}
.how-it-works li{font-size:.84rem;color:var(--muted);margin-bottom:.4rem;line-height:1.6}
.how-it-works code{background:rgba(255,255,255,.08);padding:1px 5px;border-radius:4px;font-size:.8rem;color:#e2e8f0}
.actions{display:flex;flex-wrap:wrap;gap:.7rem;margin-top:1.2rem}
.btn{display:inline-flex;align-items:center;gap:.4rem;padding:.55rem 1.1rem;border-radius:8px;font-size:.85rem;font-weight:500;text-decoration:none;border:1px solid transparent;transition:all .2s;cursor:pointer}
.btn-primary{background:#6c63ff;color:#fff}
.btn-primary:hover{background:#574fd6;transform:translateY(-1px)}
.btn-cyan{background:#22d3ee;color:#0f1117}
.btn-cyan:hover{background:#06b6d4;transform:translateY(-1px)}
.btn-amber{background:#f59e0b;color:#0f1117}
.btn-amber:hover{background:#d97706;transform:translateY(-1px)}
.btn-outline{background:transparent;border-color:var(--border);color:var(--muted)}
.btn-outline:hover{border-color:#6c63ff;color:var(--text)}
.btn-danger{background:rgba(239,68,68,.15);border-color:rgba(239,68,68,.4);color:#f87171}
.btn-danger:hover{background:rgba(239,68,68,.3)}
.btn-home{background:rgba(255,255,255,.06);border-color:var(--border);color:var(--muted)}
.btn-home:hover{color:var(--text)}
</style>`;

function head(title) {
    return `<!DOCTYPE html><html lang="en"><head>
<meta charset="UTF-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>${title} | Session Tracker</title>${sharedCSS}</head>`;
}

function statCard(icon, label, value) {
    return `<div class="stat-card"><span class="stat-icon">${icon}</span>
    <div><p class="stat-label">${label}</p><p class="stat-value">${esc(String(value))}</p></div></div>`;
}

function howItWorks(title, steps) {
    return `<div class="how-it-works"><h3>⚙️ How ${title} Works</h3><ol>
    ${steps.map(s => `<li>${s}</li>`).join('')}</ol></div>`;
}

function tableRows(entries) {
    if (!entries.length) return `<p class="empty">No items yet — click a button below to start.</p>`;
    return `<table><thead><tr><th>#</th><th>Item</th><th>Added At</th></tr></thead><tbody>
    ${entries.map((e, i) => `<tr><td>${i+1}</td><td>${esc(e.item)}</td><td>${esc(e.ts)}</td></tr>`).join('')}
    </tbody></table>`;
}

// ══════════════════════════════════════════════════════════════════════════════
// 1. COOKIE ROUTE  →  GET /cookie
// ══════════════════════════════════════════════════════════════════════════════
app.get('/cookie', (req, res) => {
    const action = req.query.action || 'add';
    const item   = req.query.item;

    if (action === 'clear') {
        res.clearCookie('cart_history');
        res.clearCookie('visit_count');
        res.clearCookie('first_visit');
        return res.redirect('/cookie?action=view');
    }

    // Read existing cookies
    let history    = req.cookies['cart_history']
                        ? decodeURIComponent(req.cookies['cart_history']) : '';
    let visits     = parseInt(req.cookies['visit_count'] || '0', 10);
    let firstVisit = req.cookies['first_visit'] || fmt(new Date());

    if (action === 'add' && item) {
        const entry = `${item.trim()}||${ts()}`;
        history = history ? `${history},${entry}` : entry;
        visits++;
        // Set cookies (1 hour)
        const opt = { httpOnly: true, maxAge: 3600 };
        res.cookie('cart_history', encodeURIComponent(history), opt);
        res.cookie('visit_count',  String(visits), opt);
        res.cookie('first_visit',  firstVisit,     { httpOnly: true, maxAge: 86400 });
    }

    const entries = history
        ? history.split(',').map(e => { const [i,t] = e.split('||'); return { item: i, ts: t || '-' }; })
        : [];

    res.send(head('Cookie Session History') + `<body>
<div class="topbar" style="background:linear-gradient(135deg,#6c63ff 0%,rgba(108,99,255,.4) 100%)">
  <h1>🍪 Cookie-Based Session Tracking</h1></div>
<div class="container">
  <div class="stats-row">
    ${statCard('🛒','Items in Cart', entries.length)}
    ${statCard('🔢','Page Visits',   visits)}
    ${statCard('📅','First Visit',   firstVisit)}
  </div>
  ${item && action==='add' ? `<div class="alert success">✅ <strong>${esc(item)}</strong> added via Cookie!</div>` : ''}
  <div class="card"><h2>🛍 Transaction History (Cookies)</h2>${tableRows(entries)}</div>
  ${howItWorks('Cookie Mechanism', [
    'Browser sends <code>GET /cookie?item=Book&action=add</code>',
    'Server reads <code>cart_history</code> cookie (if any)',
    'Appends item + timestamp, URL-encodes, writes back as <code>Set-Cookie</code>',
    'Cookie has <code>HttpOnly=true</code>, <code>Max-Age=3600</code>',
    'Browser resends cookie automatically on every request — no server storage'
  ])}
  <div class="actions">
    <a class="btn btn-primary" href="/cookie?item=Book&action=add">➕ Book</a>
    <a class="btn btn-primary" href="/cookie?item=Pen&action=add">➕ Pen</a>
    <a class="btn btn-primary" href="/cookie?item=Laptop&action=add">➕ Laptop</a>
    <a class="btn btn-outline" href="/cookie?action=view">🔄 Refresh</a>
    <a class="btn btn-danger"  href="/cookie?action=clear">🗑 Clear Cookies</a>
    <a class="btn btn-home"    href="/">🏠 Home</a>
  </div>
</div></body></html>`);
});

// ══════════════════════════════════════════════════════════════════════════════
// 2. URL REWRITING ROUTE  →  GET /urlrewrite
// ══════════════════════════════════════════════════════════════════════════════
app.get('/urlrewrite', (req, res) => {
    const item   = req.query.item;
    let history  = req.query.history ? decodeURIComponent(req.query.history) : '';
    let visits   = parseInt(req.query.visits || '0', 10);

    if (item) {
        const entry = `${item.trim()}@${ts()}`;
        history = history ? `${history}|${entry}` : entry;
        visits++;
    }

    const encHistory = encodeURIComponent(history);
    const entries    = history
        ? history.split('|').map(e => { const [i, t] = e.split('@'); return { item: i, ts: t || '-' }; })
        : [];
    const base = `/urlrewrite?history=${encHistory}&visits=${visits}&item=`;

    res.send(head('URL Rewriting Session History') + `<body>
<div class="topbar" style="background:linear-gradient(135deg,#22d3ee 0%,rgba(34,211,238,.3) 100%)">
  <h1>🔗 URL Rewriting Session Tracking</h1></div>
<div class="container">
  <div class="stats-row">
    ${statCard('🛒','Items in Cart', entries.length)}
    ${statCard('🔢','Page Visits',   visits)}
    ${statCard('🌐','Mechanism',     'URL Rewriting')}
  </div>
  ${item ? `<div class="alert success">✅ <strong>${esc(item)}</strong> appended to URL history!</div>` : ''}
  <div class="card"><h2>🛍 Transaction History (URL Rewriting)</h2>${tableRows(entries)}</div>
  <div style="background:rgba(34,211,238,.06);border:1px solid rgba(34,211,238,.25);border-radius:14px;padding:1.2rem 1.6rem;margin-bottom:1.4rem">
    <h3 style="font-size:.9rem;font-weight:600;color:#22d3ee;margin-bottom:.6rem">🔍 Current Embedded State in URL</h3>
    <code style="display:block;background:rgba(0,0,0,.35);border-radius:8px;padding:.7rem 1rem;font-size:.78rem;color:#67e8f9;word-break:break-all;margin-bottom:.5rem">
      ?history=${esc(encHistory)}&visits=${visits}</code>
    <p style="font-size:.8rem;color:var(--muted)">Entire state lives in the URL — no cookies, no server storage.</p>
  </div>
  ${howItWorks('URL Rewriting', [
    'Each link already contains the full history in its <code>href</code>',
    'Server reads <code>?item</code> and <code>?history</code> from the URL',
    'Appends <code>item@timestamp</code>, URL-encodes, embeds in new links',
    'No cookie or session object is ever created — the URL <em>is</em> the session'
  ])}
  <div class="actions">
    <a class="btn btn-cyan" href="${base}Book">➕ Book</a>
    <a class="btn btn-cyan" href="${base}Pen">➕ Pen</a>
    <a class="btn btn-cyan" href="${base}Laptop">➕ Laptop</a>
    <a class="btn btn-cyan" href="${base}Mouse">➕ Mouse</a>
    <a class="btn btn-danger" href="/urlrewrite">🔄 Reset</a>
    <a class="btn btn-home"   href="/">🏠 Home</a>
  </div>
</div></body></html>`);
});

// ══════════════════════════════════════════════════════════════════════════════
// 3. HTTP SESSION ROUTE  →  GET /session
// ══════════════════════════════════════════════════════════════════════════════
app.get('/session', (req, res) => {
    const action = req.query.action || 'add';
    const item   = req.query.item;

    if (action === 'invalidate') {
        const sid = req.cookies['JSESSIONID'];
        if (sid) { sessionStore.delete(sid); res.clearCookie('JSESSIONID'); }
        return res.redirect('/session?action=view');
    }

    const { sid, sess } = getOrCreateSession(req, res);
    sess.visitCount++;

    if (action === 'add' && item) {
        sess.history.push({ item: item.trim(), ts: ts() });
    }

    const aliveMs = Date.now() - new Date(sess.createdAt).getTime();
    const aliveSec = Math.floor(aliveMs / 1000);
    const aliveFmt = aliveSec < 60 ? `${aliveSec}s`
                   : aliveSec < 3600 ? `${Math.floor(aliveSec/60)}m ${aliveSec%60}s`
                   : `${Math.floor(aliveSec/3600)}h ${Math.floor((aliveSec%3600)/60)}m`;

    res.send(head('HttpSession Tracking History') + `<body>
<div class="topbar" style="background:linear-gradient(135deg,#f59e0b 0%,rgba(245,158,11,.3) 100%)">
  <h1>🔐 HttpSession-Based Session Tracking</h1></div>
<div class="container">
  <div class="stats-row">
    ${statCard('🛒','Items in Cart',  sess.history.length)}
    ${statCard('🔢','Page Visits',    sess.visitCount)}
    ${statCard('👤','User',           sess.username)}
    ${statCard('⏱','Session Age',    aliveFmt)}
  </div>
  ${item && action==='add' ? `<div class="alert success">✅ <strong>${esc(item)}</strong> stored in server-side session!</div>` : ''}
  <div style="background:rgba(245,158,11,.06);border:1px solid rgba(245,158,11,.3);border-radius:14px;padding:1.2rem 1.6rem;margin-bottom:1.4rem">
    <h3 style="font-size:.9rem;font-weight:600;color:#f59e0b;margin-bottom:.8rem">🆔 Session Metadata</h3>
    <div style="display:grid;grid-template-columns:repeat(auto-fit,minmax(220px,1fr));gap:.6rem">
      ${[
        ['Session ID', `<code style="font-size:.72rem">${esc(sid.slice(0,20))}…</code>`],
        ['Created At',   sess.createdAt],
        ['Last Accessed', fmt(new Date(sess.lastAccessed))],
        ['Timeout',      '30 minutes'],
        ['Total Items',  sess.history.length],
        ['Username',     sess.username]
      ].map(([l,v]) => `<div style="background:rgba(0,0,0,.25);border-radius:8px;padding:.6rem .9rem">
        <p style="font-size:.72rem;color:var(--muted);margin-bottom:.2rem">${l}</p>
        <p style="font-size:.86rem;word-break:break-all">${v}</p></div>`).join('')}
    </div>
  </div>
  <div class="card"><h2>🛍 Transaction History (HttpSession)</h2>${tableRows(sess.history)}</div>
  ${howItWorks('HttpSession', [
    'Server generates a unique <code>JSESSIONID</code>, stores in a <code>HttpOnly</code> cookie',
    'Session data (history, visitCount, username) lives in server memory',
    'Browser sends <code>JSESSIONID</code> cookie → server looks up session by ID',
    'Items added: <code>sess.history.push({ item, ts })</code>',
    'Session expires after 30 min of inactivity or on explicit <code>invalidate()</code>'
  ])}
  <div class="actions">
    <a class="btn btn-amber" href="/session?item=Book&action=add">➕ Book</a>
    <a class="btn btn-amber" href="/session?item=Pen&action=add">➕ Pen</a>
    <a class="btn btn-amber" href="/session?item=Laptop&action=add">➕ Laptop</a>
    <a class="btn btn-amber" href="/session?item=Mouse&action=add">➕ Mouse</a>
    <a class="btn btn-outline" href="/session?action=view">🔄 Refresh</a>
    <a class="btn btn-danger"  href="/session?action=invalidate">🗑 Invalidate</a>
    <a class="btn btn-home"    href="/">🏠 Home</a>
  </div>
</div></body></html>`);
});

// ══════════════════════════════════════════════════════════════════════════════
// Start server
// ══════════════════════════════════════════════════════════════════════════════
app.listen(PORT, () => {
    console.log(`\n✅  Session Tracker running at http://localhost:${PORT}`);
    console.log(`   🍪  Cookies      → http://localhost:${PORT}/cookie?item=Book&action=add`);
    console.log(`   🔗  URL Rewrite  → http://localhost:${PORT}/urlrewrite?item=Book`);
    console.log(`   🔐  HttpSession  → http://localhost:${PORT}/session?item=Book&action=add\n`);
});
