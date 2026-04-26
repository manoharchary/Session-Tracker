import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import javax.servlet.*;
import javax.servlet.http.*;

/**
 * SessionServlet — Session Tracking via HttpSession
 *
 * Demonstrates server-side session management using the Servlet API's
 * HttpSession interface. The session is identified by a JSESSIONID cookie
 * (managed automatically by the container). All state lives on the server.
 *
 * Attributes stored in the session:
 *   "history"     → List<String[]> — each element is {item, timestamp}
 *   "visitCount"  → Integer        — page view counter for this session
 *   "createdAt"   → String         — human-readable session creation time
 *   "username"    → String         — demo username stored in session
 *
 * URL patterns:
 *   GET /session?item=<name>&action=add   → add item to session cart
 *   GET /session?action=view              → display session history
 *   GET /session?action=invalidate        → destroy the session
 */
public class SessionServlet extends HttpServlet {

    private static final String HISTORY_ATTR    = "history";
    private static final String VISITS_ATTR     = "visitCount";
    private static final String CREATED_ATTR    = "createdAt";
    private static final String USERNAME_ATTR   = "username";
    private static final String DEFAULT_USER    = "Guest";
    private static final int    SESSION_TIMEOUT = 1800; // 30 minutes

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        response.setContentType("text/html;charset=UTF-8");
        PrintWriter out = response.getWriter();

        String action = request.getParameter("action");
        String item   = request.getParameter("item");
        String user   = request.getParameter("user");

        // ── Invalidate session ────────────────────────────────────────────
        if ("invalidate".equals(action)) {
            HttpSession existing = request.getSession(false);
            if (existing != null) existing.invalidate();
            response.sendRedirect("session?action=view");
            return;
        }

        // ── Get or create session ─────────────────────────────────────────
        HttpSession session = request.getSession(true);
        session.setMaxInactiveInterval(SESSION_TIMEOUT);

        // ── Initialize session attributes if new ──────────────────────────
        if (session.isNew()) {
            session.setAttribute(HISTORY_ATTR,  new ArrayList<String[]>());
            session.setAttribute(VISITS_ATTR,   0);
            session.setAttribute(CREATED_ATTR,
                new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(
                    new Date(session.getCreationTime())));
            session.setAttribute(USERNAME_ATTR, user != null ? user : DEFAULT_USER);
        } else if (user != null) {
            session.setAttribute(USERNAME_ATTR, user);
        }

        // ── Increment visit count ─────────────────────────────────────────
        int visits = (Integer) session.getAttribute(VISITS_ATTR);
        session.setAttribute(VISITS_ATTR, ++visits);

        // ── Add item ──────────────────────────────────────────────────────
        @SuppressWarnings("unchecked")
        List<String[]> history = (List<String[]>) session.getAttribute(HISTORY_ATTR);

        if ("add".equals(action) && item != null && !item.trim().isEmpty()) {
            String ts = new SimpleDateFormat("HH:mm:ss").format(new Date());
            history.add(new String[]{ item.trim(), ts });
            session.setAttribute(HISTORY_ATTR, history);
        }

        // ── Gather session metadata ───────────────────────────────────────
        String sessionId    = session.getId();
        String createdAt    = (String)  session.getAttribute(CREATED_ATTR);
        String username     = (String)  session.getAttribute(USERNAME_ATTR);
        long   lastAccessed = session.getLastAccessedTime();
        String lastAccStr   = new SimpleDateFormat("HH:mm:ss").format(new Date(lastAccessed));
        long   timeoutSecs  = session.getMaxInactiveInterval();
        long   aliveMs      = System.currentTimeMillis() - session.getCreationTime();
        String aliveDuration = formatDuration(aliveMs);

        // ── Render ────────────────────────────────────────────────────────
        out.println(CookieServlet.htmlHead("HttpSession Tracking History"));
        out.println("<body>");
        out.println(CookieServlet.topBar("🔐 HttpSession-Based Session Tracking", "#f59e0b"));

        out.println("<div class='container'>");

        // Stats
        out.println("<div class='stats-row'>");
        out.println(CookieServlet.statCard("🛒", "Items in Cart",  String.valueOf(history.size())));
        out.println(CookieServlet.statCard("🔢", "Page Visits",    String.valueOf(visits)));
        out.println(CookieServlet.statCard("👤", "User",           username));
        out.println(CookieServlet.statCard("⏱", "Session Age",    aliveDuration));
        out.println("</div>");

        // Alert
        if ("add".equals(action) && item != null && !item.trim().isEmpty()) {
            out.println("<div class='alert success'>✅ <strong>" + esc(item) +
                        "</strong> stored in server-side HttpSession!</div>");
        }

        // Session Info panel
        out.println("<div class='session-meta'>");
        out.println("<h3>🆔 Session Metadata</h3>");
        out.println("<div class='meta-grid'>");
        out.println(metaItem("Session ID",    "<code>" + esc(sessionId) + "</code>"));
        out.println(metaItem("Created At",    createdAt));
        out.println(metaItem("Last Accessed", lastAccStr));
        out.println(metaItem("Timeout",       (timeoutSecs / 60) + " minutes"));
        out.println(metaItem("Is New?",       session.isNew() ? "Yes" : "No"));
        out.println(metaItem("User",          username));
        out.println("</div>");
        out.println("</div>");

        // History table
        out.println("<div class='card'>");
        out.println("<h2>🛍 Transaction History (HttpSession)</h2>");
        if (history.isEmpty()) {
            out.println("<p class='empty'>No items yet — click a button below to add items to the session.</p>");
        } else {
            out.println("<table><thead><tr><th>#</th><th>Item</th><th>Added At</th></tr></thead><tbody>");
            for (int i = 0; i < history.size(); i++) {
                String[] entry = history.get(i);
                out.println("<tr><td>" + (i + 1) + "</td><td>" + esc(entry[0]) + "</td><td>" + esc(entry[1]) + "</td></tr>");
            }
            out.println("</tbody></table>");
        }
        out.println("</div>");

        // How it works
        out.println(CookieServlet.howItWorks(
            "HttpSession",
            new String[]{
                "Container generates a unique <code>JSESSIONID</code> and stores it in a cookie",
                "Servlet calls <code>request.getSession(true)</code> to get/create the server-side session object",
                "Data is stored as attributes: <code>session.setAttribute(\"history\", list)</code>",
                "On the next request, the browser sends <code>JSESSIONID</code> → container locates the session object",
                "Servlet reads attributes back: <code>session.getAttribute(\"history\")</code>",
                "Session expires after " + (timeoutSecs / 60) + " min of inactivity or on explicit <code>invalidate()</code>"
            }
        ));

        // Buttons
        out.println("<div class='actions'>");
        out.println(CookieServlet.btn("session?item=Book&action=add",    "➕ Add Book",     "btn-amber"));
        out.println(CookieServlet.btn("session?item=Pen&action=add",     "➕ Add Pen",      "btn-amber"));
        out.println(CookieServlet.btn("session?item=Laptop&action=add",  "➕ Add Laptop",   "btn-amber"));
        out.println(CookieServlet.btn("session?item=Mouse&action=add",   "➕ Add Mouse",    "btn-amber"));
        out.println(CookieServlet.btn("session?action=view",             "🔄 Refresh",      "btn-outline"));
        out.println(CookieServlet.btn("session?action=invalidate",       "🗑 Invalidate",   "btn-danger"));
        out.println(CookieServlet.btn("index.html",                      "🏠 Home",         "btn-home"));
        out.println("</div>");

        out.println("</div>"); // container

        // Extra CSS
        out.println("<style>");
        out.println(".session-meta{background:rgba(245,158,11,.06);border:1px solid rgba(245,158,11,.3);" +
                    "border-radius:14px;padding:1.2rem 1.6rem;margin-bottom:1.4rem}");
        out.println(".session-meta h3{font-size:.9rem;font-weight:600;color:#f59e0b;margin-bottom:.8rem}");
        out.println(".meta-grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(220px,1fr));gap:.6rem}");
        out.println(".meta-item{background:rgba(0,0,0,.25);border-radius:8px;padding:.6rem .9rem}");
        out.println(".meta-label{font-size:.72rem;color:var(--muted);font-weight:500;margin-bottom:.2rem}");
        out.println(".meta-value{font-size:.86rem;color:var(--text);word-break:break-all}");
        out.println(".meta-value code{background:rgba(255,255,255,.08);padding:1px 5px;border-radius:4px;font-size:.75rem}");
        out.println(".btn-amber{background:#f59e0b;color:#0f1117}");
        out.println(".btn-amber:hover{background:#d97706;transform:translateY(-1px)}");
        out.println("</style>");

        out.println(CookieServlet.htmlFoot());
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private String metaItem(String label, String value) {
        return "<div class='meta-item'><p class='meta-label'>" + label + "</p>" +
               "<p class='meta-value'>" + value + "</p></div>";
    }

    private String formatDuration(long ms) {
        long secs = ms / 1000;
        if (secs < 60) return secs + "s";
        if (secs < 3600) return (secs / 60) + "m " + (secs % 60) + "s";
        return (secs / 3600) + "h " + ((secs % 3600) / 60) + "m";
    }

    private String esc(String s) {
        return s == null ? "" : s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");
    }
}
