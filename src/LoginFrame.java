import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.RoundRectangle2D;
import java.sql.SQLException;

public class LoginFrame extends JFrame {
    private JTextField txtUsername;
    private JPasswordField txtPassword;
    private JComboBox<RoleOption> cmbRole;
    private JLabel lblLoginError;
    private NoticeDAO noticeDAO = new NoticeDAO();

    public LoginFrame() {
        setTitle("GNIMS - Digital Notice Board Login");
        setSize(940, 560);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        setResizable(false);

        JPanel mainContainer = new JPanel(new GridLayout(1, 2));

        // LEFT PANEL: Modern Gradient Branding Showcase
        GradientPanel leftPanel = new GradientPanel(new Color(15, 23, 42), new Color(37, 99, 235));
        leftPanel.setLayout(new BorderLayout());
        leftPanel.setBorder(new EmptyBorder(45, 42, 45, 42));

        JPanel brandTop = new JPanel();
        brandTop.setOpaque(false);
        brandTop.setLayout(new BoxLayout(brandTop, BoxLayout.Y_AXIS));

        JLabel badge = new JLabel("<html>&nbsp;GURU NANAK INSTITUTE OF<br>&nbsp;MANAGEMENT STUDIES&nbsp;</html>");
        badge.setOpaque(true);
        badge.setBackground(new Color(59, 130, 246));
        badge.setForeground(Color.WHITE);
        badge.setFont(new Font("Segoe UI", Font.BOLD, 11));
        badge.setBorder(new EmptyBorder(6, 10, 6, 10));

        JLabel title = new JLabel("<html>Digital Notice<br>Board System</html>");
        title.setForeground(Color.WHITE);
        title.setFont(new Font("Segoe UI", Font.BOLD, 34));
        title.setBorder(new EmptyBorder(20, 0, 12, 0));

        JLabel subtitle = new JLabel("<html>Centralized campus announcements, real-time<br>urgent alerts, and automated notice lifecycle<br>management for students & faculty.</html>");
        subtitle.setForeground(new Color(203, 213, 225));
        subtitle.setFont(new Font("Segoe UI", Font.PLAIN, 14));

        brandTop.add(badge);
        brandTop.add(title);
        brandTop.add(subtitle);

        leftPanel.add(brandTop, BorderLayout.NORTH);

        // RIGHT PANEL: Clean White Login Card
        JPanel rightPanel = new JPanel(new GridBagLayout());
        rightPanel.setBackground(new Color(248, 250, 252));

        RoundedPanel loginCard = new RoundedPanel(20, Color.WHITE);
        loginCard.setLayout(new BoxLayout(loginCard, BoxLayout.Y_AXIS));
        loginCard.setBorder(new EmptyBorder(36, 34, 36, 34));
        loginCard.setPreferredSize(new Dimension(390, 455));

        JLabel welcomeLbl = new JLabel("Welcome Back");
        welcomeLbl.setFont(new Font("Segoe UI", Font.BOLD, 24));
        welcomeLbl.setForeground(new Color(30, 41, 59));
        welcomeLbl.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel subLbl = new JLabel("Sign in using your college-issued credentials");
        subLbl.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        subLbl.setForeground(new Color(100, 116, 139));
        subLbl.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel lblRole = createFieldLabel("Select Portal Role");
        cmbRole = new JComboBox<>(new RoleOption[]{
            new RoleOption("Student (MCA)", "STUDENT"),
            new RoleOption("Teacher / Professor", "PROFESSOR"),
            new RoleOption("MCA Coordinator", "COORDINATOR")
        });
        cmbRole.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        cmbRole.setBackground(Color.WHITE);
        cmbRole.setMaximumSize(new Dimension(340, 38));
        cmbRole.setAlignmentX(Component.LEFT_ALIGNMENT);
        cmbRole.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(203, 213, 225), 1, true),
            new EmptyBorder(4, 8, 4, 8)
        ));

        // Username Input
        JLabel lblUser = createFieldLabel("College Email / Username");
        txtUsername = createStyledTextField();

        // Password Input
        JLabel lblPass = createFieldLabel("Password");
        txtPassword = new JPasswordField();
        styleInputBox(txtPassword);

        lblLoginError = new JLabel();
        lblLoginError.setOpaque(true);
        lblLoginError.setBackground(new Color(255, 241, 242));
        lblLoginError.setForeground(new Color(159, 18, 57));
        lblLoginError.setIcon(UIManager.getIcon("OptionPane.warningIcon"));
        lblLoginError.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(1, 4, 1, 1, new Color(225, 29, 72)),
            new EmptyBorder(7, 9, 7, 9)
        ));
        lblLoginError.setAlignmentX(Component.LEFT_ALIGNMENT);
        lblLoginError.setMaximumSize(new Dimension(340, 64));
        lblLoginError.setVisible(false);
        DocumentListener clearErrorListener = new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { clearLoginError(); }
            @Override public void removeUpdate(DocumentEvent e) { clearLoginError(); }
            @Override public void changedUpdate(DocumentEvent e) { clearLoginError(); }
        };
        txtUsername.getDocument().addDocumentListener(clearErrorListener);
        txtPassword.getDocument().addDocumentListener(clearErrorListener);
        cmbRole.addActionListener(e -> clearLoginError());

        // Enter-Key Login Support
        ActionListener enterSubmit = e -> handleLogin();
        txtUsername.addActionListener(enterSubmit);
        txtPassword.addActionListener(enterSubmit);

        // Sign In Button
        ModernButton btnLogin = new ModernButton("Sign In to Portal", new Color(37, 99, 235), new Color(29, 78, 216));
        btnLogin.setMaximumSize(new Dimension(330, 44));
        btnLogin.setAlignmentX(Component.LEFT_ALIGNMENT);
        btnLogin.addActionListener(enterSubmit);

        loginCard.add(welcomeLbl);
        loginCard.add(Box.createVerticalStrut(4));
        loginCard.add(subLbl);
        loginCard.add(Box.createVerticalStrut(20));
        loginCard.add(lblRole);
        loginCard.add(Box.createVerticalStrut(6));
        loginCard.add(cmbRole);
        loginCard.add(Box.createVerticalStrut(14));
        loginCard.add(lblUser);
        loginCard.add(Box.createVerticalStrut(6));
        loginCard.add(txtUsername);
        loginCard.add(Box.createVerticalStrut(16));
        loginCard.add(lblPass);
        loginCard.add(Box.createVerticalStrut(6));
        loginCard.add(txtPassword);
        loginCard.add(Box.createVerticalStrut(10));
        loginCard.add(lblLoginError);
        loginCard.add(Box.createVerticalStrut(10));
        loginCard.add(btnLogin);

        rightPanel.add(loginCard);

        mainContainer.add(leftPanel);
        mainContainer.add(rightPanel);
        add(mainContainer);
    }

    private void handleLogin() {
        String user = txtUsername.getText().trim();
        String pass = new String(txtPassword.getPassword());
        String role = ((RoleOption) cmbRole.getSelectedItem()).role;

        if (user.isEmpty() || pass.trim().isEmpty()) {
            showLoginError("Please enter both your GNIMS email address and password to continue.");
            return;
        }
        if (!user.matches("(?i)^[^@\\s]+@gnims\\.com$")) {
            showLoginError("Please sign in using your official @gnims.com email address.");
            return;
        }

        try {
            String[] userData = noticeDAO.authenticateUser(user, pass);
            if (userData != null) {
                if (!role.equalsIgnoreCase(userData[1])) {
                    showLoginError("Access denied for the selected portal role. Please select your assigned role from the dropdown and sign in again.");
                    return;
                }
                dispose();
                boolean coordinator = "COORDINATOR".equals(userData[1]);
                new MainDashboard(user, userData[0], !"STUDENT".equals(userData[1]), coordinator, userData[2]).setVisible(true);
            } else {
                showLoginError("Authentication failed. The email address or password you entered is incorrect. Please verify your credentials and try again.");
            }
        } catch (SQLException e) {
            e.printStackTrace();
            showLoginError("Unable to connect to the authentication service right now. Please try again in a moment.");
        }
    }

    private void showLoginError(String message) {
        lblLoginError.setText("<html><div style='width:260px'>" + message + "</div></html>");
        lblLoginError.setVisible(true);
        revalidate();
    }

    private void clearLoginError() {
        if (lblLoginError == null || !lblLoginError.isVisible()) return;
        lblLoginError.setText("");
        lblLoginError.setVisible(false);
        revalidate();
    }

    private static final class RoleOption {
        final String label;
        final String role;

        RoleOption(String label, String role) {
            this.label = label;
            this.role = role;
        }

        @Override
        public String toString() { return label; }
    }

    private JLabel createFieldLabel(String text) {
        JLabel lbl = new JLabel(text);
        lbl.setFont(new Font("Segoe UI", Font.BOLD, 12));
        lbl.setForeground(new Color(51, 65, 85));
        lbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        return lbl;
    }

    private JTextField createStyledTextField() {
        JTextField tf = new JTextField();
        styleInputBox(tf);
        return tf;
    }

    private void styleInputBox(JComponent field) {
        field.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        field.setMaximumSize(new Dimension(340, 38));
        field.setAlignmentX(Component.LEFT_ALIGNMENT);
        field.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(203, 213, 225), 1, true),
            new EmptyBorder(6, 12, 6, 12)
        ));
    }

    public static void main(String[] args) {
        try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception ignored) {}
        SwingUtilities.invokeLater(() -> {
            LoginFrame frame = new LoginFrame();
            frame.setVisible(true);
        });
    }

    static class GradientPanel extends JPanel {
        private Color c1, c2;
        GradientPanel(Color c1, Color c2) { this.c1 = c1; this.c2 = c2; }
        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g2.setPaint(new GradientPaint(0, 0, c1, getWidth(), getHeight(), c2));
            g2.fillRect(0, 0, getWidth(), getHeight());
        }
    }

    static class RoundedPanel extends JPanel {
        private int radius;
        private Color bg;
        private Color borderColor;

        RoundedPanel(int radius, Color bg) {
            this(radius, bg, new Color(226, 232, 240));
        }

        RoundedPanel(int radius, Color bg, Color borderColor) {
            this.radius = radius;
            this.bg = bg;
            this.borderColor = borderColor;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(bg);
            g2.fill(new RoundRectangle2D.Double(0, 0, getWidth() - 1, getHeight() - 1, radius, radius));
            if (borderColor != null) {
                g2.setColor(borderColor);
                g2.draw(new RoundRectangle2D.Double(0, 0, getWidth() - 1, getHeight() - 1, radius, radius));
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    static class ModernButton extends JButton {
        private Color currentBg;

        ModernButton(String text, Color normalBg, Color hoverBg) {
            super(text);
            this.currentBg = normalBg;
            setFont(new Font("Segoe UI", Font.BOLD, 14));
            setForeground(Color.WHITE);
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setCursor(new Cursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { currentBg = hoverBg; repaint(); }
                @Override public void mouseExited(MouseEvent e) { currentBg = normalBg; repaint(); }
            });
        }
        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(currentBg);
            g2.fill(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 12, 12));
            g2.dispose();
            super.paintComponent(g);
        }
    }
}