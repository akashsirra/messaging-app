# Native messaging smoke test

The PR workflow uses one standard Ubuntu job on the public repository. A
runner-local PostgreSQL container and the standalone Node API keep the test
fully separate from Vercel, Neon, and production. The app and synthetic peer
connect through emulator loopback with ADB reverse. No deployment, cloud
credentials, or paid runners are involved.

The test logs in through the Android Compose UI, adds a second synthetic
account, sends a message, verifies delivery through the second account and
waits for its reply in the app. It does not certify physical Android devices,
UI smoothness, background delivery, or a production release. A physical test
still needs a separate reachable backend, not a Vercel bypass token.
