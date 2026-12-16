// Runner-only fault fixture. Never included in the application or deployment.
import { createServer, request } from "node:http";

const port = 4000;
const apiPort = 4001;
const address = "127.0.0.1";
let historyUnavailable = false;

function reply(response, status, error) {
  response.writeHead(status, { "Content-Type": "application/json", "Cache-Control": "no-store" });
  response.end(error === undefined ? undefined : JSON.stringify({ error }));
}

createServer((incoming, outgoing) => {
  const pathname = (incoming.url ?? "").split("?", 1)[0];
  if (incoming.method === "POST" && pathname === "/__damn_ci/history/unavailable") {
    historyUnavailable = true;
    return reply(outgoing, 204);
  }
  if (incoming.method === "POST" && pathname === "/__damn_ci/history/ready") {
    historyUnavailable = false;
    return reply(outgoing, 204);
  }
  if (historyUnavailable && incoming.method === "GET" && /^\/api\/native\/messages\/\d+$/.test(pathname)) {
    return reply(outgoing, 503, "Test link interrupted.");
  }

  const upstream = request({
    hostname: address, port: apiPort, path: incoming.url, method: incoming.method, headers: incoming.headers,
  }, response => {
    outgoing.writeHead(response.statusCode, response.headers);
    response.pipe(outgoing);
  });
  upstream.on("error", () => {
    if (outgoing.headersSent) outgoing.destroy();
    else reply(outgoing, 502, "Test backend unavailable.");
  });
  outgoing.on("close", () => upstream.destroy());
  incoming.pipe(upstream);
}).listen(port, address, () => console.log("DAMN test relay ready."));
