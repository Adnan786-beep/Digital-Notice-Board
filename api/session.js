const { getSession } = require("./_lib/session");
const { sendJson } = require("./_lib/http");

module.exports = function session(req, res) {
  if (req.method !== "GET") {
    res.setHeader("Allow", "GET");
    return sendJson(res, 405, { message: "Method not allowed." });
  }
  try {
    const user = getSession(req);
    if (!user) return sendJson(res, 401, { message: "Please sign in to continue." });
    return sendJson(res, 200, { user });
  } catch (error) {
    console.error("Session validation failed.", error);
    return sendJson(res, 503, {
      message: "Unable to connect to the authentication service right now. Please try again in a moment."
    });
  }
};
