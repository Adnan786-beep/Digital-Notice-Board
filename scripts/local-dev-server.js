const fs = require("node:fs/promises");
const http = require("node:http");
const path = require("node:path");

const publicDirectory = path.resolve(__dirname, "..", "public");
const host = "127.0.0.1";
const port = Number(process.env.PORT || "3000");
const maxRequestBytes = 64 * 1024;
const apiRoutes = new Map([
  ["/api/login", require("../api/login")],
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
