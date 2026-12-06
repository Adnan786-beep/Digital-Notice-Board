import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.sql.*;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class WebPortalServer {
    private static final int MAX_ATTACHMENT_BYTES = 4 * 1024 * 1024;
    private static final int MAX_REQUEST_BYTES = MAX_ATTACHMENT_BYTES + 64 * 1024;
    private static final String SESSION_COOKIE = "GNIMS_SESSION";
    private static final long SESSION_TTL_MILLIS = 8 * 60 * 60 * 1000L;
    private static final String EMPTY_LOGIN_ERROR =
        "Please enter both your GNIMS email address and password to continue.";
    private static final String INVALID_EMAIL_ERROR =
        "Please sign in using your official @gnims.com email address.";
    private static final String INVALID_CREDENTIALS_ERROR =
        "Authentication failed. The email address or password you entered is incorrect. Please verify your credentials and try again.";
    private static final String ROLE_MISMATCH_ERROR =
        "Access denied for the selected portal role. Please select your assigned role from the dropdown and sign in again.";
    private static final String AUTH_SERVICE_ERROR =
        "Unable to connect to the authentication service right now. Please try again in a moment.";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final Map<String, UserSession> SESSIONS = new ConcurrentHashMap<>();

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "10000"));
        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);

        server.createContext("/", WebPortalServer::handleLogin);
        server.createContext("/dashboard", WebPortalServer::handleDashboard);
        server.createContext("/add", WebPortalServer::handleAddNotice);
        server.createContext("/delete", WebPortalServer::handleDeleteNotice);
        server.createContext("/comment", WebPortalServer::handleComment);
        server.createContext("/change-password", WebPortalServer::handleChangePassword);
        server.createContext("/logout", WebPortalServer::handleLogout);
        server.setExecutor(null);
        server.start();
        System.out.println("GNIMS Web Portal running on port " + port);
    }

    private static Connection getConn() throws SQLException {
        return DBConnection.getConnection();
    }

    private static void handleLogin(HttpExchange ex) throws IOException {
        if (!"/".equals(ex.getRequestURI().getPath())) {
            redirect(ex, "/");
            return;
        }
        if (getSession(ex) != null && !"POST".equalsIgnoreCase(ex.getRequestMethod())) {
            redirect(ex, "/dashboard");
            return;
        }
        String errorMessage = "";
        String selectedRole = "STUDENT";
        if ("POST".equalsIgnoreCase(ex.getRequestMethod())) {
            Map<String, String> form = parseForm(ex);
            String email = form.getOrDefault("email", "").trim().toLowerCase(Locale.ROOT);
            String password = form.getOrDefault("password", "");
            selectedRole = form.getOrDefault("role", "STUDENT").trim().toUpperCase(Locale.ROOT);

            if (email.isEmpty() || password.isEmpty()) {
                errorMessage = EMPTY_LOGIN_ERROR;
            } else if (!isGnimsEmail(email)) {
                errorMessage = INVALID_EMAIL_ERROR;
            } else {
                try (Connection conn = getConn();
                     PreparedStatement ps = conn.prepareStatement(
                             "SELECT username, password, full_name, role, roll_no, subject "
                             + "FROM users WHERE LOWER(username)=? LIMIT 1")) {
                    ps.setString(1, email);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next() || !password.equals(rs.getString("password"))) {
                            errorMessage = INVALID_CREDENTIALS_ERROR;
                        } else if (!selectedRole.equalsIgnoreCase(rs.getString("role"))) {
                            errorMessage = ROLE_MISMATCH_ERROR;
                        } else {
                            UserSession session = new UserSession(rs.getString("username"), rs.getString("full_name"),
                                rs.getString("role"), rs.getString("roll_no"), rs.getString("subject"));
                            setSessionCookie(ex, createSession(session));
                            redirect(ex, "/dashboard");
                            return;
                        }
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                    errorMessage = AUTH_SERVICE_ERROR;
                }
            }
        }
        String error = errorMessage.isEmpty() ? "" :
            "<div class='err' role='alert'><span aria-hidden='true'>⚠</span> " + esc(errorMessage) + "</div>";
        String roleOptions = "<option value='STUDENT'" + ("STUDENT".equals(selectedRole) ? " selected" : "")
            + ">Student (MCA)</option><option value='PROFESSOR'" + ("PROFESSOR".equals(selectedRole) ? " selected" : "")
            + ">Teacher / Professor</option><option value='COORDINATOR'" + ("COORDINATOR".equals(selectedRole) ? " selected" : "")
            + ">MCA Coordinator</option>";

        String html = """
            <!DOCTYPE html><html><head><meta charset='UTF-8'><meta name='viewport' content='width=device-width,initial-scale=1'>
            <link rel='preconnect' href='https://fonts.googleapis.com'>
            <link rel='preconnect' href='https://fonts.gstatic.com' crossorigin>
            <link href='https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600&family=Plus+Jakarta+Sans:wght@600;700;800&display=swap' rel='stylesheet'>
            <title>GNIMS - Digital Notice Board</title>
            <style>
              *{box-sizing:border-box;font-family:'Inter','Segoe UI',system-ui,sans-serif;margin:0;padding:0}
              body,input,select,textarea,p{font-family:'Inter','Segoe UI',system-ui,sans-serif;-webkit-font-smoothing:antialiased}
              h1,h2,h3,.title,button{font-family:'Plus Jakarta Sans','Segoe UI',system-ui,sans-serif}
              h1,h2,h3,.title{letter-spacing:-.02em}
              body{display:flex;min-height:100vh;background:#f1f5f9}
              .left{flex:1;background:linear-gradient(135deg,#0f172a,#1d4ed8);color:#fff;padding:60px;display:flex;flex-direction:column;justify-content:center}
              .badge{background:#2563eb;padding:8px 14px;border-radius:12px;font-size:12px;font-weight:700;letter-spacing:1px;width:fit-content;margin-bottom:24px}
              .left h1{font-size:42px;font-weight:700;line-height:1.15;letter-spacing:-.02em;margin-bottom:18px}
              .left p{color:#cbd5e1;font-size:14px;font-weight:400;max-width:440px;line-height:1.6}
              .right{flex:1;display:flex;align-items:center;justify-content:center;padding:32px;background:#fff}
              .card{width:100%;max-width:450px;border:1px solid #e2e8f0;border-radius:16px;padding:36px;box-shadow:0 10px 25px rgba(0,0,0,.04)}
              h2{font-size:26px;font-weight:700;color:#0f172a;margin-bottom:6px}
              .sub{color:#64748b;font-size:14px;font-weight:400;margin-bottom:22px}
              .role-select{display:block;width:100%;margin-bottom:18px;padding:11px 40px 11px 42px;border:1px solid #cbd5e1;border-radius:12px;background-color:#fff;background-image:url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='16' height='16' viewBox='0 0 24 24' fill='none' stroke='%2364758b' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='m6 9 6 6 6-6'/%3E%3C/svg%3E");background-repeat:no-repeat;background-position:right 13px center;font-size:14px;font-weight:500;color:#0f172a;appearance:none}
              .role-select:focus{outline:none;border-color:#3b82f6;box-shadow:0 0 0 3px #3b82f633}
              .role-wrap{position:relative}
              .role-wrap svg{position:absolute;left:13px;top:11px;color:#64748b}
              label.lbl{display:block;font-size:13px;font-weight:600;color:#334155;margin:14px 0 6px}
              input[type=email],input[type=password]{width:100%;padding:11px 12px;border:1px solid #cbd5e1;border-radius:12px;font-size:14px;font-weight:500}
              button{width:100%;margin-top:22px;padding:12px;background:#2563eb;color:#fff;border:none;border-radius:12px;font-size:15px;font-weight:600;cursor:pointer;transition:background-color .18s,border-color .18s,color .18s,box-shadow .18s,transform .18s}
              button:hover{background:#1d4ed8}
              .err{display:flex;gap:9px;align-items:flex-start;background:#fff1f2;color:#9f1239;padding:12px;border:1px solid #fecdd3;border-left:4px solid #e11d48;border-radius:12px;font-size:13px;line-height:1.5;margin-bottom:14px}
              .hint{margin-top:16px;padding-top:14px;border-top:1px solid #f1f5f9;font-size:12px;color:#64748b;line-height:1.7}
              @media(max-width:800px){body{flex-direction:column}.left{padding:36px 24px}.card{padding:28px 22px}}
            </style></head><body>
            <div class='left'>
              <div class='badge'>GURU NANAK INSTITUTE OF MANAGEMENT STUDIES</div>
              <h1>Digital Notice Board System</h1>
              <p>Centralized campus announcements, real-time urgent alerts, and automated notice lifecycle management for students &amp; faculty.</p>
            </div>
            <div class='right'><form class='card' method='POST' action='/' novalidate>
              <h2>Welcome Back</h2><p class='sub'>Sign in using your college-issued credentials</p>
              """ + error + """
              <label class='lbl' for='role'>Select Portal Role</label>
              <div class='role-wrap'><svg width='18' height='18' viewBox='0 0 24 24' fill='none' stroke='currentColor' stroke-width='2' aria-hidden='true'><circle cx='12' cy='8' r='4'></circle><path d='M5 21v-2a7 7 0 0 1 14 0v2'></path></svg>
                <select class='role-select' id='role' name='role'>""" + roleOptions + """
                </select>
              </div>
              <label class='lbl'>College Email</label>
              <input type='email' name='email' placeholder='name@gnims.com'>
              <label class='lbl'>Password</label>
              <input type='password' name='password' placeholder='Enter your password'>
              <button type='submit'>Sign In to Portal</button>
              <div class='hint'><strong>Demo accounts</strong><br>
                Student: adnan.nagarwala@gnims.com / student123<br>
                Teachers: ifrah.teacher@gnims.com (Advanced Java), mansi@gnims.com (SPM), or lohita@gnims.com (Digital Marketing) / teacher123<br>
                Coordinator: ifrah.kampoo@gnims.com / admin123
              </div>
            </form></div><script>document.querySelectorAll('input,select').forEach(field=>{field.addEventListener('input',clearLoginError);field.addEventListener('change',clearLoginError);});function clearLoginError(){const error=document.querySelector('.err');if(error)error.remove();}</script></body></html>
            """;
        sendHtml(ex, html);
    }

    private static String createSession(UserSession session) {
        byte[] tokenBytes = new byte[32];
        SECURE_RANDOM.nextBytes(tokenBytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
        SESSIONS.put(token, session);
        return token;
    }

    private static void setSessionCookie(HttpExchange ex, String token) {
        String secure = "https".equalsIgnoreCase(ex.getRequestHeaders().getFirst("X-Forwarded-Proto")) ? "; Secure" : "";
        ex.getResponseHeaders().add("Set-Cookie", SESSION_COOKIE + "=" + token + "; Path=/; HttpOnly; SameSite=Lax" + secure);
    }

    private static UserSession getSession(HttpExchange ex) {
        String cookieHeader = ex.getRequestHeaders().getFirst("Cookie");
        if (cookieHeader == null) return null;
        for (String cookie : cookieHeader.split(";")) {
            String[] pair = cookie.trim().split("=", 2);
            if (pair.length != 2 || !SESSION_COOKIE.equals(pair[0])) continue;
            UserSession session = SESSIONS.get(pair[1]);
            if (session == null) return null;
            if (System.currentTimeMillis() - session.lastAccess > SESSION_TTL_MILLIS) {
                SESSIONS.remove(pair[1], session);
                return null;
            }
            session.lastAccess = System.currentTimeMillis();
            return session;
        }
        return null;
    }

    private static void clearSession(HttpExchange ex) {
        String cookieHeader = ex.getRequestHeaders().getFirst("Cookie");
        if (cookieHeader != null) {
            for (String cookie : cookieHeader.split(";")) {
                String[] pair = cookie.trim().split("=", 2);
                if (pair.length == 2 && SESSION_COOKIE.equals(pair[0])) SESSIONS.remove(pair[1]);
            }
        }
        String secure = "https".equalsIgnoreCase(ex.getRequestHeaders().getFirst("X-Forwarded-Proto")) ? "; Secure" : "";
        ex.getResponseHeaders().add("Set-Cookie", SESSION_COOKIE + "=; Path=/; Max-Age=0; HttpOnly; SameSite=Lax" + secure);
    }

    private static void handleDashboard(HttpExchange ex) throws IOException {
        UserSession session = getSession(ex);
        if (session == null) {
            redirect(ex, "/");
            return;
        }
        boolean isProfessor = "PROFESSOR".equals(session.role);
        boolean isCoordinator = "COORDINATOR".equals(session.role);
        Map<String, String> queryParameters = parseQuery(ex.getRequestURI().getRawQuery());
        String passwordError = passwordChangeError(queryParameters.get("passwordError"));
        String passwordDialogOpen = passwordError.isEmpty() ? "" : " data-show-on-load='true'";
        String passwordErrorMarkup = passwordError.isEmpty() ? ""
            : "<p class='password-error' role='alert'>" + esc(passwordError) + "</p>";
        String passwordSuccessBanner = "1".equals(queryParameters.get("passwordUpdated"))
            ? "<div class='password-success' role='status'>Password updated successfully.</div>" : "";

        StringBuilder rows = new StringBuilder();
        String query = "SELECT * FROM notices";
        if ("STUDENT".equals(session.role)) query += " WHERE expiry_date >= CURDATE()";
        if (isProfessor) query += " WHERE posted_by_email = ?";
        query += " ORDER BY CASE WHEN priority='Urgent' THEN 1 ELSE 2 END, id DESC";
        try (Connection conn = getConn();
             PreparedStatement ps = conn.prepareStatement(query)) {
            if (isProfessor) ps.setString(1, session.email);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int id = rs.getInt("id");
                    String title = rs.getString("title");
                    String cat = rs.getString("category");
                    String priority = rs.getString("priority");
                    String desc = rs.getString("description");
                    String postedBy = rs.getString("posted_by");
                    String subject = rs.getString("subject");
                    String expiry = rs.getString("expiry_date");
                    String attachment = renderAttachment(rs.getString("attachment_name"), rs.getString("attachment_data"));
                    String priBadge = "Urgent".equalsIgnoreCase(priority)
                        ? "<span class='urg'>URGENT</span>"
                        : "<span class='norm'>" + esc(priority) + "</span>";
                    String delBtn = isProfessor || isCoordinator
                        ? "<form method='POST' action='/delete' style='display:inline'>"
                          + "<input type='hidden' name='id' value='" + id + "'>"
                          + "<button class='del'>Delete</button></form>"
                        : "";
                    String comments = renderComments(conn, id, session);

                    rows.append("<div class='notice'>")
                        .append("<div class='ntop'><span class='tag'>").append(esc(cat)).append("</span>")
                        .append(priBadge)
                        .append("<span class='dt'>Valid till: ").append(esc(expiry)).append("</span>")
                        .append(delBtn).append("</div>")
                        .append("<h3>").append(esc(title)).append("</h3>")
                        .append("<p>").append(esc(desc)).append("</p>")
                        .append(attachment)
                        .append("<div class='by'>Posted by: ").append(esc(postedBy))
                        .append(subject == null || subject.isBlank() ? "" : " <span class='subject-tag'>" + esc(subject) + "</span>")
                        .append("</div>")
                        .append(comments)
                        .append("</div>");
                }
            }
        } catch (Exception e) {
            rows.append("<div class='err'>Could not load notices: ").append(esc(e.getMessage())).append("</div>");
        }

        String defaultExpiry = LocalDate.now().plusDays(15).toString();
        String adminForm = isProfessor || isCoordinator ? """
            <button class='post-trigger' type='button' onclick="document.getElementById('post-notice-modal').showModal()">+ Post New Notice</button>
            <dialog class='post-modal' id='post-notice-modal'>
              <form class='postbox' method='POST' action='/add' enctype='multipart/form-data' onsubmit='return validateAttachment(this)'>
                <button class='modal-close' type='button' aria-label='Close' onclick='closeNoticeModal()'>×</button>
                <h3>Publish New Notice</h3>
                <div class='row'>
                  <input type='text' name='title' placeholder='Notice Title' required>
                  <select name='category'><option>Exams</option><option>Academic</option><option>Assignment</option><option>Events</option><option>Placement</option></select>
                  <select name='priority'><option>Urgent</option><option>Normal</option></select>
                  <input type='date' name='expiry_date' value='""" + defaultExpiry + "' required>" + """
                </div>
                <textarea name='description' rows='3' placeholder='Write notice details...' required></textarea>
                <label class='file-label'>Paper Notice Attachment (JPG, PNG, WEBP, or PDF; maximum 4 MB)
                  <input type='file' name='attachment' accept='image/png, image/jpeg, image/webp, application/pdf'>
                </label>
                <div class='modal-actions'><button type='button' class='cancel-modal' onclick='closeNoticeModal()'>Cancel</button><button type='submit'>Publish Notice</button></div>
              </form>
            </dialog>
            """ : "";

        String html = """
            <!DOCTYPE html><html><head><meta charset='UTF-8'><meta name='viewport' content='width=device-width,initial-scale=1'>
            <link rel='preconnect' href='https://fonts.googleapis.com'>
            <link rel='preconnect' href='https://fonts.gstatic.com' crossorigin>
            <link href='https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600&family=Plus+Jakarta+Sans:wght@600;700;800&display=swap' rel='stylesheet'>
            <title>GNIMS Notice Board</title>
            <style>
              *{box-sizing:border-box;font-family:'Inter','Segoe UI',system-ui,sans-serif;margin:0;padding:0}
              body,input,select,textarea,p{font-family:'Inter','Segoe UI',system-ui,sans-serif;-webkit-font-smoothing:antialiased}
              h1,h2,h3,.title,button{font-family:'Plus Jakarta Sans','Segoe UI',system-ui,sans-serif}
              h1,h2,h3,.title{letter-spacing:-.02em}
              body{background:#f1f5f9;color:#0f172a}
              header{background:#0f172a;color:#fff;padding:16px 32px;display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:10px}
              .header-actions{display:flex;align-items:center;gap:10px;flex-wrap:wrap}
              .header-actions form{margin:0}
              .header-actions button{margin:0}
              header a{color:#93c5fd;text-decoration:none;font-size:14px;font-weight:600}
              header strong{font-family:'Plus Jakarta Sans','Segoe UI',system-ui,sans-serif;font-size:22px;font-weight:700;letter-spacing:-.02em}
              .wrap{max-width:920px;margin:28px auto;padding:0 16px}
              .postbox,.notice{background:#fff;border:1px solid #e2e8f0;border-radius:16px;padding:22px;margin-bottom:16px;box-shadow:0 2px 8px rgba(0,0,0,.03)}
              .post-trigger{display:block;width:auto;margin:0 0 18px auto;padding:10px 16px;border-radius:12px}
              .post-modal{width:min(720px,calc(100% - 28px));max-height:90vh;overflow:hidden;border:0;border-radius:20px;padding:0;background:transparent}
              .post-modal[open]{animation:modal-in .18s ease-out}
              .post-modal.closing{animation:modal-out .14s ease-in forwards}
              .post-modal::backdrop{background:rgba(15,23,42,.58);backdrop-filter:blur(4px)}
              .post-modal .postbox{position:relative;max-height:90vh;overflow-y:auto;margin:0;padding:28px;border-radius:20px;box-shadow:0 24px 70px rgba(15,23,42,.24)}
              .modal-close{position:absolute;right:13px;top:10px;width:34px;margin:0;padding:0;border-radius:999px;background:transparent;color:#64748b;font-size:26px}
              .modal-actions{display:flex;justify-content:flex-end;gap:10px;margin-top:8px}
              .modal-actions button{width:auto;margin:0;border-radius:12px}
              .cancel-modal{background:#e2e8f0;color:#334155}
              .cancel-modal:hover{background:#cbd5e1}
              .subject-tag{display:inline-block;margin-left:7px;padding:3px 8px;border-radius:999px;background:#eff6ff;color:#1d4ed8;font-family:'Plus Jakarta Sans','Segoe UI',system-ui,sans-serif;font-size:12px;font-weight:600;letter-spacing:.02em}
              @keyframes modal-in{from{opacity:0;transform:translateY(8px) scale(.98)}to{opacity:1;transform:translateY(0) scale(1)}}
              @keyframes modal-out{to{opacity:0;transform:translateY(7px) scale(.98)}}
              .row{display:flex;gap:10px;margin:12px 0;flex-wrap:wrap}
              input,select,textarea{padding:10px;border:1px solid #cbd5e1;border-radius:12px;font-size:14px;font-weight:500}
              input[type=text]{flex:2;min-width:200px}
              select,input[type=date]{flex:1;min-width:130px}
              textarea{width:100%}
              .file-label{display:block;margin-top:12px;color:#334155;font-size:13px;font-weight:600}
              input[type=file]{display:block;width:100%;margin-top:7px}
              input[type=file]::file-selector-button{margin-right:10px;padding:8px 11px;border:1px solid #cbd5e1;border-radius:12px;background:#f8fafc;color:#334155;cursor:pointer;transition:background-color .18s,border-color .18s}
              input[type=file]::file-selector-button:hover{border-color:#94a3b8;background:#eef2f7}
              .attachment{margin-top:14px}
              .attachment img{display:block;max-width:100%;max-height:360px;object-fit:contain;border-radius:8px}
              .attachment iframe{display:block;width:100%;height:350px;border:1px solid #e2e8f0;border-radius:12px}
              .attachment-link{display:inline-block;margin-top:10px;padding:8px 12px;border-radius:12px;background:#2563eb;color:#fff;text-decoration:none;font-size:13px;font-weight:600;transition:background-color .18s,box-shadow .18s,transform .18s}
              .attachment-link:hover{background:#1d4ed8}
              .coordinator-banner{margin-bottom:16px;padding:12px 16px;border:1px solid #bfdbfe;border-radius:12px;background:#eff6ff;color:#1e40af;font-family:'Plus Jakarta Sans','Segoe UI',system-ui,sans-serif;font-size:12px;font-weight:600}
              .comments{margin-top:16px;padding-top:12px;border-top:1px solid #e2e8f0}
              .comments summary{font-weight:700;color:#334155;cursor:pointer}
              .comment{margin-top:10px;padding:10px 12px;border-radius:12px;background:#f8fafc}
              .comment-head{display:flex;align-items:center;gap:8px;color:#64748b;font-size:12px}
              .comment-badge{padding:2px 7px;border-radius:999px;background:#e0e7ff;color:#3730a3;font-family:'Plus Jakarta Sans','Segoe UI',system-ui,sans-serif;font-size:12px;font-weight:600;letter-spacing:.02em}
              .comment p{margin-top:6px;font-size:14px;font-weight:400;line-height:1.6;white-space:pre-wrap}
              .comment-form{display:flex;gap:8px;margin-top:12px}
              .comment-form textarea{flex:1;min-width:0;min-height:44px}
              .comment-form button{margin:0;white-space:nowrap}
              button{margin-top:10px;padding:10px 18px;background:#2563eb;color:#fff;border:none;border-radius:12px;font-family:'Plus Jakarta Sans','Segoe UI',system-ui,sans-serif;font-size:14px;font-weight:600;cursor:pointer;transition:background-color .18s,border-color .18s,color .18s,box-shadow .18s,transform .18s}
              button:hover{background:#1d4ed8}
              .del{background:#ef4444;padding:5px 10px;font-size:12px;margin:0 0 0 10px;border-radius:12px}
              .ntop{display:flex;align-items:center;gap:8px;margin-bottom:10px;flex-wrap:wrap}
              .tag{background:#dbeafe;color:#1d4ed8;padding:3px 10px;border-radius:999px;font-family:'Plus Jakarta Sans','Segoe UI',system-ui,sans-serif;font-size:12px;font-weight:600;letter-spacing:.02em}
              .urg{background:#fee2e2;color:#b91c1c;padding:3px 10px;border-radius:999px;font-family:'Plus Jakarta Sans','Segoe UI',system-ui,sans-serif;font-size:12px;font-weight:600;letter-spacing:.02em}
              .norm{background:#f1f5f9;color:#475569;padding:3px 10px;border-radius:999px;font-family:'Plus Jakarta Sans','Segoe UI',system-ui,sans-serif;font-size:12px;font-weight:600;letter-spacing:.02em}
              .dt{color:#64748b;font-size:12px;margin-left:auto}
              h3{font-size:19px;font-weight:700;margin-bottom:6px}
              p{color:#334155;line-height:1.6;font-size:14px;font-weight:400;white-space:pre-wrap}
              .post-modal h3{font-size:26px;font-weight:700}
              .by{margin-top:12px;font-size:12px;color:#64748b;font-weight:600}
              .err{background:#fee2e2;color:#b91c1c;padding:12px;border-radius:12px}
              .password-success{margin-bottom:16px;padding:12px 16px;border:1px solid #a7f3d0;border-left:4px solid #10b981;border-radius:12px;background:#ecfdf5;color:#065f46;font-size:14px;font-weight:600}
              .password-modal{width:min(480px,calc(100% - 28px));max-height:90vh;overflow:hidden;border:0;border-radius:20px;padding:0;background:#fff;box-shadow:0 24px 70px rgba(15,23,42,.24)}
              .password-modal[open]{margin:auto;animation:modal-in .18s ease-out}
              .password-modal.closing{animation:modal-out .14s ease-in forwards}
              .password-modal::backdrop{background:rgba(15,23,42,.58);backdrop-filter:blur(4px)}
              .password-form{position:relative;padding:28px;border-radius:20px}
              .password-form h2{margin-bottom:6px;font-size:24px}
              .password-form>p{margin-bottom:16px;color:#64748b;font-size:14px}
              .password-form label{display:block;margin:13px 0 6px;color:#334155;font-size:13px;font-weight:600}
              .password-field{display:flex;gap:8px}
              .password-field input{flex:1;min-width:0}
              .password-field button{width:64px;margin:0;padding:8px;border-radius:12px;background:#e2e8f0;color:#334155;font-size:12px}
              .password-actions{display:flex;justify-content:flex-end;gap:10px;margin-top:20px}
              .password-actions button{width:auto;margin:0}
              .password-actions .cancel-modal{background:#e2e8f0;color:#334155}
              .password-error{margin:12px 0 0!important;padding:10px 12px;border:1px solid #fecdd3;border-left:4px solid #e11d48;border-radius:12px;background:#fff1f2;color:#9f1239!important}
            </style></head><body>
            <header><div><strong>GNIMS Digital Notice Board</strong> &nbsp;|&nbsp; """ + esc(session.fullName) + " (" + esc(session.role) + ")</div>"
            + "<div class='header-actions'><button type='button' onclick=\"document.getElementById('change-password-modal').showModal()\">Change Password</button>"
            + "<form method='POST' action='/logout'><button type='submit'>Logout</button></form></div></header>"
            + "<div class='wrap'>" + (isCoordinator
                ? "<div class='coordinator-banner'>MCA Coordinator — Viewing All Faculty Notices</div>" : "")
            + passwordSuccessBanner + adminForm + (rows.length() == 0 ? "<div class='notice'>No active notices posted yet.</div>" : rows)
            + "</div><dialog class='password-modal' id='change-password-modal'" + passwordDialogOpen + "><form class='password-form' method='POST' action='/change-password'>"
            + "<button class='modal-close' type='button' aria-label='Close' onclick='closePasswordModal()'>×</button>"
            + "<h2>Change Password</h2><p>Choose a new password with at least 6 characters.</p>"
            + "<label for='current-password'>Current Password</label><div class='password-field'><input id='current-password' name='currentPassword' type='password' autocomplete='current-password' required>"
            + "<button type='button' data-password-target='current-password' aria-label='Show current password'>Show</button></div>"
            + "<label for='new-password'>New Password</label><div class='password-field'><input id='new-password' name='newPassword' type='password' minlength='6' autocomplete='new-password' required>"
            + "<button type='button' data-password-target='new-password' aria-label='Show new password'>Show</button></div>"
            + "<label for='confirm-new-password'>Confirm New Password</label><div class='password-field'><input id='confirm-new-password' name='confirmNewPassword' type='password' minlength='6' autocomplete='new-password' required>"
            + "<button type='button' data-password-target='confirm-new-password' aria-label='Show confirmation password'>Show</button></div>"
            + passwordErrorMarkup
            + "<div class='password-actions'><button type='button' class='cancel-modal' onclick='closePasswordModal()'>Cancel</button><button type='submit'>Update Password</button></div></form></dialog>"
            + "<script>function closeNoticeModal(){const dialog=document.getElementById('post-notice-modal');if(!dialog||!dialog.open||dialog.classList.contains('closing'))return;dialog.classList.add('closing');setTimeout(()=>{if(dialog.open)dialog.close();dialog.classList.remove('closing');},140);}const noticeDialog=document.getElementById('post-notice-modal');if(noticeDialog){noticeDialog.addEventListener('cancel',event=>{event.preventDefault();closeNoticeModal();});noticeDialog.addEventListener('keydown',event=>{if(event.key==='Escape'){event.preventDefault();closeNoticeModal();}});}function closePasswordModal(){const dialog=document.getElementById('change-password-modal');if(!dialog||!dialog.open||dialog.classList.contains('closing'))return;dialog.classList.add('closing');setTimeout(()=>{if(dialog.open)dialog.close();dialog.classList.remove('closing');},140);}const passwordDialog=document.getElementById('change-password-modal');passwordDialog.addEventListener('cancel',event=>{event.preventDefault();closePasswordModal();});passwordDialog.addEventListener('keydown',event=>{if(event.key==='Escape'){event.preventDefault();closePasswordModal();}});passwordDialog.querySelectorAll('[data-password-target]').forEach(button=>button.addEventListener('click',()=>{const input=document.getElementById(button.dataset.passwordTarget);input.type=input.type==='password'?'text':'password';const visible=input.type==='text';button.textContent=visible?'Hide':'Show';button.setAttribute('aria-label',(visible?'Hide':'Show')+' '+input.id.replaceAll('-',' '));}));const passwordForm=passwordDialog.querySelector('form');let passwordError=passwordForm.querySelector('.password-error');function showPasswordError(message){if(!passwordError){passwordError=document.createElement('p');passwordError.className='password-error';passwordError.setAttribute('role','alert');passwordForm.querySelector('.password-actions').before(passwordError);}passwordError.textContent=message;}passwordForm.addEventListener('input',()=>{if(passwordError){passwordError.remove();passwordError=null;}});passwordForm.addEventListener('submit',event=>{const current=passwordForm.elements.currentPassword.value;const next=passwordForm.elements.newPassword.value;const confirm=passwordForm.elements.confirmNewPassword.value;let message='';if(!current||!next||!confirm)message='Please complete all password fields.';else if(next.length<6)message='Your new password must be at least 6 characters long.';else if(next===current)message='Your new password must be different from your current password.';else if(next!==confirm)message='The new password and confirmation do not match.';if(message){event.preventDefault();showPasswordError(message);}});if(passwordDialog.dataset.showOnLoad)passwordDialog.showModal();const successBanner=document.querySelector('.password-success');if(successBanner)setTimeout(()=>successBanner.remove(),3500);function validateAttachment(form){const file=form.elements.attachment.files[0];if(file&&file.size>" + MAX_ATTACHMENT_BYTES
            + "){alert('Attachments must be 4 MB or smaller. Please choose another file.');form.elements.attachment.value='';return false;}return true;}</script></body></html>";
        sendHtml(ex, html);
    }

    private static String renderComments(Connection conn, int noticeId, UserSession session) throws SQLException {
        StringBuilder html = new StringBuilder("<details class='comments'><summary>Questions &amp; Comments</summary>");
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT commenter_name, commenter_roll_or_role, comment_text, created_at "
                + "FROM notice_comments WHERE notice_id = ? ORDER BY created_at ASC, id ASC")) {
            ps.setInt(1, noticeId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Timestamp createdAt = rs.getTimestamp("created_at");
                    String timestamp = createdAt == null ? "" : createdAt.toLocalDateTime()
                        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
                    html.append("<div class='comment'><div class='comment-head'><strong>")
                        .append(esc(rs.getString("commenter_name"))).append("</strong><span class='comment-badge'>")
                        .append(esc(rs.getString("commenter_roll_or_role"))).append("</span><time>")
                        .append(esc(timestamp)).append("</time></div><p>")
                        .append(esc(rs.getString("comment_text"))).append("</p></div>");
                }
            }
        }
        String placeholder = "STUDENT".equals(session.role) ? "Ask a question about this notice..." : "Reply to this notice...";
        html.append("<form class='comment-form' method='POST' action='/comment'>")
            .append("<input type='hidden' name='notice_id' value='").append(noticeId).append("'>")
            .append("<textarea name='comment_text' maxlength='2000' placeholder='").append(esc(placeholder))
            .append("' required></textarea><button type='submit'>Ask / Reply</button></form></details>");
        return html.toString();
    }

    private static void handleAddNotice(HttpExchange ex) throws IOException {
        UserSession session = getSession(ex);
        if (session == null) {
            sendUploadError(ex, "Please sign in before publishing a notice.", 401);
            return;
        }
        if (!"PROFESSOR".equals(session.role) && !"COORDINATOR".equals(session.role)) {
            sendUploadError(ex, "Only teachers or the coordinator can publish notices.", 403);
            return;
        }
        try {
            FormSubmission submission = parseSubmission(ex);
            Map<String, String> f = submission.fields;
            try (Connection conn = getConn();
                 PreparedStatement ps = conn.prepareStatement(
                     "INSERT INTO notices (title, description, category, priority, posted_by, posted_by_email, subject, expiry_date, attachment_name, attachment_data) "
                     + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                ps.setString(1, f.getOrDefault("title", ""));
                ps.setString(2, f.getOrDefault("description", ""));
                ps.setString(3, f.getOrDefault("category", "Academic"));
                ps.setString(4, f.getOrDefault("priority", "Normal"));
                ps.setString(5, session.fullName);
                ps.setString(6, session.email);
                if (session.subject == null) ps.setNull(7, Types.VARCHAR);
                else ps.setString(7, session.subject);
                ps.setString(8, f.getOrDefault("expiry_date", LocalDate.now().plusDays(15).toString()));
                if (submission.attachment == null) {
                    ps.setNull(9, Types.VARCHAR);
                    ps.setNull(10, Types.LONGVARCHAR);
                } else {
                    ps.setString(9, submission.attachment.name);
                    ps.setString(10, submission.attachment.dataUri);
                }
                ps.executeUpdate();
            }
        } catch (UploadException e) {
            sendUploadError(ex, e.getMessage(), e.statusCode);
            return;
        } catch (Exception e) {
            e.printStackTrace();
            sendUploadError(ex, "The notice could not be published. Please try again.", 500);
            return;
        }
        redirect(ex, "/dashboard");
    }

    private static void handleDeleteNotice(HttpExchange ex) throws IOException {
        UserSession session = getSession(ex);
        if (session == null) {
            sendUploadError(ex, "Please sign in before deleting a notice.", 401);
            return;
        }
        if (!"PROFESSOR".equals(session.role) && !"COORDINATOR".equals(session.role)) {
            sendUploadError(ex, "You do not have permission to delete notices.", 403);
            return;
        }
        Map<String, String> form = parseForm(ex);
        int noticeId;
        try {
            noticeId = Integer.parseInt(form.getOrDefault("id", "0"));
        } catch (NumberFormatException e) {
            sendUploadError(ex, "The notice id is invalid.", 400);
            return;
        }
        String sql = "COORDINATOR".equals(session.role)
            ? "DELETE FROM notices WHERE id = ?"
            : "DELETE FROM notices WHERE id = ? AND posted_by_email = ?";
        try (Connection conn = getConn(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, noticeId);
            if ("PROFESSOR".equals(session.role)) ps.setString(2, session.email);
            if (ps.executeUpdate() == 0) {
                sendUploadError(ex, "Notice not found or you do not own it.", 404);
                return;
            }
        } catch (SQLException e) {
            e.printStackTrace();
            sendUploadError(ex, "The notice could not be deleted. Please try again.", 500);
            return;
        }
        redirect(ex, "/dashboard");
    }

    private static void handleComment(HttpExchange ex) throws IOException {
        UserSession session = getSession(ex);
        if (session == null) {
            sendUploadError(ex, "Please sign in before commenting.", 401);
            return;
        }
        Map<String, String> form = parseForm(ex);
        int noticeId;
        try {
            noticeId = Integer.parseInt(form.getOrDefault("notice_id", "0"));
        } catch (NumberFormatException e) {
            sendUploadError(ex, "The notice id is invalid.", 400);
            return;
        }
        String commentText = form.getOrDefault("comment_text", "").trim();
        if (commentText.isEmpty() || commentText.length() > 2000) {
            sendUploadError(ex, "Comment text must be between 1 and 2000 characters.", 400);
            return;
        }
        String visibilitySql;
        if ("STUDENT".equals(session.role)) {
            visibilitySql = "SELECT id FROM notices WHERE id = ? AND expiry_date >= CURDATE()";
        } else if ("COORDINATOR".equals(session.role)) {
            visibilitySql = "SELECT id FROM notices WHERE id = ?";
        } else {
            visibilitySql = "SELECT id FROM notices WHERE id = ? AND posted_by_email = ?";
        }
        try (Connection conn = getConn();
             PreparedStatement visible = conn.prepareStatement(visibilitySql)) {
            visible.setInt(1, noticeId);
            if ("PROFESSOR".equals(session.role)) visible.setString(2, session.email);
            try (ResultSet rs = visible.executeQuery()) {
                if (!rs.next()) {
                    sendUploadError(ex, "That notice is not available for your account.", 404);
                    return;
                }
            }
            String commenterRole = "STUDENT".equals(session.role) ? session.rollNo : "Faculty";
            try (PreparedStatement insert = conn.prepareStatement(
                    "INSERT INTO notice_comments (notice_id, commenter_name, commenter_roll_or_role, comment_text) "
                    + "VALUES (?, ?, ?, ?)")) {
                insert.setInt(1, noticeId);
                insert.setString(2, session.fullName);
                insert.setString(3, commenterRole == null || commenterRole.isBlank() ? "Student" : commenterRole);
                insert.setString(4, commentText);
                insert.executeUpdate();
            }
        } catch (SQLException e) {
            e.printStackTrace();
            sendUploadError(ex, "Your comment could not be saved. Please try again.", 500);
            return;
        }
        redirect(ex, "/dashboard");
    }

    private static void handleLogout(HttpExchange ex) throws IOException {
        clearSession(ex);
        redirect(ex, "/");
    }

    private static void handleChangePassword(HttpExchange ex) throws IOException {
        if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
            ex.getResponseHeaders().set("Allow", "POST");
            ex.sendResponseHeaders(405, -1);
            return;
        }
        UserSession session = getSession(ex);
        if (session == null) {
            redirect(ex, "/");
            return;
        }
        if (!isGnimsEmail(session.email)) {
            redirect(ex, "/dashboard?passwordError=service");
            return;
        }

        Map<String, String> form = parseForm(ex);
        String currentPassword = form.getOrDefault("currentPassword", "");
        String newPassword = form.getOrDefault("newPassword", "");
        String confirmNewPassword = form.getOrDefault("confirmNewPassword", "");
        String errorCode = "";
        if (currentPassword.isEmpty() || newPassword.isEmpty() || confirmNewPassword.isEmpty()) {
            errorCode = "empty";
        } else {
            try (Connection conn = getConn();
                 PreparedStatement select = conn.prepareStatement(
                     "SELECT password FROM users WHERE LOWER(username)=? LIMIT 1")) {
                select.setString(1, session.email.toLowerCase(Locale.ROOT));
                try (ResultSet rs = select.executeQuery()) {
                    if (!rs.next() || !currentPassword.equals(rs.getString("password"))) {
                        errorCode = "current";
                    }
                }
                if (errorCode.isEmpty() && newPassword.length() < 6) {
                    errorCode = "minimum";
                } else if (errorCode.isEmpty() && newPassword.equals(currentPassword)) {
                    errorCode = "same";
                } else if (errorCode.isEmpty() && !newPassword.equals(confirmNewPassword)) {
                    errorCode = "mismatch";
                }
                if (errorCode.isEmpty()) {
                    try (PreparedStatement update = conn.prepareStatement(
                            "UPDATE users SET password=? WHERE LOWER(username)=? AND password=?")) {
                        update.setString(1, newPassword);
                        update.setString(2, session.email.toLowerCase(Locale.ROOT));
                        update.setString(3, currentPassword);
                        if (update.executeUpdate() != 1) errorCode = "current";
                    }
                }
            } catch (SQLException e) {
                e.printStackTrace();
                errorCode = "service";
            }
        }

        if (errorCode.isEmpty()) {
            redirect(ex, "/dashboard?passwordUpdated=1");
        } else {
            redirect(ex, "/dashboard?passwordError="
                + URLEncoder.encode(errorCode, StandardCharsets.UTF_8));
        }
    }

    private static String passwordChangeError(String code) {
        if (code == null) return "";
        switch (code) {
            case "empty": return "Please complete all password fields.";
            case "current": return "Your current password is incorrect. Please try again.";
            case "minimum": return "Your new password must be at least 6 characters long.";
            case "same": return "Your new password must be different from your current password.";
            case "mismatch": return "The new password and confirmation do not match.";
            case "service": return AUTH_SERVICE_ERROR;
            default: return "";
        }
    }

    private static boolean isGnimsEmail(String email) {
        return email != null && email.matches("(?i)^[^@\\s]+@gnims\\.com$");
    }

    private static FormSubmission parseSubmission(HttpExchange ex) throws IOException, UploadException {
        String contentType = ex.getRequestHeaders().getFirst("Content-Type");
        if (contentType == null || !contentType.toLowerCase(Locale.ROOT).startsWith("multipart/form-data")) {
            throw new UploadException("Please submit the notice using the provided form.", 400);
        }
        String boundary = null;
        for (String parameter : contentType.split(";")) {
            String trimmed = parameter.trim();
            if (trimmed.toLowerCase(Locale.ROOT).startsWith("boundary=")) {
                boundary = trimmed.substring("boundary=".length()).trim();
                if (boundary.length() >= 2 && boundary.startsWith("\"") && boundary.endsWith("\"")) {
                    boundary = boundary.substring(1, boundary.length() - 1);
                }
                break;
            }
        }
        if (boundary == null || boundary.isEmpty()) {
            throw new UploadException("The upload could not be read. Please try again.", 400);
        }

        byte[] body = readRequestBody(ex);
        byte[] marker = ("--" + boundary).getBytes(StandardCharsets.ISO_8859_1);
        byte[] separator = ("\r\n--" + boundary).getBytes(StandardCharsets.ISO_8859_1);
        Map<String, String> fields = new HashMap<>();
        Attachment attachment = null;
        int cursor = indexOf(body, marker, 0);
        if (cursor != 0) {
            throw new UploadException("The upload could not be read. Please try again.", 400);
        }
        cursor += marker.length;

        while (cursor < body.length) {
            if (cursor + 1 < body.length && body[cursor] == '-' && body[cursor + 1] == '-') {
                break;
            }
            if (cursor + 1 >= body.length || body[cursor] != '\r' || body[cursor + 1] != '\n') {
                throw new UploadException("The upload could not be read. Please try again.", 400);
            }
            cursor += 2;
            int headerEnd = indexOf(body, new byte[]{'\r', '\n', '\r', '\n'}, cursor);
            if (headerEnd < 0) {
                throw new UploadException("The upload could not be read. Please try again.", 400);
            }
            String headers = new String(body, cursor, headerEnd - cursor, StandardCharsets.ISO_8859_1);
            int dataStart = headerEnd + 4;
            int partEnd = indexOf(body, separator, dataStart);
            if (partEnd < 0) {
                throw new UploadException("The upload could not be read. Please try again.", 400);
            }
            String fieldName = dispositionParameter(headers, "name");
            String filename = dispositionParameter(headers, "filename");
            byte[] partData = Arrays.copyOfRange(body, dataStart, partEnd);
            if ("attachment".equals(fieldName) && filename != null && !filename.isEmpty()) {
                if (attachment != null) {
                    throw new UploadException("Please attach only one file to a notice.", 400);
                }
                attachment = createAttachment(filename, partContentType(headers), partData);
            } else if (fieldName != null && !"attachment".equals(fieldName)) {
                fields.put(fieldName, new String(partData, StandardCharsets.UTF_8));
            }
            cursor = partEnd + separator.length;
        }
        return new FormSubmission(fields, attachment);
    }

    private static byte[] readRequestBody(HttpExchange ex) throws IOException, UploadException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int total = 0;
        int count;
        while ((count = ex.getRequestBody().read(buffer)) != -1) {
            total += count;
            if (total > MAX_REQUEST_BYTES) {
                throw new UploadException("Attachments must be 4 MB or smaller. Please choose a smaller file.", 413);
            }
            body.write(buffer, 0, count);
        }
        return body.toByteArray();
    }

    private static Attachment createAttachment(String originalName, String contentType, byte[] bytes) throws UploadException {
        if (bytes.length > MAX_ATTACHMENT_BYTES) {
            throw new UploadException("Attachments must be 4 MB or smaller. Please choose a smaller file.", 413);
        }
        String mimeType = contentType == null ? "" : contentType.trim().toLowerCase(Locale.ROOT);
        if (!isSupportedFile(mimeType, bytes)) {
            throw new UploadException("Choose a JPG, PNG, WEBP, or PDF file.", 415);
        }
        String filename = originalName.replace('\\', '/');
        filename = filename.substring(filename.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}]", "").trim();
        if (filename.isEmpty()) {
            filename = "attachment";
        }
        if (filename.length() > 255) {
            throw new UploadException("The attachment filename must be 255 characters or fewer.", 400);
        }
        String dataUri = "data:" + mimeType + ";base64," + Base64.getEncoder().encodeToString(bytes);
        return new Attachment(filename, dataUri);
    }

    private static boolean isSupportedFile(String mimeType, byte[] bytes) {
        if ("image/jpeg".equals(mimeType)) {
            return bytes.length >= 3 && (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8 && (bytes[2] & 0xff) == 0xff;
        }
        if ("image/png".equals(mimeType)) {
            byte[] signature = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10};
            return startsWith(bytes, signature);
        }
        if ("image/webp".equals(mimeType)) {
            return bytes.length >= 12 && asciiAt(bytes, 0, "RIFF") && asciiAt(bytes, 8, "WEBP");
        }
        if ("application/pdf".equals(mimeType)) {
            return bytes.length >= 5 && asciiAt(bytes, 0, "%PDF-");
        }
        return false;
    }

    private static boolean startsWith(byte[] bytes, byte[] prefix) {
        if (bytes.length < prefix.length) return false;
        for (int i = 0; i < prefix.length; i++) {
            if (bytes[i] != prefix[i]) return false;
        }
        return true;
    }

    private static boolean asciiAt(byte[] bytes, int offset, String value) {
        if (bytes.length < offset + value.length()) return false;
        for (int i = 0; i < value.length(); i++) {
            if (bytes[offset + i] != (byte) value.charAt(i)) return false;
        }
        return true;
    }

    private static String partContentType(String headers) {
        for (String line : headers.split("\r\n")) {
            if (line.toLowerCase(Locale.ROOT).startsWith("content-type:")) {
                return line.substring(line.indexOf(':') + 1).trim();
            }
        }
        return "";
    }

    private static String dispositionParameter(String headers, String parameterName) {
        Pattern pattern = Pattern.compile("(?:^|;)\\s*" + Pattern.quote(parameterName) + "=\"([^\"]*)\"", Pattern.CASE_INSENSITIVE);
        for (String line : headers.split("\r\n")) {
            if (line.toLowerCase(Locale.ROOT).startsWith("content-disposition:")) {
                Matcher matcher = pattern.matcher(line.substring(line.indexOf(':') + 1));
                if (matcher.find()) return matcher.group(1);
            }
        }
        return null;
    }

    private static int indexOf(byte[] data, byte[] pattern, int start) {
        outer:
        for (int i = Math.max(0, start); i <= data.length - pattern.length; i++) {
            for (int j = 0; j < pattern.length; j++) {
                if (data[i + j] != pattern[j]) continue outer;
            }
            return i;
        }
        return -1;
    }

    private static String renderAttachment(String filename, String dataUri) {
        if (dataUri == null || filename == null) return "";
        String escapedFilename = esc(filename);
        String escapedData = esc(dataUri);
        if (dataUri.startsWith("data:image/png;base64,") || dataUri.startsWith("data:image/jpeg;base64,")
                || dataUri.startsWith("data:image/webp;base64,")) {
            return "<div class='attachment'><img src='" + escapedData + "' alt='Attachment: " + escapedFilename + "'>"
                + "<a class='attachment-link' href='" + escapedData + "' target='_blank' rel='noopener'>View Full Image</a> "
                + "<a class='attachment-link' href='" + escapedData + "' download='" + escapedFilename + "'>Download</a></div>";
        }
        if (dataUri.startsWith("data:application/pdf;base64,")) {
            return "<div class='attachment'><iframe src='" + escapedData + "' title='PDF attachment: " + escapedFilename + "'></iframe>"
                + "<a class='attachment-link' href='" + escapedData + "' download='" + escapedFilename + "'>Open / Download PDF ("
                + escapedFilename + ")</a></div>";
        }
        return "";
    }

    private static void sendUploadError(HttpExchange ex, String message, int statusCode) throws IOException {
        String html = "<!doctype html><html><head><meta charset='UTF-8'><meta name='viewport' content='width=device-width,initial-scale=1'>"
            + "<title>Notice upload error</title></head><body style='font-family:system-ui,sans-serif;max-width:560px;margin:12vh auto;padding:24px;color:#0f172a'>"
            + "<h1>Notice not published</h1><p>" + esc(message) + "</p><p><a href='javascript:history.back()'>Return to the notice form</a></p>"
            + (statusCode == 413 ? "<script>alert('Attachments must be 4 MB or smaller. Please choose a smaller file.');</script>" : "")
            + "</body></html>";
        byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
        ex.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }

    private static final class FormSubmission {
        final Map<String, String> fields;
        final Attachment attachment;

        FormSubmission(Map<String, String> fields, Attachment attachment) {
            this.fields = fields;
            this.attachment = attachment;
        }
    }

    private static final class Attachment {
        final String name;
        final String dataUri;

        Attachment(String name, String dataUri) {
            this.name = name;
            this.dataUri = dataUri;
        }
    }

    private static final class UploadException extends Exception {
        final int statusCode;

        UploadException(String message, int statusCode) {
            super(message);
            this.statusCode = statusCode;
        }
    }

    private static final class UserSession {
        final String email;
        final String fullName;
        final String role;
        final String rollNo;
        final String subject;
        volatile long lastAccess = System.currentTimeMillis();

        UserSession(String email, String fullName, String role, String rollNo, String subject) {
            this.email = email;
            this.fullName = fullName;
            this.role = role;
            this.rollNo = rollNo;
            this.subject = subject;
        }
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

    private static String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            .replace("\"", "&quot;").replace("'", "&#39;");
    }
}