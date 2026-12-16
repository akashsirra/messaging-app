import "dotenv/config";
import express from "express";
import cors from "cors";
import path from "path";
import { fileURLToPath } from "url";
import { createServer } from "http";
import { Server } from "socket.io";

import authRoutes from "./routes/auth.js";
import messageRoutes from "./routes/messages.js";
import uploadRoutes from "./routes/upload.js";
import pushRoutes from "./routes/push.js";
import contactsRoutes from "./routes/contacts.js";
import { setupChatSocket } from "./sockets/chat.js";
import nativeRoutes from "./routes/native.js";

const __dirname = path.dirname(fileURLToPath(import.meta.url));

const app = express();
const httpServer = createServer(app);

const allowedOrigins = process.env.CLIENT_URL
  ? process.env.CLIENT_URL.split(",")
  : ["http://localhost:5173"];

const io = new Server(httpServer, {
  cors: { origin: allowedOrigins },
  pingTimeout: 60000,
  pingInterval: 25000,
});

app.use(cors({ origin: allowedOrigins }));
app.use(express.json({limit:"32kb"}));
// Bounded in-memory limiter for preview; production needs shared limits.
const hits=new Map();
function rateLimit(max,windowMs) {
  return (req,res,next)=>{
    const now=Date.now(),key=max+":"+req.ip;
    if(hits.size>10000){for(const [k,v] of hits)if(v.until<=now)hits.delete(k);}
    let slot=hits.get(key);
    if(!slot||slot.until<=now){
      if(hits.size>=20000)return res.status(503).json({error:"Try again later."});
      slot={count:0,until:now+windowMs};hits.set(key,slot);
    }
    if(++slot.count>max)return res.status(429).json({error:"Too many requests."});
    next();
  };
}
const legacyEnabled=process.env.ENABLE_LEGACY_FEATURES==="true";
app.use("/api/auth",rateLimit(30,60000));
app.use("/api/native",rateLimit(180,60000),nativeRoutes);


app.get("/health", (req, res) => {
  res.status(200).send("OK");
});

app.use("/api/auth", authRoutes);
if (legacyEnabled) {
  app.use("/api/messages", messageRoutes);
  app.use("/api/contacts", contactsRoutes);
  app.use("/api/upload", uploadRoutes);
  app.use("/api/push", pushRoutes);
}

// Serves whatever's in server/uploads/ so the client can load shared images/files directly.
// Legacy media/push/calling are unsafe until separately hardened.
// They are intentionally disabled for the native preview.
if (legacyEnabled) {
  app.use("/uploads", express.static(path.join(__dirname, "uploads")));
  setupChatSocket(io);
} else {
  io.use((socket,next)=>next(new Error("Legacy realtime disabled in native preview")));
}
app.use((err,req,res,next)=>{
  console.error("Request failed",err.code||err.name);
  if(res.headersSent)return next(err);
  res.status(err.status===413?413:err.status===400?400:500).json({error:err.status===413?"Request too large.":"Request failed."});
});

const PORT = process.env.PORT || 4000;
httpServer.listen(PORT, process.env.HOST || "127.0.0.1", () => {
  console.log(`Server running on http://localhost:${PORT}`);
});