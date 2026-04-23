/**
 * Database index initialization script.
 * Run with:
 *   npx tsx --env-file=.env lib/db-indexes.ts
 *
 * Creates performance indexes on frequently-queried fields.
 * Safe to re-run — MongoDB createIndex is idempotent.
 */

import { loadEnvConfig } from "@next/env";
const projectDir = process.cwd();
loadEnvConfig(projectDir);

async function createIndexes() {
  console.log("[DB] Creating indexes...");

  const { default: clientPromise } = await import("./mongodb");
  const client = await clientPromise;
  const db = client.db("salary-tracker");

  // Slips: queried by userEmail, sorted by month
  await db.collection("slips").createIndex(
    { userEmail: 1 },
    { name: "idx_slips_userEmail" }
  );
  await db.collection("slips").createIndex(
    { userEmail: 1, month: -1 },
    { name: "idx_slips_userEmail_month" }
  );

  // Config: one document per user (unique)
  await db.collection("config").createIndex(
    { userEmail: 1 },
    { name: "idx_config_userEmail", unique: true }
  );

  // Variable payments: queried by userEmail, sorted by expectedDate
  await db.collection("variable_payments").createIndex(
    { userEmail: 1 },
    { name: "idx_variable_payments_userEmail" }
  );
  await db.collection("variable_payments").createIndex(
    { userEmail: 1, expectedDate: 1 },
    { name: "idx_variable_payments_userEmail_expectedDate" }
  );

  console.log("[DB] ✅ Indexes created successfully.");
}

createIndexes()
  .catch((err) => {
    console.error("[DB] ❌ Index creation failed:", err);
    process.exit(1);
  })
  .finally(() => process.exit(0));
