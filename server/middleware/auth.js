import jwt from "jsonwebtoken";
const JWT_SECRET = process.env.JWT_SECRET;
if (!JWT_SECRET || JWT_SECRET.length < 32 || /^(replace-this|dev-secret)/i.test(JWT_SECRET)) {
  throw new Error("Set a unique random JWT_SECRET of at least 32 characters.");
}
export function verifyToken(token) {
  const user = jwt.verify(token, JWT_SECRET, { algorithms: ["HS256"] });
  if (!Number.isSafeInteger(user.id) || user.id <= 0 || typeof user.username !== "string")
    throw new Error("Invalid identity");
  return user;
}
export function requireAuth(req, res, next) {
  const match = /^Bearer ([^\s]+)$/.exec(req.headers.authorization || "");
  if (!match) return res.status(401).json({ error: "Authentication required." });
  try { req.user = verifyToken(match[1]); next(); }
  catch { res.status(401).json({ error: "Invalid or expired token." }); }
}
export { JWT_SECRET };
