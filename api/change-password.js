const { ensureAuthSchema, getPool } = require("./_lib/database");
const { readJson, sendJson } = require("./_lib/http");
const { getSession } = require("./_lib/session");

const SERVICE_UNAVAILABLE = "Unable to connect to the authentication service right now. Please try again in a moment.";
const CURRENT_PASSWORD_INVALID = "Your current password is incorrect. Please try again.";
const GNIMS_EMAIL = /^[^@\s]+@gnims\.com$/i;

module.exports = async function changePassword(req, res) {
  if (req.method !== "POST") {
    res.setHeader("Allow", "POST");
    return sendJson(res, 405, { success: false, code: "METHOD_NOT_ALLOWED", message: "Method not allowed." });
  }

  let session;
  try {
    session = getSession(req);
  } catch (error) {
    console.error("Password update session validation failed.", error);
    return sendJson(res, 503, { success: false, code: "SESSION_ERROR", message: SERVICE_UNAVAILABLE });
  }
  if (!session) {
    return sendJson(res, 401, {
      success: false,
      code: "SESSION_EXPIRED",
      message: "Your session has expired. Please sign in again."
    });
  }
  if (!GNIMS_EMAIL.test(session.username)) {
    return sendJson(res, 403, {
      success: false,
      code: "INVALID_ACCOUNT",
      message: "Password changes are available only for official GNIMS accounts."
    });
  }

  let input;
  try {
    input = readJson(req);
  } catch {
    return sendJson(res, 400, {
      success: false,
      code: "INVALID_JSON",
      message: "Please check the password fields and try again."
    });
  }
  if (!input || typeof input !== "object" || Array.isArray(input)) input = {};
  const currentPassword = typeof input.currentPassword === "string" ? input.currentPassword : "";
  const newPassword = typeof input.newPassword === "string" ? input.newPassword : "";
  const confirmNewPassword = typeof input.confirmNewPassword === "string" ? input.confirmNewPassword : "";

  if (!currentPassword || !newPassword || !confirmNewPassword) {
    return sendJson(res, 400, { success: false, code: "EMPTY_FIELDS", message: "Please complete all password fields." });
  }

  try {
    const pool = getPool();
    await ensureAuthSchema(pool);
    const [rows] = await pool.execute(
      "SELECT password FROM users WHERE LOWER(username) = ? LIMIT 1",
      [session.username.toLowerCase()]
    );
    const currentRecord = rows[0];
    if (!currentRecord || currentRecord.password !== currentPassword) {
      return sendJson(res, 400, { success: false, code: "INVALID_CURRENT_PASSWORD", message: CURRENT_PASSWORD_INVALID });
    }
    if (newPassword.length < 6) {
      return sendJson(res, 400, {
        success: false,
        code: "PASSWORD_TOO_SHORT",
        message: "Your new password must be at least 6 characters long."
      });
    }
    if (newPassword === currentPassword) {
      return sendJson(res, 400, {
        success: false,
        code: "PASSWORD_UNCHANGED",
        message: "Your new password must be different from your current password."
      });
    }
    if (newPassword !== confirmNewPassword) {
      return sendJson(res, 400, {
        success: false,
        code: "PASSWORD_MISMATCH",
        message: "The new password and confirmation do not match."
      });
    }

    const [result] = await pool.execute(
      "UPDATE users SET password = ? WHERE LOWER(username) = ? AND password = ?",
      [newPassword, session.username.toLowerCase(), currentPassword]
    );
    if (result.affectedRows !== 1) {
      return sendJson(res, 400, { success: false, code: "INVALID_CURRENT_PASSWORD", message: CURRENT_PASSWORD_INVALID });
    }
    return sendJson(res, 200, { success: true, message: "Password updated successfully." });
  } catch (error) {
    console.error("Password API Error:", error);
    return sendJson(res, 503, {
      success: false,
      code: "DB_ERROR",
      message: SERVICE_UNAVAILABLE
    });
  }
};
