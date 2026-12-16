# Internal Vercel preview (native DAMN only)

Use this route for a small noncommercial engineering smoke test. It is not a
production deployment or a replacement for the existing web app. Keep the
web project's root directory, environment variables and production branch
unchanged. This fallback uses the same native text REST API as the current
Android flow; do not migrate or replace existing live data.

- The separate Express project root is `server/`. The default export in
  `index.js` uses [Vercel's Express adapter](https://vercel.com/docs/frameworks/backend/express).
  There is no socket listener on Vercel. The normal `npm run dev` command
  starts the previous local Express and Socket.IO entry point.
- In the isolated Vercel project's **Preview only** environment, set
  `DAMN_PREVIEW_DATABASE_URL` to a new Neon Free **pooled** PostgreSQL
  connection string and `JWT_SECRET` to a fresh
  strong random value. The provider's `sslmode=require` is accepted only on canonical pooled Neon endpoints; the driver always verifies the server hostname and certificate and enables channel binding. Other explicit connections must use `sslmode=verify-full`. Expose Vercel system environment variables so
  `VERCEL_ENV` is populated. Keep both secrets out of the source, build
  logs, APK and chat. Never scope either variable to production or overwrite
  the existing project's `DATABASE_URL`.
- Vercel's first deploy of a new project can default to Production; never
  assume omission of `--prod` is enough on a fresh project. Verify the target
  is Preview before deploying and keep deployment protection intact. The
  server refuses all requests outside Vercel Preview mode and refuses to
  connect without its dedicated variables.
- Confirm `/health` returns `OK` (requires an actual PostgreSQL query),
  sign-up is closed even if another environment flag enables it, and
  legacy and Socket.IO routes return 404. Use only separate synthetic users.
  Create them using the local standalone API connected to the disposable DB
  over TLS, with a loopback listener and unique test-only credentials.
- Use trusted [deployment-protection verification](https://vercel.com/docs/deployment-protection)
  for authenticated smoke tests. Do not put bypass tokens in the Android
  app, share preview credentials, or disable deployment protection.
  A protected Preview URL won't directly work on a stock APK; test native
  entry points on a device against a controlled dedicated beta host before
  calling the app connected end-to-end. Use the offline Android APK default
  in the meantime.
- The rate limiter is scoped to one function worker; no production claim.
  Stop if a provider requires billing, registration terms not yet approved,
  or production modifications.
