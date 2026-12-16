import { previewDatabaseUrl } from "./preview-config.js";

// A bounded per-worker beta safeguard, not a distributed production limit.
function limiter(max) {
  const hits = new Map();
  return (req, res, next) => {
    const now = Date.now();
    const key = req.ip || "unknown";
    let entry = hits.get(key);
    if (!entry || entry.until <= now) {
      if (hits.size >= 1024) {
        for (const [ip, slot] of hits) if (slot.until <= now) hits.delete(ip);
      }
      if (hits.size >= 1024 && !hits.has(key)) {
        return res.status(503).json({ error: "Preview is busy. Try again later." });
      }
      entry = { count: 0, until: now + 60_000 };
      hits.set(key, entry);
    }
    if (++entry.count > max) return res.status(429).json({ error: "Too many requests." });
    next();
  };
}


export function createVercelPreview(express, {
  env = process.env,
  loadApi = async () => {
    const [{ default: db }, { default: auth }, { default: native }] = await Promise.all([
      import("./db.js"), import("./routes/auth.js"), import("./routes/native.js"),
    ]);
    return { db, auth, native };
  },
} = {}) {
  const app = express();
  app.disable("x-powered-by");
  app.use((_req, res, next) => {
    res.set("Cache-Control", "no-store");
    next();
  });

  if (env.VERCEL_ENV !== "preview") {
    app.use((_req, res) => res.status(404).json({ error: "Not found." }));
    return app;
  }
  if (!previewDatabaseUrl(env) || !env.JWT_SECRET || env.JWT_SECRET.length < 32 ||
      /^(replace-this|dev-secret)/i.test(env.JWT_SECRET)) {
    app.use((_req, res) => res.status(503).json({ error: "Preview is not configured." }));
    return app;
  }

  // Never mount legacy routes or permit hosted signup, even if other flags are set.
  app.post("/api/auth/register", (_req, res) => {
    res.status(403).json({ error: "Registration is closed for this preview." });
  });
  app.use(express.json({ limit: "32kb" }));

  let initialized;
  function scope(handler) {
    return (req, res, next) => {
      initialized ??= loadApi();
      initialized.then(api => handler(api, req, res, next)).catch(next);
    };
  }
  app.get("/health", scope(async ({ db }, _req, res) => {
    await db.query("SELECT 1");
    res.send("OK");
  }));
  app.post("/api/auth/login", limiter(30), scope(({ auth }, req, res, next) => {
    req.url = "/login";
    auth(req, res, next);
  }));
  app.use("/api/native", limiter(180), scope(({ native }, req, res, next) => native(req, res, next)));
  app.use((_req, res) => res.status(404).json({ error: "Not found." }));
  app.use((error, _req, res, next) => {
    if (res.headersSent) return next(error);
    if (error.status === 413 || error.status === 400) {
      return res.status(error.status).json({ error: error.status === 413 ? "Request too large." : "Invalid request." });
    }
    console.error("DAMN native preview request failed");
    return res.status(503).json({ error: "Preview temporarily unavailable." });
  });
  return app;
}
