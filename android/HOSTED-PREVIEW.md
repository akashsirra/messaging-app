# Isolated hosted Android preview

This is a **closed test environment** for native sign-in, contacts and text
messages, not an upgrade or replacement for the web deployment. The app uses
foreground polling. It does not offer end-to-end encryption, media, calls or
push alerts. Do not enter real credentials or sensitive chat content.

## Zero-cost setup

1. Use a fresh [Neon Free](https://neon.com/docs/introduction/plans) project
   in a nearby compatible region if available. Do not import or point at
   Ash, API Watcher, Supabase Messaging or any live database. This branch
   initializes tables only inside a disposable preview database.
2. Create a separate [Render Free](https://render.com/docs/free) web service
   using this branch and its [Blueprint](https://render.com/docs/blueprint-spec).
   Confirm the service estimate is zero, keep payments disabled, and do not
   create Render PostgreSQL. The free Render database expires after 30 days.
   Paste the new Neon pooled PostgreSQL connection URI into Render's secret
   field for `DATABASE_URL`; do not commit, send, or log it. Keep TLS
   verification enabled and use the provider's `sslmode=verify-full` URI;
   do not add `sslmode=disable` or insecure TLS overrides. Let Render
   generate `JWT_SECRET`; never include it in the Android build.
3. Before exposing the preview to testers, check `https://your-service.onrender.com/health`
   returns OK and that legacy endpoints are unavailable. Render can idle after
   15 minutes and take about a minute to wake; loading `/health` first gives
   the service time to become ready. Don't set up keep-awake traffic.
4. Use synthetic test users. Create them in the disposable database using
   the local API pointed at that database with only a loopback listener and
   `ALLOW_REGISTRATION=true`. Keep registration **off** on the hosted service.
   Do not open hosted sign-ups to the public. Preview rate limits are per
   process and behind proxies can be shared across testers; this is not a
   production abuse control.
5. From the Android directory, build with the public origin only:

   ```sh
   gradle :app:assembleDebug :app:lintDebug --no-daemon \
     -PdamnPreviewOrigin=https://your-service.onrender.com
   ```

   The origin pre-fills the current app without changing its design,
   interactions or manual preview override. An omitted property keeps the
   same-phone loopback default. Do not distribute this test APK as a public
   release.
6. On two Android sessions, verify login, contact and message flow in both
   directions, force-stop/reopen, and retry after a genuine cold start. Verify
   hosted sign-up is closed and browser/legacy endpoints are unchanged.

Manual deploys only. If a smoke test fails, stop the preview and use Render's
rollback or redeploy the last verified preview commit; leave production alone.
If the providers require a payment method, paid tier or additional terms not
yet approved, stop provisioning instead of changing the existing account.
