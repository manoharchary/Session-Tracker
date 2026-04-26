import java.io.*;
import java.net.URLEncoder;
import java.net.URLDecoder;
import java.text.SimpleDateFormat;
import java.util.Date;
import javax.servlet.*;
import javax.servlet.http.*;

/**
 * CookieServlet — Session Tracking via Cookies
 *
 * Demonstrates how cookies can accumulate a transactional history for a user
 * across multiple HTTP requests without any server-side state storage.
 *
 * Cookie strategy:
 *   • "cart_history"  → URL-encoded, comma-separated list of items
 *   • "visit_count"   → increments on every request
 *   • "first_visit"   → timestamp of the very first visit
 *   Max-Age = 3600 seconds (1 hour)
 *
 * URL patterns:
 *   GET /cookie?item=<name>&action=add   → add item, redirect back
 *   GET /cookie?action=view              → display history page
 *   GET /cookie?action=clear             → delete all tracking cookies
 */
public class CookieServlet extends HttpServlet {

    private static final String HISTORY_COOKIE  = "cart_history";
    private static final String VISITS_COOKIE   = "visit_count";
    private static final String FIRST_VISIT_COOKIE = "first_visit";
    private static final int    MAX_AGE         = 3600;  // 1 hour

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        response.setContentType("text/html;charset=UTF-8");
        PrintWriter out = response.getWriter();

        String action = nvl(request.getParameter("action"), "add");
        String item   = request.getParameter("item");

        // ── Read existing cookies ──────────────────────────────────────────
        String  history    = "";
        int     visits     = 0;
        String  firstVisit = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());

        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie c : cookies) {
                switch (c.getName()) {
                    case HISTORY_COOKIE:
                        history = URLDecoder.decode(c.getValue(), "UTF-8"); break;
                    case VISITS_COOKIE:
                        visits  = safeInt(c.getValue()); break;
                    case FIRST_VISIT_COOKIE:
                        firstVisit = c.getValue(); break;
                }
            }
        }

        // ── Handle actions ─────────────────────────────────────────────────
        if ("clear".equals(action)) {
            clearCookies(response);
            response.sendRedirect("cookie?action=view");
            return;
        }

        if ("add".equals(action) && item != null && !item.trim().isEmpty()) {
            String timestamp = new SimpleDateFormat("HH:mm:ss").format(new Date());
            String entry = item.trim() + " [" + timestamp + "]";
            history = history.isEmpty() ? entry : history + "," + entry;
            visits++;

            // Write updated cookies
            addCookie(response, HISTORY_COOKIE,
                    URLEncoder.encode(history, "UTF-8"), MAX_AGE);
            addCookie(response, VISITS_COOKIE, String.valueOf(visits), MAX_AGE);
            addCookie(response, FIRST_VISIT_COOKIE, firstVisit, MAX_AGE);
        }

        // ── Render HTML ────────────────────────────────────────────────────
        String[] items = history.isEmpty() ? new String[0] : history.split(",");

        out.println(htmlHead("Cookie Session History"));
        out.println("<body>");
        out.println(topBar("🍪 Cookie-Based Session Tracking", "#6c63ff"));

        out.println("<div class='container'>");

        // Stats row
        out.println("<div class='stats-row'>");
        out.println(statCard("🛒", "Items in Cart", String.valueOf(items.length)));
        out.println(statCard("🔢", "Page Visits",   String.valueOf(visits)));
        out.println(statCard("📅", "First Visit",   firstVisit));
        out.println("</div>");

        // Last added
        if (item != null && "add".equals(action)) {
            out.println("<div class='alert success'>✅ <strong>" + esc(item) + "</strong> added to cart via Cookie!</div>");
        }

        // Transaction history table
        out.println("<div class='card'>");
        out.println("<h2>🛍 Transaction History (Cookies)</h2>");
        if (items.length == 0) {
            out.println("<p class='empty'>No items yet. Add something using the buttons below.</p>");
        } else {
            out.println("<table><thead><tr><th>#</th><th>Item</th><th>Added At</th></tr></thead><tbody>");
            for (int i = 0; i < items.length; i++) {
                String[] parts = items[i].split(" \\[");
                String   name  = parts[0];
                String   time  = parts.length > 1 ? parts[1].replace("]", "") : "-";
                out.println("<tr><td>" + (i + 1) + "</td><td>" + esc(name) + "</td><td>" + time + "</td></tr>");
            }
            out.println("</tbody></table>");
        }
        out.println("</div>");

        // How it works
        out.println(howItWorks(
            "Cookie Mechanism",
            new String[]{
                "Client sends GET /cookie?item=Book&action=add",
                "Servlet reads <code>cart_history</code> cookie (if any)",
                "Appends new item + timestamp to the history string",
                "Encodes history using URLEncoder and sets it back as a cookie (Max-Age=3600)",
                "Browser stores cookie and re-sends it on every subsequent request",
                "Servlet re-reads cookies to reconstruct history — <em>no server-side storage needed</em>"
            }
        ));

        // Action buttons
        out.println("<div class='actions'>");
        out.println(btn("/cookie?item=Book&action=add",   "➕ Add Book",   "btn-primary"));
        out.println(btn("/cookie?item=Pen&action=add",    "➕ Add Pen",    "btn-primary"));
        out.println(btn("/cookie?item=Laptop&action=add", "➕ Add Laptop", "btn-primary"));
        out.println(btn("/cookie?action=view",            "🔄 Refresh",   "btn-outline"));
        out.println(btn("/cookie?action=clear",           "🗑 Clear",     "btn-danger"));
        out.println(btn("index.html",                     "🏠 Home",      "btn-home"));
        out.println("</div>");

        out.println("</div>"); // container
        out.println(htmlFoot());
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private void addCookie(HttpServletResponse res, String name, String value, int age)
            throws UnsupportedEncodingException {
        Cookie c = new Cookie(name, value);
        c.setMaxAge(age);
        c.setPath("/");
        c.setHttpOnly(true);
        res.addCookie(c);
    }

    private void clearCookies(HttpServletResponse res) {
        for (String name : new String[]{ HISTORY_COOKIE, VISITS_COOKIE, FIRST_VISIT_COOKIE }) {
            Cookie c = new Cookie(name, "");
            c.setMaxAge(0);
            c.setPath("/");
            res.addCookie(c);
        }
    }

    private String nvl(String s, String def) { return (s == null || s.isEmpty()) ? def : s; }
    private int safeInt(String s) { try { return Integer.parseInt(s); } catch (Exception e) { return 0; } }
    private String esc(String s)  { return s == null ? "" : s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;"); }

    // ── Shared HTML helpers (same in all three servlets) ─────────────────────

    static String htmlHead(String title) {
        return "<!DOCTYPE html><html lang='en'><head>" +
               "<meta charset='UTF-8'><meta name='viewport' content='width=device-width,initial-scale=1'>" +
               "<title>" + title + " | Session Tracker</title>" +
               "<link href='https://fonts.googleapis.com/css2?family=Inter:wght@300;400;500;600;700&display=swap' rel='stylesheet'>" +
               sharedCSS() + "</head>";
    }

    static String htmlFoot() { return "</body></html>"; }

    static String topBar(String heading, String color) {
        return "<div class='topbar' style='--accent:" + color + "'>" +
               "<h1>" + heading + "</h1></div>";
    }

    static String statCard(String icon, String label, String value) {
        return "<div class='stat-card'><span class='stat-icon'>" + icon + "</span>" +
               "<div><p class='stat-label'>" + label + "</p>" +
               "<p class='stat-value'>" + value + "</p></div></div>";
    }

    static String howItWorks(String title, String[] steps) {
        StringBuilder sb = new StringBuilder();
        sb.append("<div class='how-it-works'><h3>⚙️ How ").append(title).append(" Works</h3><ol>");
        for (String s : steps) sb.append("<li>").append(s).append("</li>");
        sb.append("</ol></div>");
        return sb.toString();
    }

    static String btn(String href, String label, String cls) {
        return "<a href='" + href + "' class='btn " + cls + "'>" + label + "</a>";
    }

    static String sharedCSS() {
        return "<style>" +
            "*, *::before, *::after{box-sizing:border-box;margin:0;padding:0}" +
            ":root{--bg:#0f1117;--surface:#1a1d27;--border:#2a2d3e;--text:#e2e8f0;--muted:#94a3b8;--radius:14px}" +
            "body{font-family:'Inter',sans-serif;background:var(--bg);color:var(--text);min-height:100vh;padding-bottom:3rem}" +
            ".topbar{background:linear-gradient(135deg,var(--accent,#6c63ff) 0%,rgba(108,99,255,.4) 100%);" +
                     "padding:2rem;text-align:center;margin-bottom:2rem}" +
            ".topbar h1{font-size:1.8rem;font-weight:700;color:#fff}" +
            ".container{max-width:860px;margin:0 auto;padding:0 1rem}" +
            ".stats-row{display:grid;grid-template-columns:repeat(auto-fit,minmax(200px,1fr));gap:1rem;margin-bottom:1.6rem}" +
            ".stat-card{background:var(--surface);border:1px solid var(--border);border-radius:var(--radius);" +
                        "padding:1.1rem 1.4rem;display:flex;align-items:center;gap:1rem}" +
            ".stat-icon{font-size:1.8rem}" +
            ".stat-label{color:var(--muted);font-size:.78rem;font-weight:500;margin-bottom:.15rem}" +
            ".stat-value{font-size:1.1rem;font-weight:700}" +
            ".card{background:var(--surface);border:1px solid var(--border);border-radius:var(--radius);" +
                   "padding:1.6rem;margin-bottom:1.4rem}" +
            ".card h2{font-size:1.1rem;font-weight:600;margin-bottom:1rem}" +
            "table{width:100%;border-collapse:collapse;font-size:.88rem}" +
            "th{text-align:left;padding:.55rem .8rem;background:rgba(255,255,255,.04);color:var(--muted);font-weight:500}" +
            "td{padding:.55rem .8rem;border-top:1px solid var(--border)}" +
            "tr:hover td{background:rgba(255,255,255,.03)}" +
            ".empty{color:var(--muted);font-size:.9rem;padding:.5rem 0}" +
            ".alert{padding:.85rem 1.1rem;border-radius:10px;margin-bottom:1.2rem;font-size:.9rem}" +
            ".alert.success{background:rgba(16,185,129,.12);border:1px solid rgba(16,185,129,.35);color:#34d399}" +
            ".how-it-works{background:rgba(255,255,255,.03);border:1px solid var(--border);border-radius:var(--radius);" +
                            "padding:1.3rem 1.6rem;margin-bottom:1.4rem}" +
            ".how-it-works h3{font-size:.95rem;font-weight:600;margin-bottom:.8rem;color:#22d3ee}" +
            ".how-it-works ol{margin-left:1.2rem}" +
            ".how-it-works li{font-size:.84rem;color:var(--muted);margin-bottom:.4rem;line-height:1.6}" +
            ".how-it-works code{background:rgba(255,255,255,.08);padding:1px 5px;border-radius:4px;font-size:.8rem;color:#e2e8f0}" +
            ".actions{display:flex;flex-wrap:wrap;gap:.7rem;margin-top:1.2rem}" +
            ".btn{display:inline-flex;align-items:center;gap:.4rem;padding:.55rem 1.1rem;border-radius:8px;" +
                   "font-size:.85rem;font-weight:500;text-decoration:none;border:1px solid transparent;transition:all .2s}" +
            ".btn-primary{background:#6c63ff;color:#fff}" +
            ".btn-primary:hover{background:#574fd6;transform:translateY(-1px)}" +
            ".btn-outline{background:transparent;border-color:var(--border);color:var(--muted)}" +
            ".btn-outline:hover{border-color:#6c63ff;color:var(--text)}" +
            ".btn-danger{background:rgba(239,68,68,.15);border-color:rgba(239,68,68,.4);color:#f87171}" +
            ".btn-danger:hover{background:rgba(239,68,68,.3)}" +
            ".btn-home{background:rgba(255,255,255,.06);border-color:var(--border);color:var(--muted)}" +
            ".btn-home:hover{color:var(--text)}" +
            "</style>";
    }
}