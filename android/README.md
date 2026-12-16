# DAMN native Android 0.1 preview

Native Kotlin and Jetpack Compose. No WebView. Install the debug APK from a successful GitHub Actions run. This is a development candidate, not a production release.

The app connects only to a user-entered HTTPS origin or a same-phone HTTP loopback preview server (default http://127.0.0.1:4000). It does not connect automatically to the current public web deployment. Do not enter real passwords or sensitive messages into a preview environment. Sessions live in memory; app recreation requires sign-in. No local message history cache yet. Android screenshot protection is enabled.

Features: register/login, add contact by exact username, contact list, send/read text, foreground refresh every 3 seconds in a conversation. This is polling, not real-time Socket.IO. Only the latest 200 visible text messages are loaded. No notifications, media, voice/video, or E2EE. Existing web client source is unchanged. Legacy server handlers are disabled by default on this branch for safety; do not deploy this branch over the existing web backend. A separate hardened realtime implementation will be needed.

## Separate test backend

Use a disposable PostgreSQL database, not production. From server/ install dependencies with npm ci, set DATABASE_URL to the test database, set JWT_SECRET to a unique 32+ character random secret (generate with node:crypto), set HOST=127.0.0.1 and ENABLE_LEGACY_FEATURES=false, then run node index.js. If using an external database requiring TLS, configure DATABASE_SSL=true and a trusted CA. For an internet-accessible preview, use a separate server with HTTPS, not the production backend, and review the security limitations before exposing it. Do not enable legacy mode on a public server.

## Testing

Build with Gradle 8.13, JDK17, Android SDK 36:
```sh
cd android
gradle :app:assembleDebug :app:lintDebug --no-daemon
```

After CI passes, install app-debug.apk. Verify sign-in and registration against the disposable test backend, create two accounts, add the other user's exact username, send messages both directions and confirm the conversation refreshes. Verify bad login, invalid server, offline error and sign-out. Verify that cleartext external URLs are rejected. No signing credentials are included; a debug signer may differ across builds.
