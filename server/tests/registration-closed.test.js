import test from "node:test";
import assert from "node:assert/strict";

test("closed hosted preview declines new registrations and admits existing accounts", async () => {
  assert.equal(process.env.DAMN_TEST_DATABASE, "1");
  const post = async (path, body) => fetch("http://127.0.0.1:4000/api/auth/" + path, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  const registration = await post("register", { username: "closedpreview", password: "PreviewTest123!" });
  assert.equal(registration.status, 403);
  assert.deepEqual(await registration.json(), { error: "Registration is closed for this preview." });

  const login = await post("login", { username: "alice", password: "PreviewTest123!" });
  assert.equal(login.status, 200);
  const session = await login.json();
  assert.equal(session.user.username, "alice");
  assert.equal(typeof session.token, "string");
});
