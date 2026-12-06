import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

public class DBConnection {
    private static volatile boolean initialized = false;

    public static Connection getConnection() throws SQLException {
        String host = requiredEnvironment("DB_HOST");
        String port = requiredEnvironment("DB_PORT");
        String db = requiredEnvironment("DB_NAME");
        String user = requiredEnvironment("DB_USER");
        String pass = requiredEnvironment("DB_PASS");

        String url = "jdbc:mysql://" + host + ":" + port + "/" + db
                   + "?useSSL=true&requireSSL=true&verifyServerCertificate=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";

        Connection conn = DriverManager.getConnection(url, user, pass);
        try {
            synchronized (DBConnection.class) {
                if (!initialized) {
                    setupTables(conn);
                    initialized = true;
                }
            }
            return conn;
        } catch (SQLException e) {
            try {
                conn.close();
            } catch (SQLException closeError) {
                e.addSuppressed(closeError);
            }
            throw e;
        }
    }

    private static String requiredEnvironment(String name) throws SQLException {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new SQLException("Required environment variable " + name + " is not set.");
        }
        return value;
    }

    private static void setupTables(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS users (
                    id INT AUTO_INCREMENT PRIMARY KEY,
                    username VARCHAR(100) UNIQUE NOT NULL,
                    password VARCHAR(255) NOT NULL,
                    full_name VARCHAR(150) NOT NULL,
                    roll_no VARCHAR(30) NULL,
                    subject VARCHAR(100) NULL,
                    role ENUM('STUDENT', 'PROFESSOR', 'COORDINATOR') NOT NULL
                )
            """);

            ensureColumn(conn, "users", "roll_no", "VARCHAR(30) NULL");
            ensureColumn(conn, "users", "subject", "VARCHAR(100) NULL");
            stmt.execute("ALTER TABLE users MODIFY COLUMN role ENUM('STUDENT', 'PROFESSOR', 'COORDINATOR') NOT NULL");

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS notices (
                    id INT AUTO_INCREMENT PRIMARY KEY,
                    title VARCHAR(255) NOT NULL,
                    description TEXT NOT NULL,
                    category VARCHAR(100) NOT NULL,
                    priority VARCHAR(50) NOT NULL,
                    posted_by VARCHAR(150) NOT NULL,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    expiry_date DATE NOT NULL,
                    attachment_name VARCHAR(255) NULL,
                    attachment_data MEDIUMTEXT NULL,
                    posted_by_email VARCHAR(100) NULL,
                    subject VARCHAR(100) NULL
                )
            """);

            ensureNoticeAttachmentColumns(conn);
            ensureColumn(conn, "notices", "posted_by_email", "VARCHAR(100) NULL");
            ensureColumn(conn, "notices", "subject", "VARCHAR(100) NULL");
            stmt.execute("ALTER TABLE notices ENGINE=InnoDB");

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS notice_comments (
                    id INT AUTO_INCREMENT PRIMARY KEY,
                    notice_id INT NOT NULL,
                    commenter_name VARCHAR(150) NOT NULL,
                    commenter_roll_or_role VARCHAR(50) NOT NULL,
                    comment_text TEXT NOT NULL,
                    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    CONSTRAINT fk_notice_comments_notice FOREIGN KEY (notice_id)
                        REFERENCES notices(id) ON DELETE CASCADE
                ) ENGINE=InnoDB
            """);

            migrateLegacyAccounts(conn);
            seedUser(conn, "adnan.nagarwala@gnims.com", "student123", "Adnan Nagarwala", "26MCA064", null, "STUDENT");
            seedUser(conn, "ifrah.teacher@gnims.com", "teacher123", "Prof. Ifrah Kampoo (Advanced Java)", null, "Advanced Java", "PROFESSOR");
            seedUser(conn, "ifrah.kampoo@gnims.com", "admin123", "Prof. Ifrah Kampoo (MCA Coordinator)", null, "MCA Coordinator", "COORDINATOR");
            seedUser(conn, "mansi@gnims.com", "teacher123", "Prof. Mansi (SPM)", null, "Software Project Management (SPM)", "PROFESSOR");
            seedUser(conn, "lohita@gnims.com", "teacher123", "Prof. Lohita (Digital Marketing)", null, "Digital Marketing", "PROFESSOR");

            stmt.execute("""
                UPDATE notices
                SET posted_by_email = REPLACE(LOWER(posted_by_email), '@gnims.edu.in', '@gnims.com')
                WHERE LOWER(posted_by_email) LIKE '%@gnims.edu.in'
            """);
            stmt.execute("""
                UPDATE notices SET posted_by_email = CASE
                    WHEN LOWER(posted_by) LIKE '%ifrah kampoo%' AND LOWER(posted_by) LIKE '%mca coordinator%' THEN 'ifrah.kampoo@gnims.com'
                    WHEN LOWER(posted_by) LIKE '%ifrah kampoo%' THEN 'ifrah.teacher@gnims.com'
                    WHEN LOWER(posted_by) LIKE '%mansi%' THEN 'mansi@gnims.com'
                    WHEN LOWER(posted_by) LIKE '%lohita%' THEN 'lohita@gnims.com'
                    ELSE posted_by_email
                END
                WHERE posted_by_email IS NULL
            """);
            stmt.execute("""
                UPDATE notices n JOIN users u ON n.posted_by_email = u.username
                SET n.subject = u.subject
                WHERE n.subject IS NULL AND u.subject IS NOT NULL
            """);
            stmt.execute("""
                UPDATE notices
                SET category = CASE
                    WHEN LOWER(category) = 'academics' THEN 'Academic'
                    WHEN LOWER(category) = 'placements' THEN 'Placement'
                    ELSE category
                END
                WHERE LOWER(category) IN ('academics', 'placements')
            """);

            stmt.execute("""
                INSERT IGNORE INTO notices
                    (id, title, description, category, priority, posted_by, posted_by_email, subject, expiry_date)
                VALUES
                    (1, 'Exam Schedule', 'Exam is from 20 nov', 'Exams', 'Urgent',
                     'Prof. Ifrah Kampoo (Advanced Java)', 'ifrah.teacher@gnims.com', 'Advanced Java',
                     DATE_ADD(CURDATE(), INTERVAL 30 DAY))
            """);
        }
    }

    private static void migrateLegacyAccounts(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.executeUpdate("""
                UPDATE users
                SET full_name = CASE
                        WHEN LOWER(username) LIKE 'ifrah.kampoo@%' THEN 'Prof. Ifrah Kampoo (MCA Coordinator)'
                        WHEN LOWER(username) LIKE 'ifrah.teacher@%' THEN 'Prof. Ifrah Kampoo (Advanced Java)'
                        WHEN LOWER(username) LIKE 'adnan.nagarwala@%' THEN 'Adnan Nagarwala'
                        WHEN LOWER(username) LIKE 'mansi@%' THEN 'Prof. Mansi (SPM)'
                        WHEN LOWER(username) LIKE 'lohita@%' THEN 'Prof. Lohita (Digital Marketing)'
                        ELSE full_name
                    END,
                    password = CASE
                        WHEN LOWER(username) LIKE 'ifrah.kampoo@%' THEN 'admin123'
                        WHEN LOWER(username) LIKE 'ifrah.teacher@%' THEN 'teacher123'
                        WHEN LOWER(username) LIKE 'adnan.nagarwala@%' THEN 'student123'
                        WHEN LOWER(username) LIKE 'mansi@%' OR LOWER(username) LIKE 'lohita@%' THEN 'teacher123'
                        ELSE password
                    END,
                    roll_no = CASE WHEN LOWER(username) LIKE 'adnan.nagarwala@%' THEN '26MCA064' ELSE roll_no END,
                    subject = CASE
                        WHEN LOWER(username) LIKE 'ifrah.kampoo@%' THEN 'MCA Coordinator'
                        WHEN LOWER(username) LIKE 'ifrah.teacher@%' THEN 'Advanced Java'
                        WHEN LOWER(username) LIKE 'mansi@%' THEN 'Software Project Management (SPM)'
                        WHEN LOWER(username) LIKE 'lohita@%' THEN 'Digital Marketing'
                        ELSE subject
                    END,
                    role = CASE
                        WHEN LOWER(username) LIKE 'ifrah.kampoo@%' THEN 'COORDINATOR'
                        WHEN LOWER(username) LIKE 'ifrah.teacher@%' THEN 'PROFESSOR'
                        WHEN LOWER(username) LIKE 'adnan.nagarwala@%' THEN 'STUDENT'
                        WHEN LOWER(username) LIKE 'mansi@%' OR LOWER(username) LIKE 'lohita@%' THEN 'PROFESSOR'
                        ELSE role
                    END,
                    username = REPLACE(username, '@gnims.edu.in', '@gnims.com')
                WHERE LOWER(username) LIKE '%@gnims.edu.in'
            """);
        }
    }

    private static void seedUser(Connection conn, String email, String password, String fullName, String rollNo,
            String subject, String role)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO users (username, password, full_name, roll_no, subject, role) VALUES (?, ?, ?, ?, ?, ?) "
                + "ON DUPLICATE KEY UPDATE full_name = VALUES(full_name), roll_no = VALUES(roll_no), "
                + "subject = VALUES(subject), role = VALUES(role)")) {
            ps.setString(1, email);
            ps.setString(2, password);
            ps.setString(3, fullName);
            if (rollNo == null) ps.setNull(4, java.sql.Types.VARCHAR);
            else ps.setString(4, rollNo);
            if (subject == null) ps.setNull(5, java.sql.Types.VARCHAR);
            else ps.setString(5, subject);
            ps.setString(6, role);
            ps.executeUpdate();
        }
    }

    public static void ensureNoticeAttachmentColumns(Connection conn) throws SQLException {
        ensureColumn(conn, "attachment_name", "VARCHAR(255) NULL");
        ensureColumn(conn, "attachment_data", "MEDIUMTEXT NULL");
    }

    private static void ensureColumn(Connection conn, String tableName, String columnName, String definition)
            throws SQLException {
        try (ResultSet columns = conn.getMetaData().getColumns(conn.getCatalog(), null, tableName, columnName)) {
            if (columns.next()) return;
        }
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("ALTER TABLE " + tableName + " ADD COLUMN " + columnName + " " + definition);
        }
    }

    private static void ensureColumn(Connection conn, String columnName, String definition) throws SQLException {
        try (ResultSet columns = conn.getMetaData().getColumns(conn.getCatalog(), null, "notices", columnName)) {
            if (columns.next()) {
                return;
            }
        }
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("ALTER TABLE notices ADD COLUMN " + columnName + " " + definition);
        }
    }
}