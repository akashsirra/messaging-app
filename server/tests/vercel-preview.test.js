import test from "node:test";
import assert from "node:assert/strict";
import { once } from "node:events";
import express from "express";
import { createVercelPreview } from "../vercel-preview.js";
import { previewDatabaseUrl } from "../preview-config.js";

const preview = {
  VERCEL: "1",
  VERCEL_ENV: "preview",
  DAMN_PREVIEW_DATABASE_URL: "postgresql://fixture:fixture@db.example.test/damn_preview?sslmode=verify-full",
  JWT_SECRET: "fixture-signing-key-for-test-run-only",
  ENABLE_LEGACY_FEATURES: "true",
  ALLOW_REGISTRATION: "true",
};

async function visit(app, run) {
  const server = app.listen(0, "127.0.0.1");
  await once(server, "listening");
  try {
    await run((path, options) => fetch(`http://127.0.0.1:${server.address().port}${path}`, options));
  } finally {
    await new Promise((resolve, reject) => server.close(error => error ? reject(error) : resolve()));
  }
}

test("preview configuration requires its dedicated URL and strict TLS", () => {
  assert.equal(previewDatabaseUrl({ ...preview, VERCEL_ENV: "production" }), null);
  assert.equal(previewDatabaseUrl({ ...preview, DAMN_PREVIEW_DATABASE_URL: undefined, DATABASE_URL: preview.DAMN_PREVIEW_DATABASE_URL }), null);
  assert.equal(previewDatabaseUrl({ ...preview, DAMN_PREVIEW_DATABASE_URL: preview.DAMN_PREVIEW_DATABASE_URL.replace("verify-full", "require") }), null);
  const safe = new URL(previewDatabaseUrl({
    ...preview,
    DAMN_PREVIEW_DATABASE_URL: preview.DAMN_PREVIEW_DATABASE_URL + "&ssl=false&uselibpqcompat=true",
  }));
  assert.equal(safe.hostname, "db.example.test");
  assert.equal(safe.searchParams.size, 0);
});

test("the Neon Marketplace pooled URL is upgraded without accepting other require-mode hosts", () => {
  const uri = "postgresql://fixture:fixture@ep-demo-pooler.us-east-2.aws.neon.tech/damn_preview?sslmode=require&channel_binding=require";
  const resolve = value => previewDatabaseUrl({ ...preview, DAMN_PREVIEW_DATABASE_URL: value });
  const safe = new URL(resolve(uri));
  assert.equal(safe.hostname, "ep-demo-pooler.us-east-2.aws.neon.tech");
  assert.equal(safe.searchParams.size, 0);
  assert.equal(new URL(resolve(uri.replace("-pooler.", "-pooler.c-2."))).hostname, "ep-demo-pooler.c-2.us-east-2.aws.neon.tech");
  assert.equal(resolve(uri.replace("-pooler.", "-pooler.extra.")), null);
  assert.equal(resolve(uri.replace(".neon.tech", ".neon.tech.example.test")), null);
  assert.equal(resolve(uri.replace("-pooler.", ".")), null);
  assert.equal(resolve(uri.replace(".neon.tech", ".neon.tech:6432")), null);
  assert.equal(resolve(uri.replace("sslmode=require", "sslmode=disable")), null);
  assert.equal(resolve(uri + "&sslmode=verify-full"), null);
  assert.equal(resolve(uri.replace("channel_binding=require", "channel_binding=disable")), null);
});

test("the staged adapter is inert on production or missing configuration", async () => {
  let loads = 0;
  const loadApi = async () => { loads++; throw new Error("Must not initialize"); };
  await visit(createVercelPreview(express, { env: { ...preview, VERCEL_ENV: "production" }, loadApi }), async call => {
    assert.equal((await call("/health")).status, 404);
    assert.equal((await call("/api/auth/login", { method: "POST" })).status, 404);
  });
  await visit(createVercelPreview(express, { env: { ...preview, JWT_SECRET: "" }, loadApi }), async call => {
    assert.equal((await call("/health")).status, 503);
  });
  assert.equal(loads, 0);
});

test("the staged adapter offers only health and native routes with one initialization", async () => {
  let loads = 0;
  const auth = express.Router();
  auth.post("/login", (req, res) => res.json({ name: req.body.username }));
  auth.get("/users", (_req, res) => res.json("must not be exposed"));
  const native = express.Router();
  native.get("/contacts", (_req, res) => res.json([]));

  await visit(createVercelPreview(express, { env: preview, loadApi: async () => {
    loads++;
    return { db: { async query(sql) { assert.equal(sql, "SELECT 1"); } }, auth, native };
  } }), async call => {
    assert.equal((await call("/api/auth/register", { method: "POST" })).status, 403);
    assert.equal((await call("/api/auth/users")).status, 404);
    assert.equal((await call("/api/push/vapid-public-key")).status, 404);
    assert.equal((await call("/socket.io")).status, 404);
    assert.equal(loads, 0);

    const health = await call("/health");
    assert.equal(await health.text(), "OK");
    assert.equal(health.headers.get("cache-control"), "no-store");
    const login = await call("/api/auth/login", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ username: "alice" }) });
    assert.equal(login.status, 200);
    assert.deepEqual(await login.json(), { name: "alice" });
    assert.deepEqual(await (await call("/api/native/contacts")).json(), []);
    assert.equal(loads, 1);
  });
});
