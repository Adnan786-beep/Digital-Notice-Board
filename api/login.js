const { getPool } = require("./_lib/database");
const { readJson, sendJson } = require("./_lib/http");
const { createSessionCookie } = require("./_lib/session");

const EMPTY_FIELDS = "Please enter both your GNIMS email address and password to continue.";
const INVALID_EMAIL = "Please sign in using your official @gnims.com email address.";
const INVALID_CREDENTIALS = "Authentication failed. The email address or password you entered is incorrect. Please verify your credentials and try again.";
const ROLE_MISMATCH = "Access denied for the selected portal role. Please select your assigned role from the dropdown and sign in again.";
const SERVICE_UNAVAILABLE = "Unable to connect to the authentication service right now. Please try again in a moment.";
const GNIMS_EMAIL = /^[^@\s]+@gnims\.com$/i;

module.exports = async function login(req, res) {
  if (req.method !== "POST") {
    res.setHeader("Allow", "POST");
    return sendJson(res, 405, { message: "Method not allowed." });
  }

  let input;
  try {
    input = readJson(req);
  } catch {
    return sendJson(res, 400, { message: EMPTY_FIELDS });
  }

  const username = typeof input.username === "string" ? input.username.trim().toLowerCase() : "";
  const password = typeof input.password === "string" ? input.password : "";
  const role = typeof input.role === "string" ? input.role.trim().toUpperCase() : "";

  if (!username || !password) return sendJson(res, 400, { message: EMPTY_FIELDS });
  if (!GNIMS_EMAIL.test(username)) return sendJson(res, 400, { message: INVALID_EMAIL });
  if (!["STUDENT", "PROFESSOR", "COORDINATOR"].includes(role)) {
    return sendJson(res, 400, { message: ROLE_MISMATCH });
  }

  try {
    const [rows] = await getPool().execute(
      "SELECT id, username, password, full_name, role, roll_no, subject FROM users WHERE LOWER(username) = ? LIMIT 1",
      [username]
    );
    const user = rows[0];
    if (!user || user.password !== password) {
      return sendJson(res, 401, { message: INVALID_CREDENTIALS });
    }
    if (user.role !== role) return sendJson(res, 403, { message: ROLE_MISMATCH });

    res.setHeader("Set-Cookie", createSessionCookie(user));
    return sendJson(res, 200, {
      user: {
        username: user.username,
        fullName: user.full_name,
        role: user.role,
        rollNo: user.roll_no,
        subject: user.subject
      }
    });
  } catch (error) {
    console.error("Authentication request failed.", error);
    return sendJson(res, 503, { message: SERVICE_UNAVAILABLE });
  }
};
