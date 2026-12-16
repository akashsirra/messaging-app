import db from "../db.js";
import { verifyToken } from "../middleware/auth.js";
import webpush from "../push.js";

const onlineUsers = new Map();
const presenceState = new Map();

async function sendPushToUser(userId, payload) {
  const result = await db.query(
    "SELECT * FROM push_subscriptions WHERE user_id = $1",
    [userId]
  );
  const subs = result.rows;
  if (subs.length === 0) return;

  const body = JSON.stringify(payload);

  await Promise.all(
    subs.map(async (sub) => {
      try {
        await webpush.sendNotification(
          { endpoint: sub.endpoint, keys: sub.keys },
          body
        );
      } catch (err) {
        if (err.statusCode === 404 || err.statusCode === 410) {
          await db.query("DELETE FROM push_subscriptions WHERE endpoint = $1", [
            sub.endpoint,
          ]);
        } else {
          console.error("Push send failed:", err.message);
        }
      }
    })
  );
}

export function setupChatSocket(io) {
  io.use((socket, next) => {
    const token = socket.handshake.auth?.token;
    if (!token) return next(new Error("No token"));
    try {
      socket.user = verifyToken(token);
      next();
    } catch {
      next(new Error("Invalid token"));
    }
  });

  io.on("connection", (socket) => {
    const userId = socket.user.id;
    onlineUsers.set(userId, socket.id);
    presenceState.set(userId, { focused: true, openWith: null });
    io.emit("presence:update", Array.from(onlineUsers.keys()));

    // Stamp last_active the moment someone connects, so even a brief
    // visit updates their activity trail.
    db.query("UPDATE users SET last_active = now() WHERE id = $1", [userId]).catch(
      (err) => console.error("Failed to update last_active on connect:", err.message)
    );

    socket.on("presence:focus", ({ focused, openWith }) => {
      presenceState.set(userId, { focused: !!focused, openWith: openWith ?? null });
      if (focused) {
        db.query("UPDATE users SET last_active = now() WHERE id = $1", [userId]).catch(
          (err) => console.error("Failed to update last_active on focus:", err.message)
        );
      }
    });

    socket.on("message:send", async ({ receiverId, type, content, burnAfter, unlockAt, replyTo }) => {
      const expiresAt =
        typeof burnAfter === "number" && burnAfter > 0
          ? new Date(Date.now() + burnAfter).toISOString()
          : null;

      const unlockAtValue =
        typeof unlockAt === "string" && !isNaN(Date.parse(unlockAt))
          ? unlockAt
          : null;

      const insertResult = await db.query(
        `INSERT INTO messages (sender_id, receiver_id, type, content, expires_at, unlock_at, reply_to)
         VALUES ($1, $2, $3, $4, $5, $6, $7)
         RETURNING *`,
        [userId, receiverId, type || "text", content, expiresAt, unlockAtValue, replyTo || null]
      );
      const message = insertResult.rows[0];

      db.query("UPDATE users SET last_active = now() WHERE id = $1", [userId]).catch(
        (err) => console.error("Failed to update last_active on send:", err.message)
      );

      const existingContact = await db.query(
        "SELECT 1 FROM contacts WHERE owner_id = $1 AND contact_id = $2",
        [receiverId, userId]
      );
      const receiverAlreadyHasSender = existingContact.rows.length > 0;
      if (!receiverAlreadyHasSender) {
        await db.query(
          "INSERT INTO contacts (owner_id, contact_id) VALUES ($1, $2) ON CONFLICT DO NOTHING",
          [receiverId, userId]
        );
      }

      const receiverSocketId = onlineUsers.get(receiverId);
      const isLocked = unlockAtValue && new Date(unlockAtValue) > new Date();

      if (receiverSocketId) {
        if (!isLocked) {
          io.to(receiverSocketId).emit("message:new", message);
        } else {
          io.to(receiverSocketId).emit("capsule:incoming", {
            id: message.id,
            senderId: userId,
            unlockAt: unlockAtValue,
          });
        }

        if (!receiverAlreadyHasSender) {
          const senderResult = await db.query(
            "SELECT username FROM users WHERE id = $1",
            [userId]
          );
          io.to(receiverSocketId).emit("contact:added", {
            id: userId,
            username: senderResult.rows[0]?.username,
          });
        }
      }

      socket.emit("message:new", message);

      const receiverPresence = presenceState.get(receiverId);
      const alreadySeeing =
        receiverSocketId &&
        receiverPresence?.focused &&
        receiverPresence?.openWith === userId;

      if (!alreadySeeing) {
        const senderResult = await db.query(
          "SELECT username FROM users WHERE id = $1",
          [userId]
        );
        const sender = senderResult.rows[0];
        sendPushToUser(receiverId, {
          title: sender?.username || "New message",
          body: isLocked
            ? "Sent you a Time Capsule 🔒"
            : type === "text"
            ? content
            : "Sent you something",
          senderId: userId,
          senderName: sender?.username,
        }).catch((err) => console.error("Push error:", err));
      }
    });

    socket.on("message:edit", async ({ messageId, newContent }) => {
      const result = await db.query(
        `UPDATE messages SET content = $1, edited = true
         WHERE id = $2 AND sender_id = $3 AND (expires_at IS NULL OR expires_at > now())
         RETURNING *`,
        [newContent, messageId, userId]
      );
      const updated = result.rows[0];
      if (!updated) return;

      socket.emit("message:edited", updated);
      const receiverSocketId = onlineUsers.get(updated.receiver_id);
      if (receiverSocketId && (!updated.unlock_at || new Date(updated.unlock_at) <= new Date())) {
        io.to(receiverSocketId).emit("message:edited", updated);
      }
    });

    socket.on("message:unsend", async ({ messageId }) => {
      const result = await db.query(
        `SELECT * FROM messages WHERE id = $1 AND sender_id = $2`,
        [messageId, userId]
      );
      const message = result.rows[0];
      if (!message) return;

      await db.query("DELETE FROM messages WHERE id = $1", [messageId]);

      socket.emit("message:unsent", { id: messageId });
      const receiverSocketId = onlineUsers.get(message.receiver_id);
      if (receiverSocketId) {
        io.to(receiverSocketId).emit("message:unsent", { id: messageId });
      }
    });

    socket.on("message:delete-for-me", async ({ messageId }) => {
      await db.query(
        `UPDATE messages SET deleted_for = array_append(deleted_for, $1)
         WHERE id = $2 AND (sender_id=$1 OR receiver_id=$1) AND NOT ($1 = ANY(deleted_for))`,
        [userId, messageId]
      );
      socket.emit("message:unsent", { id: messageId });
    });

    socket.on("message:react", async ({ messageId, emoji }) => {
      const msgResult = await db.query(
        `SELECT * FROM messages WHERE id = $1 AND (sender_id = $2 OR receiver_id = $2)`,
        [messageId, userId]
      );
      const message = msgResult.rows[0];
      if (!message || (message.unlock_at && new Date(message.unlock_at)>new Date()) || (message.expires_at && new Date(message.expires_at)<=new Date())) return;

      const currentReactions = message.reactions || {};
      const updatedReactions = { ...currentReactions };
      if (updatedReactions[userId] === emoji) {
        delete updatedReactions[userId];
      } else {
        updatedReactions[userId] = emoji;
      }

      const result = await db.query(
        `UPDATE messages SET reactions = $1 WHERE id = $2 RETURNING *`,
        [JSON.stringify(updatedReactions), messageId]
      );
      const updated = result.rows[0];

      const otherUserId = message.sender_id === userId ? message.receiver_id : message.sender_id;
      socket.emit("message:reacted", updated);
      const otherSocketId = onlineUsers.get(otherUserId);
      if (otherSocketId) {
        io.to(otherSocketId).emit("message:reacted", updated);
      }
    });

    socket.on("message:seen", async ({ otherUserId }) => {
      await db.query(
        `UPDATE messages SET seen = true
         WHERE sender_id = $1 AND receiver_id = $2 AND seen = false`,
        [otherUserId, userId]
      );

      const otherSocketId = onlineUsers.get(otherUserId);
      if (otherSocketId) {
        io.to(otherSocketId).emit("message:seen", { byUserId: userId });
      }
    });

    socket.on("typing:start", ({ receiverId }) => {
      const receiverSocketId = onlineUsers.get(receiverId);
      if (receiverSocketId) {
        io.to(receiverSocketId).emit("typing:start", { from: userId });
      }
    });

    socket.on("typing:stop", ({ receiverId }) => {
      const receiverSocketId = onlineUsers.get(receiverId);
      if (receiverSocketId) {
        io.to(receiverSocketId).emit("typing:stop", { from: userId });
      }
    });

  socket.on("call:offer", async ({ receiverId, offer }) => {
    const receiverSocketId = onlineUsers.get(receiverId);
    if (receiverSocketId) {
      io.to(receiverSocketId).emit("call:offer", { from: userId, offer });
    }
    const callerResult = await db.query(
      "SELECT username FROM users WHERE id = $1",
      [userId]
    );
    const caller = callerResult.rows[0];
    sendPushToUser(receiverId, {
      type: "call",
      title: caller?.username || "Incoming call",
      body: "is calling you 📞",
      senderId: userId,
      senderName: caller?.username,
    }).catch((err) => console.error("Call push error:", err));
  });

    socket.on("call:answer", ({ receiverId, answer }) => {
      const receiverSocketId = onlineUsers.get(receiverId);
      if (receiverSocketId) {
        io.to(receiverSocketId).emit("call:answer", { from: userId, answer });
      }
    });

    socket.on("call:ice-candidate", ({ receiverId, candidate }) => {
      const receiverSocketId = onlineUsers.get(receiverId);
      if (receiverSocketId) {
        io.to(receiverSocketId).emit("call:ice-candidate", { from: userId, candidate });
      }
    });

    socket.on("call:end", ({ receiverId }) => {
      const receiverSocketId = onlineUsers.get(receiverId);
      if (receiverSocketId) {
        io.to(receiverSocketId).emit("call:end", { from: userId });
      }
    });

    socket.on("call:video-toggle", ({ receiverId, videoOn }) => {
      const receiverSocketId = onlineUsers.get(receiverId);
      if (receiverSocketId) {
        io.to(receiverSocketId).emit("call:video-toggle", { from: userId, videoOn });
      }
    });

    socket.on("kiss:send", ({ receiverId }) => {
      const receiverSocketId = onlineUsers.get(receiverId);
      if (receiverSocketId) {
        io.to(receiverSocketId).emit("kiss:received", { from: userId });
      }
      socket.emit("kiss:received", { from: userId });
    });

    socket.on("missyou:send", async ({ receiverId }) => {
      const senderResult = await db.query(
        "SELECT username FROM users WHERE id = $1",
        [userId]
      );
      const sender = senderResult.rows[0];

      const receiverSocketId = onlineUsers.get(receiverId);
      if (receiverSocketId) {
        io.to(receiverSocketId).emit("missyou:received", { from: userId, senderName: sender?.username });
      }

      sendPushToUser(receiverId, {
        title: sender?.username || "Someone",
        body: "misses you 🥺❤️",
        senderId: userId,
        senderName: sender?.username,
      }).catch((err) => console.error("Miss you push error:", err));
    });

    socket.on("chat:delete", async ({ otherUserId }) => {
      await db.query(
        `DELETE FROM messages
         WHERE (sender_id = $1 AND receiver_id = $2) OR (sender_id = $2 AND receiver_id = $1)`,
        [userId, otherUserId]
      );

      const otherSocketId = onlineUsers.get(otherUserId);
      if (otherSocketId) {
        io.to(otherSocketId).emit("chat:deleted", { byUserId: userId });
      }
      socket.emit("chat:deleted", { byUserId: userId });
    });

    socket.on("disconnect", () => {
      if (onlineUsers.get(userId) === socket.id) {
        onlineUsers.delete(userId);
        presenceState.delete(userId);
        io.emit("presence:update", Array.from(onlineUsers.keys()));
        db.query("UPDATE users SET last_active = now() WHERE id = $1", [userId]).catch(
          (err) => console.error("Failed to update last_active on disconnect:", err.message)
        );
      }
    });
  });

  setInterval(async () => {
    const expiredResult = await db.query(
      "SELECT id, sender_id, receiver_id FROM messages WHERE expires_at IS NOT NULL AND expires_at <= now()"
    );
    const expired = expiredResult.rows;
    if (expired.length === 0) return;

    const expiredIds = expired.map((m) => m.id);
    await db.query("DELETE FROM messages WHERE id = ANY($1::int[])", [expiredIds]);

    const byUserPair = new Map();
    for (const m of expired) {
      for (const uid of [m.sender_id, m.receiver_id]) {
        if (!byUserPair.has(uid)) byUserPair.set(uid, []);
        byUserPair.get(uid).push(m.id);
      }
    }
    for (const [uid, ids] of byUserPair) {
      const socketId = onlineUsers.get(uid);
      if (socketId) io.to(socketId).emit("message:deleted", { ids });
    }
  }, 15000);

  setInterval(async () => {
    const unlockedResult = await db.query(
      `SELECT * FROM messages
       WHERE unlock_at IS NOT NULL AND unlock_at <= now()`
    );
    const unlocked = unlockedResult.rows;
    if (unlocked.length === 0) return;

    for (const message of unlocked) {
      const receiverSocketId = onlineUsers.get(message.receiver_id);
      if (receiverSocketId) {
        io.to(receiverSocketId).emit("capsule:unlocked", message);
      }
    }
  }, 15000);
}
