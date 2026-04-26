import java.io.*;
import java.net.URLEncoder;
import java.net.URLDecoder;
import java.text.SimpleDateFormat;
import java.util.Date;
import javax.servlet.*;
import javax.servlet.http.*;

/**
 * URLRewriteServlet — Session Tracking via URL Rewriting
 *
 * Demonstrates how to maintain transactional history by embedding session
 * state directly into the URL as query parameters. Works even when cookies
 * are disabled by the browser.
 *
 * State carried in the URL:
 *   history = URL-encoded, pipe-separated list of "item@HH:mm:ss" entries
 *   visits  = incremented counter embedded in every link
 *
 * URL patterns:
 *   GET /urlrewrite?item=<name>&history=<encoded>&visits=<n>
 *
 * Each response renders hyperlinks that already contain the updated history,
 * so clicking any link propagates the full session state to the next request.
 */
public class URLRewriteServlet extends HttpServlet {

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        response.setContentType("text/html;charset=UTF-8");
        PrintWriter out = response.getWriter();

        String item    = request.getParameter("item");
        String rawHist = request.getParameter("history");
        String rawVis  = request.getParameter("visits");

        // ── Decode existing history ────────────────────────────────────────
        String history = (rawHist != null && !rawHist.isEmpty())
                ? URLDecoder.decode(rawHist, "UTF-8") : "";
        int visits = safeInt(rawVis);

        // ── Append new item ────────────────────────────────────────────────
        if (item != null && !item.trim().isEmpty()) {
            String ts    = new SimpleDateFormat("HH:mm:ss").format(new Date());
            String entry = item.trim() + "@" + ts;
            history = history.isEmpty() ? entry : history + "|" + entry;
            visits++;
        }

        // ── Build encoded state for next links ────────────────────────────
        String encHistory = URLEncoder.encode(history, "UTF-8");
        String nextVisits = String.valueOf(visits);

        // ── Parse history entries ─────────────────────────────────────────
        String[] entries = history.isEmpty() ? new String[0] : history.split("\\|");

        // ── Render ────────────────────────────────────────────────────────
        out.println(CookieServlet.htmlHead("URL Rewriting Session History"));
        out.println("<body>");
        out.println(CookieServlet.topBar("🔗 URL Rewriting Session Tracking", "#22d3ee"));

        out.println("<div class='container'>");

        // Stats
        out.println("<div class='stats-row'>");
        out.println(CookieServlet.statCard("🛒", "Items in Cart", String.valueOf(entries.length)));
        out.println(CookieServlet.statCard("🔢", "Page Visits",   nextVisits));
        out.println(CookieServlet.statCard("🌐", "Mechanism",     "URL Rewriting"));
        out.println("</div>");

        // Alert
        if (item != null && !item.trim().isEmpty()) {
            out.println("<div class='alert success'>✅ <strong>" + esc(item) + "</strong> appended to URL history!</div>");
        }

        // History table
        out.println("<div class='card'>");
        out.println("<h2>🛍 Transaction History (URL Rewriting)</h2>");
        if (entries.length == 0) {
            out.println("<p class='empty'>No items yet — click a button below to start tracking.</p>");
        } else {
            out.println("<table><thead><tr><th>#</th><th>Item</th><th>Added At</th></tr></thead><tbody>");
            for (int i = 0; i < entries.length; i++) {
                String[] parts = entries[i].split("@");
                String   name  = parts[0];
                String   time  = parts.length > 1 ? parts[1] : "-";
                out.println("<tr><td>" + (i + 1) + "</td><td>" + esc(name) + "</td><td>" + esc(time) + "</td></tr>");
            }
            out.println("</tbody></table>");
        }
        out.println("</div>");

        // URL Inspector (shows current embedded state)
        out.println("<div class='url-inspector'>");
        out.println("<h3>🔍 Current Embedded State in URL</h3>");
        out.println("<code class='url-display'>?history=" + esc(encHistory) + "&amp;visits=" + nextVisits + "</code>");
        out.println("<p class='url-note'>This entire state is carried in the browser's address bar — no cookies, no server storage.</p>");
        out.println("</div>");

        // How it works
        out.println(CookieServlet.howItWorks(
            "URL Rewriting",
            new String[]{
                "User clicks a link containing <code>?item=Book&history=...&visits=N</code>",
                "Servlet reads <code>item</code> + <code>history</code> parameters from the URL",
                "Appends the new item with a timestamp: <code>history = old + \"|\"+item+\"@\"+time</code>",
                "URL-encodes the updated history string",
                "Renders new links that embed the <em>updated</em> history in their <code>href</code>",
                "No cookie or session object is ever created — the URL <strong>is</strong> the session"
            }
        ));

        // Action links — each link carries the full updated state
        String base = "urlrewrite?history=" + encHistory + "&visits=" + nextVisits + "&item=";
        out.println("<div class='actions'>");
        out.println(CookieServlet.btn(base + "Book",   "➕ Add Book",   "btn-cyan"));
        out.println(CookieServlet.btn(base + "Pen",    "➕ Add Pen",    "btn-cyan"));
        out.println(CookieServlet.btn(base + "Laptop", "➕ Add Laptop", "btn-cyan"));
        out.println(CookieServlet.btn(base + "Mouse",  "➕ Add Mouse",  "btn-cyan"));
        out.println(CookieServlet.btn("urlrewrite",    "🔄 Reset",      "btn-danger"));
        out.println(CookieServlet.btn("index.html",    "🏠 Home",       "btn-home"));
        out.println("</div>");

        out.println("</div>"); // container
        // Extra CSS for URL inspector
        out.println("<style>");
        out.println(".url-inspector{background:rgba(34,211,238,.06);border:1px solid rgba(34,211,238,.25);" +
                    "border-radius:14px;padding:1.2rem 1.6rem;margin-bottom:1.4rem}");
        out.println(".url-inspector h3{font-size:.9rem;font-weight:600;color:#22d3ee;margin-bottom:.6rem}");
        out.println(".url-display{display:block;background:rgba(0,0,0,.35);border-radius:8px;padding:.7rem 1rem;" +
                    "font-size:.78rem;color:#67e8f9;word-break:break-all;margin-bottom:.5rem}");
        out.println(".url-note{font-size:.8rem;color:var(--muted)}");
        out.println(".btn-cyan{background:#22d3ee;color:#0f1117}");
        out.println(".btn-cyan:hover{background:#06b6d4;transform:translateY(-1px)}");
        out.println("</style>");
        out.println(CookieServlet.htmlFoot());
    }

    private int safeInt(String s) { try { return Integer.parseInt(s); } catch (Exception e) { return 0; } }
    private String esc(String s)  { return s == null ? "" : s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;"); }
}