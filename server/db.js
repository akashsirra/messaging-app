import pg from "pg";
import { previewDatabaseUrl } from "./preview-config.js";

const { Pool } = pg;
const hosted = process.env.VERCEL === "1" || Boolean(process.env.VERCEL_ENV);
const connectionString = hosted ? previewDatabaseUrl() : process.env.DATABASE_URL;
if (!connectionString) throw new Error("An isolated PostgreSQL database is required.");

const pool = new Pool({
  connectionString,
  ssl: hosted || process.env.DATABASE_SSL === "true" ? { rejectUnauthorized: true } : false,
  ...(hosted ? { enableChannelBinding: true, max: 3, connectionTimeoutMillis: 5000, idleTimeoutMillis: 5000 } : {}),
});
pool.on("error", () => console.error("DAMN database idle connection closed"));

// Creates tables on first boot if they don't already exist — no separate
// migration step needed for a project this size.
async function init() {
  const connection = await pool.connect();
  try {
    await connection.query("BEGIN");
    // Serialize initial DDL across simultaneous cold starts on the preview DB.
    await connection.query("SELECT pg_advisory_xact_lock(1145130318)");
    await connection.query(`
      CREATE TABLE IF NOT EXISTS users (
        id SERIAL PRIMARY KEY,
        username TEXT UNIQUE NOT NULL,
        password_hash TEXT NOT NULL,
        last_active TIMESTAMPTZ
      );
    `);

    // In case the table already existed from before this column was added.
    await connection.query(`
      ALTER TABLE users ADD COLUMN IF NOT EXISTS last_active TIMESTAMPTZ;
    `);

    await connection.query(`
      CREATE TABLE IF NOT EXISTS messages (
        id SERIAL PRIMARY KEY,
        sender_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        receiver_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        type TEXT NOT NULL DEFAULT 'text',
        content TEXT NOT NULL,
        created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
        expires_at TIMESTAMPTZ,
        unlock_at TIMESTAMPTZ,
        seen BOOLEAN NOT NULL DEFAULT false
      );
    `);

    await connection.query(`
      ALTER TABLE messages ADD COLUMN IF NOT EXISTS unlock_at TIMESTAMPTZ;
    `);

    await connection.query(`
      ALTER TABLE messages ADD COLUMN IF NOT EXISTS reply_to INTEGER REFERENCES messages(id) ON DELETE SET NULL;
      ALTER TABLE messages ADD COLUMN IF NOT EXISTS edited BOOLEAN NOT NULL DEFAULT false;
      ALTER TABLE messages ADD COLUMN IF NOT EXISTS reactions JSONB NOT NULL DEFAULT '{}'::jsonb;
      ALTER TABLE messages ADD COLUMN IF NOT EXISTS deleted_for INTEGER[] NOT NULL DEFAULT '{}'::integer[];
      CREATE INDEX IF NOT EXISTS messages_pair_created_idx ON messages(sender_id,receiver_id,created_at DESC);
    `);

    await connection.query(`
      CREATE TABLE IF NOT EXISTS push_subscriptions (
        id SERIAL PRIMARY KEY,
        user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        endpoint TEXT UNIQUE NOT NULL,
        keys JSONB NOT NULL
      );
    `);

    await connection.query(`
      CREATE TABLE IF NOT EXISTS contacts (
        owner_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        contact_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        PRIMARY KEY (owner_id, contact_id)
      );
    `);
    await connection.query("COMMIT");
  } catch (error) {
    await connection.query("ROLLBACK");
    throw error;
  } finally {
    connection.release();
  }
}

await init();

export default pool;
