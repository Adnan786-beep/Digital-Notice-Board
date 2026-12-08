const crypto = require("node:crypto");
const fs = require("node:fs/promises");
const http = require("node:http");
const path = require("node:path");
const { createSessionCookie } = require("../api/_lib/session");
const { readJson } = require("../api/_lib/http");

const publicDirectory = path.resolve(__dirname, "..", "public");
const host = "127.0.0.1";
const port = Number(process.env.PORT || "3000");
const maxRequestBytes = 64 * 1024;
const demoAccounts = new Map([
  {
    id: 1,
    username: "adnan.nagarwala@gnims.com",
    password: "student123",
    full_name: "Adnan Nagarwala",
    role: "STUDENT",
    roll_no: "26MCA064",
    subject: null
  },
  {
    id: 2,
    username: "ifrah.teacher@gnims.com",
    password: "teacher123",
    full_name: "Prof. Ifrah Kampoo (Advanced Java)",
    role: "PROFESSOR",
    roll_no: null,
    subject: "Advanced Java"
  },
  {
    id: 3,
    username: "mansi@gnims.com",
    password: "teacher123",
    full_name: "Prof. Mansi (SPM)",
    role: "PROFESSOR",
    roll_no: null,
    subject: "Software Project Management (SPM)"
  },
  {
    id: 4,
    username: "lohita@gnims.com",
    password: "teacher123",
    full_name: "Prof. Lohita (Digital Marketing)",
    role: "PROFESSOR",
    roll_no: null,
    subject: "Digital Marketing"
  },
  {
    id: 5,
    username: "ifrah.kampoo@gnims.com",
    password: "admin123",
    full_name: "Prof. Ifrah Kampoo (MCA Coordinator)",
    role: "COORDINATOR",
    roll_no: null,
    subject: "MCA Coordinator"
  }
].map(user => [user.username, user]));

function demoLogin(req, res) {
  if (req.method !== "POST") {
    res.setHeader("Allow", "POST");
    return sendJson(res, 405, { success: false, code: "METHOD_NOT_ALLOWED", message: "Method not allowed." });
  }

  let input = readJson(req);
  if (!input || typeof input !== "object" || Array.isArray(input)) input = {};
  const username = typeof input.username === "string" ? input.username.trim().toLowerCase() : "";
  const password = typeof input.password === "string" ? input.password : "";
  const role = typeof input.role === "string" ? input.role.trim().toUpperCase() : "";
  if (!username || !password) {
    return sendJson(res, 400, {
      success: false,
      code: "EMPTY_FIELDS",
      message: "Please enter both your GNIMS email address and password to continue."
    });
  }

  const user = demoAccounts.get(username);
  if (!user || user.password !== password) {
    return sendJson(res, 401, {
      success: false,
      code: "INVALID_CREDENTIALS",
      message: "Authentication failed. The email address or password you entered is incorrect. Please verify your credentials and try again."
    });
  }
  if (user.role !== role) {
    return sendJson(res, 403, {
      success: false,
      code: "ROLE_MISMATCH",
      message: "Access denied for the selected portal role. Please select your assigned role from the dropdown and sign in again."
    });
  }

  res.setHeader("Set-Cookie", createSessionCookie(user));
  return sendJson(res, 200, {
    success: true,
    user: {
      username: user.username,
      fullName: user.full_name,
      role: user.role,
      rollNo: user.roll_no,
      subject: user.subject
    }
  });
}

const demoMode = process.env.DEMO_MODE === "true";
if (demoMode) {
  if (!process.env.SESSION_SECRET || process.env.SESSION_SECRET.length < 32) {
    process.env.SESSION_SECRET = crypto.randomBytes(32).toString("hex");
  }
  console.warn("Local demo authentication enabled; do not use it for production.");
}

const apiRoutes = new Map([
  ["/api/login", demoMode ? demoLogin : require("../api/login")],
  ["/api/session", require("../api/session")],
  ["/api/logout", require("../api/logout")],
  ["/api/change-password", require("../api/change-password")]
]);
const contentTypes = new Map([
  [".css", "text/css; charset=utf-8"],
  [".html", "text/html; charset=utf-8"],
  [".ico", "image/x-icon"],
  [".js", "text/javascript; charset=utf-8"],
  [".jpg", "image/jpeg"],
  [".png", "image/png"],
  [".svg", "image/svg+xml"],
  [".webp", "image/webp"]
]);

function sendJson(res, status, body) {
  res.statusCode = status;
  res.setHeader("Content-Type", "application/json; charset=utf-8");
  res.setHeader("Cache-Control", "no-store");
  res.end(JSON.stringify(body));
}

async function readRequestBody(req) {
  const chunks = [];
  let size = 0;
  let tooLarge = false;
  for await (const chunk of req) {
    size += chunk.length;
    if (size > maxRequestBytes) {
      tooLarge = true;
    } else {
      chunks.push(chunk);
    }
  }
  if (tooLarge) {
    const error = new Error("Request body is too large.");
    error.statusCode = 413;
    throw error;
  }
  const body = Buffer.concat(chunks).toString("utf8");
  req.body = body || {};
}

async function serveStatic(pathname, req, res) {
  let decodedPath;
  try {
    decodedPath = decodeURIComponent(pathname);
  } catch {
    res.statusCode = 400;
    res.end("Bad request");
    return;
  }

  const relativePath = decodedPath === "/" ? "index.html" : decodedPath.replace(/^[/\\]+/, "");
  const filePath = path.resolve(publicDirectory, relativePath);
  const relativeFilePath = path.relative(publicDirectory, filePath);
  if (relativeFilePath.startsWith("..") || path.isAbsolute(relativeFilePath)) {
    res.statusCode = 404;
    res.end("Not found");
    return;
  }

  try {
    const file = await fs.readFile(filePath);
    res.statusCode = 200;
    res.setHeader("Content-Type", contentTypes.get(path.extname(filePath).toLowerCase()) || "application/octet-stream");
    res.setHeader("Cache-Control", "no-store");
    res.setHeader("Content-Length", file.length);
    res.end(req.method === "HEAD" ? undefined : file);
  } catch (error) {
    if (error.code !== "ENOENT" && error.code !== "EISDIR") {
      throw error;
    }
    res.statusCode = 404;
    res.end("Not found");
  }
}

const server = http.createServer(async (req, res) => {
  const requestUrl = new URL(req.url, `http://${host}:${port}`);
  const handler = apiRoutes.get(requestUrl.pathname);
  if (handler) {
    try {
      if (req.method === "POST") {
        await readRequestBody(req);
      } else {
        req.body = {};
      }
      await handler(req, res);
    } catch (error) {
      if (error.statusCode === 413) {
        sendJson(res, 413, { message: error.message });
      } else {
        console.error("Local API request failed.", error);
        sendJson(res, 500, { message: "The local API request failed." });
      }
    }
    return;
  }
  if (requestUrl.pathname.startsWith("/api/")) {
    sendJson(res, 404, { message: "API route not found." });
    return;
  }
  if (req.method !== "GET" && req.method !== "HEAD") {
    res.setHeader("Allow", "GET, HEAD");
    res.statusCode = 405;
    res.end("Method not allowed");
    return;
  }
  try {
    await serveStatic(requestUrl.pathname, req, res);
  } catch (error) {
    console.error("Local static file request failed.", error);
    res.statusCode = 500;
    res.end("Unable to serve this file.");
  }
});

server.listen(port, host, () => {
  console.log(`Digital Notice Board running at http://${host}:${port}`);
});
