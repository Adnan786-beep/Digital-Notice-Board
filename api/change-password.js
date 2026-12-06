const { getPool } = require("./_lib/database");
const { readJson, sendJson } = require("./_lib/http");
const { getSession } = require("./_lib/session");

const SERVICE_UNAVAILABLE = "Unable to connect to the authentication service right now. Please try again in a moment.";
const CURRENT_PASSWORD_INVALID = "Your current password is incorrect. Please try again.";
const GNIMS_EMAIL = /^[^@\s]+@gnims\.com$/i;

module.exports = async function changePassword(req, res) {
  if (req.method !== "POST") {
    res.setHeader("Allow", "POST");
    return sendJson(res, 405, { message: "Method not allowed." });
  }

  let session;
  try {
    session = getSession(req);
  } catch (error) {
    console.error("Password update session validation failed.", error);
    return sendJson(res, 503, { message: SERVICE_UNAVAILABLE });
  }
  if (!session) return sendJson(res, 401, { message: "Your session has expired. Please sign in again." });
  if (!GNIMS_EMAIL.test(session.username)) {
    return sendJson(res, 403, { message: "Password changes are available only for official GNIMS accounts." });
  }

  let input;
  try {
    input = readJson(req);
  } catch {
    return sendJson(res, 400, { message: "Please check the password fields and try again." });
  }
  const currentPassword = typeof input.currentPassword === "string" ? input.currentPassword : "";
  const newPassword = typeof input.newPassword === "string" ? input.newPassword : "";
  const confirmNewPassword = typeof input.confirmNewPassword === "string" ? input.confirmNewPassword : "";

  if (!currentPassword || !newPassword || !confirmNewPassword) {
    return sendJson(res, 400, { message: "Please complete all password fields." });
  }

  try {
    const pool = getPool();
    const [rows] = await pool.execute(
      "SELECT password FROM users WHERE LOWER(username) = ? LIMIT 1",
      [session.username.toLowerCase()]
    );
    const currentRecord = rows[0];
    if (!currentRecord || currentRecord.password !== currentPassword) {
      return sendJson(res, 400, { message: CURRENT_PASSWORD_INVALID });
    }
    if (newPassword.length < 6) {
      return sendJson(res, 400, { message: "Your new password must be at least 6 characters long." });
    }
    if (newPassword === currentPassword) {
      return sendJson(res, 400, { message: "Your new password must be different from your current password." });
    }
    if (newPassword !== confirmNewPassword) {
      return sendJson(res, 400, { message: "The new password and confirmation do not match." });
    }

    const [result] = await pool.execute(
      "UPDATE users SET password = ? WHERE LOWER(username) = ? AND password = ?",
      [newPassword, session.username.toLowerCase(), currentPassword]
    );
    if (result.affectedRows !== 1) {
      return sendJson(res, 400, { message: CURRENT_PASSWORD_INVALID });
    }
    return sendJson(res, 200, { message: "Password updated successfully." });
  } catch (error) {
    console.error("Password update request failed.", error);
    return sendJson(res, 503, { message: SERVICE_UNAVAILABLE });
  }
};
