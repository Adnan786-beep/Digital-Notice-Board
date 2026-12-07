const mysql = require("mysql2/promise");

let pool;
let authSchemaPromise;

function getPool() {
  if (pool) return pool;

  const config = {
    host: process.env.DB_HOST && process.env.DB_HOST.trim(),
    database: process.env.DB_NAME && process.env.DB_NAME.trim(),
    user: process.env.DB_USER && process.env.DB_USER.trim(),
    password: process.env.DB_PASS ?? process.env.DB_PASSWORD,
    port: Number(process.env.DB_PORT || "3306")
  };
  const missing = ["host", "database", "user"].filter(name => !config[name]);
  if (config.password === undefined) missing.push("password");
  if (missing.length) {
    const envNames = missing.map(name => ({
      host: "DB_HOST",
      database: "DB_NAME",
      user: "DB_USER",
      password: "DB_PASS or DB_PASSWORD"
    })[name]);
    throw new Error(`Missing database configuration: ${envNames.join(", ")}`);
  }
  if (!Number.isInteger(config.port) || config.port < 1 || config.port > 65535) {
    throw new Error("DB_PORT is invalid.");
  }

  const options = {
    host: config.host,
    port: config.port,
    database: config.database,
    user: config.user,
    password: config.password,
    waitForConnections: true,
    connectionLimit: 3,
    connectTimeout: 8000,
    enableKeepAlive: true
  };

  if (process.env.DB_SSL !== "false") {
    const ca = process.env.DB_SSL_CA && process.env.DB_SSL_CA.replace(/\\n/g, "\n");
    options.ssl = ca
      ? { ca, rejectUnauthorized: true }
      : { rejectUnauthorized: false };
  }

  pool = mysql.createPool(options);
  return pool;
}

async function ensureAuthSchema(database = getPool()) {
  if (!authSchemaPromise) {
    authSchemaPromise = initializeAuthSchema(database).catch(error => {
      authSchemaPromise = null;
      throw error;
    });
  }
  return authSchemaPromise;
}

async function initializeAuthSchema(database) {
  await database.execute(`
    CREATE TABLE IF NOT EXISTS users (
      id INT AUTO_INCREMENT PRIMARY KEY,
      username VARCHAR(100) UNIQUE NOT NULL,
      password VARCHAR(255) NOT NULL,
      full_name VARCHAR(150) NOT NULL,
      roll_no VARCHAR(30) NULL,
      subject VARCHAR(100) NULL,
      role ENUM('STUDENT', 'PROFESSOR', 'COORDINATOR') NOT NULL
    ) ENGINE=InnoDB
  `);
  await ensureColumn(database, "roll_no", "VARCHAR(30) NULL");
  await ensureColumn(database, "subject", "VARCHAR(100) NULL");
  await ensureRoleColumn(database);

  const seedAccounts = [
    ["adnan.nagarwala@gnims.com", "student123", "Adnan Nagarwala", "26MCA064", null, "STUDENT"],
    ["ifrah.teacher@gnims.com", "teacher123", "Prof. Ifrah Kampoo (Advanced Java)", null, "Advanced Java", "PROFESSOR"],
    ["ifrah.kampoo@gnims.com", "admin123", "Prof. Ifrah Kampoo (MCA Coordinator)", null, "MCA Coordinator", "COORDINATOR"],
    ["mansi@gnims.com", "teacher123", "Prof. Mansi (SPM)", null, "Software Project Management (SPM)", "PROFESSOR"],
    ["lohita@gnims.com", "teacher123", "Prof. Lohita (Digital Marketing)", null, "Digital Marketing", "PROFESSOR"]
  ];

  for (const account of seedAccounts) {
    await database.execute(
      "INSERT INTO users (username, password, full_name, roll_no, subject, role) VALUES (?, ?, ?, ?, ?, ?) "
        + "ON DUPLICATE KEY UPDATE full_name = VALUES(full_name), roll_no = VALUES(roll_no), "
        + "subject = VALUES(subject), role = VALUES(role)",
      account
    );
  }
}

async function ensureColumn(database, columnName, definition) {
  const [rows] = await database.execute(
    "SELECT COUNT(*) AS column_count FROM information_schema.COLUMNS "
      + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'users' AND COLUMN_NAME = ?",
    [columnName]
  );
  if (Number(rows[0].column_count) > 0) return;
  await addColumn(database, columnName, definition);
}

async function addColumn(database, columnName, definition) {
  try {
    await database.execute(`ALTER TABLE users ADD COLUMN ${columnName} ${definition}`);
  } catch (error) {
    if (error.code !== "ER_DUP_FIELDNAME") throw error;
  }
}

async function ensureRoleColumn(database) {
  const [rows] = await database.execute(
    "SELECT COLUMN_TYPE FROM information_schema.COLUMNS "
      + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'users' AND COLUMN_NAME = 'role'"
  );
  if (!rows.length) {
    await addColumn(database, "role", "ENUM('STUDENT', 'PROFESSOR', 'COORDINATOR') NOT NULL DEFAULT 'STUDENT'");
    return;
  }
  if (!String(rows[0].COLUMN_TYPE || "").toLowerCase().includes("coordinator")) {
    await database.execute(
      "ALTER TABLE users MODIFY COLUMN role ENUM('STUDENT', 'PROFESSOR', 'COORDINATOR') NOT NULL"
    );
  }
}

module.exports = { ensureAuthSchema, getPool };
