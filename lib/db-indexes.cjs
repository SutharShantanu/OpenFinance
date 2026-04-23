#!/usr/bin/env node
// @ts-check

/**
 * Database index initialization script.
 * Run with:  npm run db:indexes
 *
 * Safe to re-run — MongoDB createIndex is idempotent.
 */

// CJS require runs synchronously BEFORE any other module load,
// so dotenv.config() fires before mongodb.ts checks MONGODB_URI.
// eslint-disable-next-line @typescript-eslint/no-require-imports
require("dotenv").config({ path: require("path").resolve(__dirname, "../.env") });

const { MongoClient } = require("mongodb");

const uri = process.env.MONGODB_URI;
if (!uri) {
  console.error("❌ MONGODB_URI not found in .env");
  process.exit(1);
}

async function createIndexes() {
  console.log("[DB] Connecting...");
  const client = new MongoClient(uri);
  await client.connect();

  const db = client.db("salary-tracker");
  console.log("[DB] Creating indexes...");

  // Slips
  await db.collection("slips").createIndex(
    { userEmail: 1 },
    { name: "idx_slips_userEmail" }
  );
  await db.collection("slips").createIndex(
    { userEmail: 1, month: -1 },
    { name: "idx_slips_userEmail_month" }
  );

  // Config (unique — one doc per user)
  await db.collection("config").createIndex(
    { userEmail: 1 },
    { name: "idx_config_userEmail", unique: true }
  );

  // Variable payments
  await db.collection("variable_payments").createIndex(
    { userEmail: 1 },
    { name: "idx_variable_payments_userEmail" }
  );
  await db.collection("variable_payments").createIndex(
    { userEmail: 1, expectedDate: 1 },
    { name: "idx_variable_payments_userEmail_expectedDate" }
  );

  await client.close();
  console.log("[DB] ✅ All indexes created successfully.");
}

createIndexes().catch((err) => {
  console.error("[DB] ❌ Failed:", err.message);
  process.exit(1);
});
