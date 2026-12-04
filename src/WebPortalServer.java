import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

public class WebPortalServer {
    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "10000"));
        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);

        server.createContext("/", WebPortalServer::handleLogin);
        server.createContext("/dashboard", WebPortalServer::handleDashboard);
        server.createContext("/add", WebPortalServer::handleAddNotice);
        server.createContext("/delete", WebPortalServer::handleDeleteNotice);
        server.setExecutor(null);
        server.start();
        System.out.println("GNIMS Web Portal running on port " + port);
    }

    private static Connection getConn() throws SQLException {
        String host = requiredEnvironment("DB_HOST");
        String port = requiredEnvironment("DB_PORT");
        String db   = requiredEnvironment("DB_NAME");
        String user = requiredEnvironment("DB_USER");
        String pass = requiredEnvironment("DB_PASS");
        String url  = "jdbc:mysql://" + host + ":" + port + "/" + db
                    + "?useSSL=true&requireSSL=true&verifyServerCertificate=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";
        return DriverManager.getConnection(url, user, pass);
    }

    private static String requiredEnvironment(String name) throws SQLException {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new SQLException("Required environment variable " + name + " is not set.");
        }
        return value.trim();
    }

    private static void handleLogin(HttpExchange ex) throws IOException {
        if (!"/".equals(ex.getRequestURI().getPath())) {
            redirect(ex, "/");
            return;
        }
        String error = "";
        if ("POST".equalsIgnoreCase(ex.getRequestMethod())) {
            Map<String, String> form = parseForm(ex);
            String email = form.getOrDefault("email", "").trim();
            String password = form.getOrDefault("password", "").trim();
            String selectedRole = form.getOrDefault("role", "STUDENT").trim().toUpperCase();

            try (Connection conn = getConn();
                 PreparedStatement ps = conn.prepareStatement(
                     "SELECT full_name, role FROM users WHERE LOWER(username)=LOWER(?) AND password=? AND UPPER(role)=?")) {
                ps.setString(1, email);
                ps.setString(2, password);
                ps.setString(3, selectedRole);
                ResultSet rs = ps.executeQuery();
                if (rs.next()) {
                    String dbRole = rs.getString("role");
                    String fullName = rs.getString("full_name");
                    redirect(ex, "/dashboard?role=" + enc(dbRole) + "&name=" + enc(fullName));
                    return;
                }
                error = "<div class='err'>Invalid credentials or wrong role selected.</div>";
            } catch (Exception e) {
                error = "<div class='err'>Database error: " + esc(e.getMessage()) + "</div>";
            }
        }

        String html = """
            <!DOCTYPE html><html><head><meta charset='UTF-8'><meta name='viewport' content='width=device-width,initial-scale=1'>
            <title>GNIMS - Digital Notice Board</title>
            <style>
              *{box-sizing:border-box;font-family:'Segoe UI',system-ui,sans-serif;margin:0;padding:0}
              body{display:flex;min-height:100vh;background:#f1f5f9}
              .left{flex:1;background:linear-gradient(135deg,#0f172a,#1d4ed8);color:#fff;padding:60px;display:flex;flex-direction:column;justify-content:center}
              .badge{background:#2563eb;padding:8px 14px;border-radius:6px;font-size:12px;font-weight:700;letter-spacing:1px;width:fit-content;margin-bottom:24px}
              .left h1{font-size:42px;line-height:1.15;margin-bottom:18px}
              .left p{color:#cbd5e1;font-size:16px;max-width:440px;line-height:1.6}
              .right{flex:1;display:flex;align-items:center;justify-content:center;padding:32px;background:#fff}
              .card{width:100%;max-width:410px;border:1px solid #e2e8f0;border-radius:14px;padding:36px;box-shadow:0 10px 25px rgba(0,0,0,.04)}
              h2{font-size:26px;color:#0f172a;margin-bottom:6px}
              .sub{color:#64748b;font-size:14px;margin-bottom:22px}
              .roles{display:flex;gap:10px;margin-bottom:18px}
              .roles label{flex:1;text-align:center;padding:10px;border:1px solid #cbd5e1;border-radius:8px;cursor:pointer;font-weight:600;font-size:14px}
              .roles input{margin-right:6px}
              label.lbl{display:block;font-size:13px;font-weight:600;color:#334155;margin:14px 0 6px}
              input[type=text],input[type=password]{width:100%;padding:11px 12px;border:1px solid #cbd5e1;border-radius:8px;font-size:14px}
              button{width:100%;margin-top:22px;padding:12px;background:#2563eb;color:#fff;border:none;border-radius:8px;font-size:15px;font-weight:600;cursor:pointer}
              button:hover{background:#1d4ed8}
              .err{background:#fee2e2;color:#b91c1c;padding:10px;border-radius:8px;font-size:13px;margin-bottom:14px}
              .hint{margin-top:16px;padding-top:14px;border-top:1px solid #f1f5f9;font-size:12px;color:#64748b;line-height:1.6}
              @media(max-width:800px){body{flex-direction:column}.left{padding:36px 24px}}
            </style></head><body>
            <div class='left'>
              <div class='badge'>GURU NANAK INSTITUTE OF MANAGEMENT STUDIES</div>
              <h1>Digital Notice Board System</h1>
              <p>Centralized campus announcements, real-time urgent alerts, and automated notice lifecycle management for students &amp; faculty.</p>
            </div>
            <div class='right'><form class='card' method='POST' action='/'>
              <h2>Welcome Back</h2><p class='sub'>Sign in using your college-issued credentials</p>
              """ + error + """
              <div class='roles'>
                <label><input type='radio' name='role' value='STUDENT' checked>Student</label>
                <label><input type='radio' name='role' value='PROFESSOR'>Professor</label>
              </div>
              <label class='lbl'>College Email / Username</label>
              <input type='text' name='email' placeholder='name@gnims.edu.in' required>
              <label class='lbl'>Password</label>
              <input type='password' name='password' placeholder='••••••••' required>
              <button type='submit'>Sign In to Portal</button>
            </form></div></body></html>
            """;
        sendHtml(ex, html);
    }

    private static void handleDashboard(HttpExchange ex) throws IOException {
        Map<String, String> q = parseQuery(ex.getRequestURI().getRawQuery());
        String role = q.getOrDefault("role", "STUDENT");
        String fullName = q.getOrDefault("name", "Guest");
        boolean isProf = "PROFESSOR".equalsIgnoreCase(role);

        StringBuilder rows = new StringBuilder();
        try (Connection conn = getConn();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(
                 "SELECT * FROM notices WHERE expiry_date >= CURDATE() ORDER BY CASE WHEN priority='Urgent' THEN 1 ELSE 2 END, id DESC")) {
            while (rs.next()) {
                int id = rs.getInt("id");
                String title = rs.getString("title");
                String cat = rs.getString("category");
                String priority = rs.getString("priority");
                String desc = rs.getString("description");
                String postedBy = rs.getString("posted_by");
                String expiry = rs.getString("expiry_date");

                String priBadge = "Urgent".equalsIgnoreCase(priority)
                    ? "<span class='urg'>URGENT</span>"
                    : "<span class='norm'>" + esc(priority) + "</span>";

                String delBtn = isProf
                    ? "<form method='POST' action='/delete' style='display:inline'>"
                      + "<input type='hidden' name='id' value='" + id + "'>"
                      + "<input type='hidden' name='role' value='" + esc(role) + "'>"
                      + "<input type='hidden' name='name' value='" + esc(fullName) + "'>"
                      + "<button class='del'>Delete</button></form>"
                    : "";

                rows.append("<div class='notice'>")
                    .append("<div class='ntop'><span class='tag'>").append(esc(cat)).append("</span>")
                    .append(priBadge)
                    .append("<span class='dt'>Valid till: ").append(esc(expiry)).append("</span>")
                    .append(delBtn).append("</div>")
                    .append("<h3>").append(esc(title)).append("</h3>")
                    .append("<p>").append(esc(desc)).append("</p>")
                    .append("<div class='by'>Posted by: ").append(esc(postedBy)).append("</div>")
                    .append("</div>");
            }
        } catch (Exception e) {
            rows.append("<div class='err'>Could not load notices: ").append(esc(e.getMessage())).append("</div>");
        }

        String defaultExpiry = LocalDate.now().plusDays(15).toString();
        String adminForm = isProf ? """
            <form class='postbox' method='POST' action='/add'>
              <h3>Publish New Notice</h3>
              <input type='hidden' name='role' value='""" + esc(role) + "'>" +
              "<input type='hidden' name='name' value='" + esc(fullName) + "'>" + """
              <div class='row'>
                <input type='text' name='title' placeholder='Notice Title' required>
                <select name='category'><option>Exams</option><option>Academic</option><option>Events</option><option>Placement</option></select>
                <select name='priority'><option>Urgent</option><option>Normal</option></select>
                <input type='date' name='expiry_date' value='""" + defaultExpiry + "' required>" + """
              </div>
              <textarea name='description' rows='3' placeholder='Write notice details...' required></textarea>
              <button type='submit'>Post Notice to Board</button>
            </form>
            """ : "";

        String html = """
            <!DOCTYPE html><html><head><meta charset='UTF-8'><meta name='viewport' content='width=device-width,initial-scale=1'>
            <title>GNIMS Notice Board</title>
            <style>
              *{box-sizing:border-box;font-family:'Segoe UI',system-ui,sans-serif;margin:0;padding:0}
              body{background:#f1f5f9;color:#0f172a}
              header{background:#0f172a;color:#fff;padding:16px 32px;display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:10px}
              header a{color:#93c5fd;text-decoration:none;font-size:14px;font-weight:600}
              .wrap{max-width:920px;margin:28px auto;padding:0 16px}
              .postbox,.notice{background:#fff;border:1px solid #e2e8f0;border-radius:12px;padding:22px;margin-bottom:16px;box-shadow:0 2px 8px rgba(0,0,0,.03)}
              .row{display:flex;gap:10px;margin:12px 0;flex-wrap:wrap}
              input,select,textarea{padding:10px;border:1px solid #cbd5e1;border-radius:8px;font-size:14px}
              input[type=text]{flex:2;min-width:200px}
              select,input[type=date]{flex:1;min-width:130px}
              textarea{width:100%}
              button{margin-top:10px;padding:10px 18px;background:#2563eb;color:#fff;border:none;border-radius:8px;font-weight:600;cursor:pointer}
              button:hover{background:#1d4ed8}
              .del{background:#ef4444;padding:5px 10px;font-size:12px;margin:0 0 0 10px}
              .ntop{display:flex;align-items:center;gap:8px;margin-bottom:10px;flex-wrap:wrap}
              .tag{background:#dbeafe;color:#1d4ed8;padding:3px 10px;border-radius:999px;font-size:12px;font-weight:700}
              .urg{background:#fee2e2;color:#b91c1c;padding:3px 10px;border-radius:999px;font-size:12px;font-weight:700}
              .norm{background:#f1f5f9;color:#475569;padding:3px 10px;border-radius:999px;font-size:12px;font-weight:600}
              .dt{color:#64748b;font-size:12px;margin-left:auto}
              h3{font-size:19px;margin-bottom:6px}
              p{color:#334155;line-height:1.55;font-size:14px;white-space:pre-wrap}
              .by{margin-top:12px;font-size:12px;color:#64748b;font-weight:600}
              .err{background:#fee2e2;color:#b91c1c;padding:12px;border-radius:8px}
            </style></head><body>
            <header><div><strong>GNIMS Digital Notice Board</strong> &nbsp;|&nbsp; """ + esc(fullName) + " (" + esc(role) + ")</div><a href='/'>Logout</a></header>" +
            "<div class='wrap'>" + adminForm + (rows.length() == 0 ? "<div class='notice'>No active notices posted yet.</div>" : rows) + "</div></body></html>";
        sendHtml(ex, html);
    }

    private static void handleAddNotice(HttpExchange ex) throws IOException {
        Map<String, String> f = parseForm(ex);
        String role = f.getOrDefault("role", "PROFESSOR");
        String fullName = f.getOrDefault("name", "Prof. Ifrah Kampoo (Advanced Java)");
        try (Connection conn = getConn();
             PreparedStatement ps = conn.prepareStatement(
                 "INSERT INTO notices (title, description, category, priority, posted_by, expiry_date) VALUES (?, ?, ?, ?, ?, ?)")) {
            ps.setString(1, f.getOrDefault("title", ""));
            ps.setString(2, f.getOrDefault("description", ""));
            ps.setString(3, f.getOrDefault("category", "Academic"));
            ps.setString(4, f.getOrDefault("priority", "Normal"));
            ps.setString(5, fullName);
            ps.setString(6, f.getOrDefault("expiry_date", LocalDate.now().plusDays(15).toString()));
            ps.executeUpdate();
        } catch (Exception e) {
            e.printStackTrace();
        }
        redirect(ex, "/dashboard?role=" + enc(role) + "&name=" + enc(fullName));
    }

    private static void handleDeleteNotice(HttpExchange ex) throws IOException {
        Map<String, String> f = parseForm(ex);
        String role = f.getOrDefault("role", "PROFESSOR");
        String fullName = f.getOrDefault("name", "");
        try (Connection conn = getConn();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM notices WHERE id=?")) {
            ps.setInt(1, Integer.parseInt(f.getOrDefault("id", "0")));
            ps.executeUpdate();
        } catch (Exception e) {
            e.printStackTrace();
        }
        redirect(ex, "/dashboard?role=" + enc(role) + "&name=" + enc(fullName));
    }

    private static Map<String, String> parseForm(HttpExchange ex) throws IOException {
        return parseQuery(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
    }

    private static Map<String, String> parseQuery(String q) {
        Map<String, String> map = new HashMap<>();
        if (q == null || q.isEmpty()) return map;
        for (String pair : q.split("&")) {
            String[] kv = pair.split("=", 2);
            String k = URLDecoder.decode(kv[0], StandardCharsets.UTF_8);
            String v = kv.length > 1 ? URLDecoder.decode(kv[1], StandardCharsets.UTF_8) : "";
            map.put(k, v);
        }
        return map;
    }

    private static void sendHtml(HttpExchange ex, String html) throws IOException {
        byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
        ex.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }

    private static void redirect(HttpExchange ex, String loc) throws IOException {
        ex.getResponseHeaders().set("Location", loc);
        ex.sendResponseHeaders(302, -1);
        ex.close();
    }

    private static String enc(String s) {
        return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8);
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}