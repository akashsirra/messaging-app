import { Router } from "express";
import bcrypt from "bcryptjs";
import jwt from "jsonwebtoken";
import db from "../db.js";
import { JWT_SECRET, requireAuth } from "../middleware/auth.js";
const router = Router();
const validName = s => typeof s === "string" && /^[a-zA-Z0-9_.-]{3,32}$/.test(s);
const validPassword = s => typeof s === "string" && s.length >= 8 && Buffer.byteLength(s) <= 72;
function session(user, res) {
  res.json({token:jwt.sign({id:user.id,username:user.username},JWT_SECRET,{algorithm:"HS256",expiresIn:"7d"}),user:{id:user.id,username:user.username}});
}
router.post("/register", async (req,res,next)=>{
  if (process.env.ALLOW_REGISTRATION === "false") return res.status(403).json({error:"Registration is closed for this preview."});
  const {username,password}=req.body || {};
  if(!validName(username)||!validPassword(password))return res.status(400).json({error:"Use a 3–32 character username and a password of at least 8 characters (maximum 72 bytes)."});
  try {
    const hash=await bcrypt.hash(password,10);
    const r=await db.query("INSERT INTO users (username,password_hash) VALUES ($1,$2) RETURNING id,username",[username,hash]);
    session(r.rows[0],res);
  }catch(e){if(e.code==="23505")return res.status(409).json({error:"Username already taken."});next(e);}
});
router.post("/login",async(req,res,next)=>{
  const {username,password}=req.body||{};
  if(typeof username!=="string"||username.length>128||typeof password!=="string"||Buffer.byteLength(password)>72)return res.status(400).json({error:"Invalid login."});
  try{
    const r=await db.query("SELECT id,username,password_hash FROM users WHERE username=$1",[username]);
    const user=r.rows[0];
    if(!user||!(await bcrypt.compare(password,user.password_hash)))return res.status(401).json({error:"Invalid username or password."});
    session(user,res);
  }catch(e){next(e);}
});
router.get("/users",requireAuth,async(req,res,next)=>{
  if(process.env.ENABLE_LEGACY_FEATURES!=="true")return res.status(404).json({error:"Directory disabled."});
  try{const r=await db.query("SELECT id,username FROM users WHERE id<>$1 ORDER BY username LIMIT 200",[req.user.id]);res.json(r.rows);}catch(e){next(e);}
});
export default router;
