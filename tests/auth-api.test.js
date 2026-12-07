const assert = require("node:assert/strict");
const { test } = require("node:test");

process.env.DB_HOST = "mysql.example.aivencloud.com";
process.env.DB_PORT = "26000";
process.env.DB_NAME = "gnims";
process.env.DB_USER = "gnims_user";
process.env.DB_PASSWORD = "test-password";
process.env.SESSION_SECRET = "test-only-secret-with-more-than-thirty-two-characters";
delete process.env.DB_PASS;
delete process.env.DB_SSL;
delete process.env.DB_SSL_CA;

const user = {
  id: 1,
  username: "adnan.nagarwala@gnims.com",
  password: "student123",
  full_name: "Adnan Nagarwala",
  role: "STUDENT",
  roll_no: "26MCA064",
  subject: null
};
const sqlCalls = [];
let poolOptions;
let failLoginQuery = false;
const pool = {
  async execute(sql, params = []) {
    sqlCalls.push({ sql, params });
    if (sql.includes("COUNT(*) AS column_count")) return [[{ column_count: 0 }], []];
    if (sql.includes("SELECT COLUMN_TYPE")) return [[], []];
    if (sql.startsWith("INSERT INTO users")) return [{ affectedRows: 1 }, []];
    if (sql.startsWith("SELECT id, username")) {
      if (failLoginQuery) {
        const error = new Error("test handshake failure");
        error.code = "HANDSHAKE_SSL_ERROR";
        throw error;
      }
      return [[user], []];
    }
    if (sql.startsWith("SELECT password")) return [[{ password: user.password }], []];
    if (sql.startsWith("UPDATE users SET password")) {
      user.password = params[0];
      return [{ affectedRows: 1 }, []];
    }
    return [{ affectedRows: 0 }, []];
  }
};

const mysql = require("mysql2/promise");
mysql.createPool = options => {
  poolOptions = options;
  return pool;
};

const databasePath = require.resolve("../api/_lib/database");
delete require.cache[databasePath];
const database = require(databasePath);
const loginPath = require.resolve("../api/login");
delete require.cache[loginPath];
const login = require(loginPath);
const changePasswordPath = require.resolve("../api/change-password");
delete require.cache[changePasswordPath];
const changePassword = require(changePasswordPath);
const { createSessionCookie } = require("../api/_lib/session");

function createResponse() {
  return {
    headers: {},
    setHeader(name, value) {
      this.headers[name] = value;
    },
    end(body) {
      this.body = JSON.parse(body);
    }
  };
}

test("login initializes Aiven MySQL auth and returns safe DB errors", async () => {
  const success = createResponse();
  await login({
    method: "POST",
    body: { username: user.username, password: "student123", role: "STUDENT" }
  }, success);

  assert.equal(success.statusCode, 200);
  assert.equal(success.body.success, true);
  assert.match(success.headers["Set-Cookie"], /^GNIMS_AUTH_SESSION=/);
  assert.equal(poolOptions.port, 26000);
  assert.equal(poolOptions.password, "test-password");
  assert.deepEqual(poolOptions.ssl, { rejectUnauthorized: false });
  assert.equal(sqlCalls.filter(call => call.sql.startsWith("INSERT INTO users")).length, 5);
  assert.deepEqual(
    sqlCalls.filter(call => call.sql.startsWith("INSERT INTO users")).map(call => call.params[0]),
    [
      "adnan.nagarwala@gnims.com",
      "ifrah.teacher@gnims.com",
      "ifrah.kampoo@gnims.com",
      "mansi@gnims.com",
      "lohita@gnims.com"
    ]
  );

  await database.ensureAuthSchema();
  assert.equal(sqlCalls.filter(call => call.sql.startsWith("INSERT INTO users")).length, 5);

  failLoginQuery = true;
  const originalConsoleError = console.error;
  let diagnostic;
  console.error = (...args) => {
    diagnostic = args;
  };
  const failure = createResponse();
  try {
    await login({
      method: "POST",
      body: { username: user.username, password: "student123", role: "STUDENT" }
    }, failure);
  } finally {
    console.error = originalConsoleError;
  }

  assert.equal(diagnostic[0], "Login API Error:");
  assert.equal(diagnostic[1].code, "HANDSHAKE_SSL_ERROR");
  assert.equal(failure.statusCode, 503);
  assert.equal(failure.headers["Content-Type"], "application/json; charset=utf-8");
  assert.deepEqual(failure.body, {
    success: false,
    code: "DB_ERROR",
    message: "Unable to connect to the authentication service right now. Please try again in a moment."
  });

  failLoginQuery = false;
  const cookie = createSessionCookie(user).split(";")[0];
  const passwordResponse = createResponse();
  await changePassword({
    method: "POST",
    headers: { cookie },
    body: {
      currentPassword: "student123",
      newPassword: "student456",
      confirmNewPassword: "student456"
    }
  }, passwordResponse);
  assert.equal(passwordResponse.statusCode, 200);
  assert.equal(passwordResponse.body.success, true);
  assert.equal(user.password, "student456");
});

test("accepts an empty DB_PASS for passwordless local MySQL", () => {
  const previousDbPass = process.env.DB_PASS;
  const previousDbPassword = process.env.DB_PASSWORD;
  try {
    process.env.DB_PASS = "";
    delete process.env.DB_PASSWORD;
    delete require.cache[databasePath];
    require(databasePath).getPool();
    assert.equal(poolOptions.password, "");
  } finally {
    if (previousDbPass === undefined) delete process.env.DB_PASS;
    else process.env.DB_PASS = previousDbPass;
    if (previousDbPassword === undefined) delete process.env.DB_PASSWORD;
    else process.env.DB_PASSWORD = previousDbPassword;
    delete require.cache[databasePath];
  }
});
