import { Router } from "express";
import db from "../db.js";
import { requireAuth } from "../middleware/auth.js";

const router = Router();
const id = value => /^\d{1,10}$/.test(String(value)) && Number(value) > 0 && Number(value) <= 2147483647 ? Number(value) : null;
const wrap = fn => (req,res,next) => Promise.resolve(fn(req,res,next)).catch(next);
router.use(requireAuth);

// Native preview: bounded, participant-scoped, text-only API.
router.get("/contacts",wrap(async(req,res)=>{
  const r=await db.query("SELECT u.id,u.username FROM contacts c JOIN users u ON u.id=c.contact_id WHERE c.owner_id=$1 ORDER BY u.username LIMIT 200",[req.user.id]);
  res.json(r.rows);
}));
router.post("/contacts",wrap(async(req,res)=>{
  const username=req.body?.username;
  if(typeof username!=="string"||!/^[a-zA-Z0-9_.-]{3,32}$/.test(username))return res.status(400).json({error:"Invalid username."});
  const r=await db.query("SELECT id,username FROM users WHERE username=$1 AND id<>$2",[username,req.user.id]);
  if(!r.rows[0])return res.status(404).json({error:"Contact not found."});
  await db.query("INSERT INTO contacts(owner_id,contact_id) VALUES($1,$2) ON CONFLICT DO NOTHING",[req.user.id,r.rows[0].id]);
  res.json(r.rows[0]);
}));
router.get("/messages/:other",wrap(async(req,res)=>{
  const other=id(req.params.other),me=req.user.id;
  if(!other||other===me)return res.status(400).json({error:"Invalid contact."});
  const r=await db.query(`SELECT id,sender_id,receiver_id,content,created_at FROM
    (SELECT id,sender_id,receiver_id,content,created_at FROM messages
    WHERE ((sender_id=$1 AND receiver_id=$2) OR(sender_id=$2 AND receiver_id=$1))
    AND type='text' AND (expires_at IS NULL OR expires_at>now())
    AND (unlock_at IS NULL OR unlock_at<=now() OR sender_id=$1)
    AND NOT ($1=ANY(deleted_for)) ORDER BY created_at DESC,id DESC LIMIT 200) recent
    ORDER BY created_at,id`,[me,other]);
  res.json(r.rows);
}));
router.post("/messages/:other",wrap(async(req,res)=>{
  const other=id(req.params.other),me=req.user.id,content=req.body?.content;
  if(!other||other===me||typeof content!=="string"||!content.trim()||content.length>4000)
    return res.status(400).json({error:"Invalid message."});
  const conn=await db.connect();
  try{
    await conn.query("BEGIN");
    const target=await conn.query("SELECT id FROM users WHERE id=$1",[other]);
    if(!target.rows.length){await conn.query("ROLLBACK");return res.status(404).json({error:"Contact not found."});}
    const own=await conn.query("SELECT 1 FROM contacts WHERE owner_id=$1 AND contact_id=$2",[me,other]);
    if(!own.rows.length){await conn.query("ROLLBACK");return res.status(403).json({error:"Add this contact first."});}
    const r=await conn.query("INSERT INTO messages(sender_id,receiver_id,type,content) VALUES($1,$2,'text',$3) RETURNING id,sender_id,receiver_id,content,created_at",[me,other,content.trim()]);
    await conn.query("INSERT INTO contacts(owner_id,contact_id) VALUES($1,$2) ON CONFLICT DO NOTHING",[other,me]);
    await conn.query("COMMIT");
    res.status(201).json(r.rows[0]);
  }catch(e){await conn.query("ROLLBACK");throw e;}finally{conn.release();}
}));
export default router;
