const mysql = require("mysql2/promise");

let pool;

function getPool() {
  if (pool) return pool;

  const required = ["DB_HOST", "DB_NAME", "DB_USER", "DB_PASS"];
  const missing = required.filter(name => !process.env[name]);
  if (missing.length) {
    throw new Error(`Missing database configuration: ${missing.join(", ")}`);
  }

  const port = Number(process.env.DB_PORT || "3306");
  if (!Number.isInteger(port) || port < 1 || port > 65535) {
    throw new Error("DB_PORT is invalid.");
  }

  const options = {
    host: process.env.DB_HOST,
    port,
    database: process.env.DB_NAME,
    user: process.env.DB_USER,
    password: process.env.DB_PASS,
    waitForConnections: true,
    connectionLimit: 3,
    connectTimeout: 8000,
    enableKeepAlive: true
  };

  if (process.env.DB_SSL === "false") {
    options.ssl = undefined;
  } else if (process.env.DB_SSL_CA) {
    options.ssl = { ca: process.env.DB_SSL_CA, rejectUnauthorized: true };
  } else {
    options.ssl = { rejectUnauthorized: true };
  }

  pool = mysql.createPool(options);
  return pool;
}

module.exports = { getPool };
