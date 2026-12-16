import test from "node:test";
import assert from "node:assert/strict";
import pg from "pg";
const base="http://127.0.0.1:4000";
async function call(path,{token,body}={}) {
  const r=await fetch(base+path,{method:body===undefined?"GET":"POST",headers:{"Content-Type":"application/json",...(token?{Authorization:"Bearer "+token}:{})},body:body===undefined?undefined:JSON.stringify(body)});
  return {status:r.status,body:await r.json().catch(()=>null)};
}
test("native API on isolated PostgreSQL: auth, delivery, participant privacy, bounded input, legacy isolation",async()=>{
  assert.equal(process.env.DAMN_TEST_DATABASE,"1");
  assert.equal((await call("/api/native/contacts")).status,401);
  assert.equal((await call("/api/auth/register",{body:{username:"bad",password:"123"}})).status,400);
  async function account(username){
    const r=await call("/api/auth/register",{body:{username,password:"PreviewTest123!"}});
    assert.equal(r.status,200);return r.body;
  }
  const a=await account("alice"),b=await account("bob"),c=await account("charlie");
  assert.equal((await call("/api/auth/login",{body:{username:"alice",password:"wrong123"}})).status,401);
  assert.equal((await call("/api/auth/login",{body:{username:"alice",password:"PreviewTest123!"}})).status,200);
  assert.equal((await call("/api/native/messages/"+b.user.id,{token:a.token,body:{content:"hello"}})).status,403);
  assert.equal((await call("/api/native/contacts",{token:a.token,body:{username:"bob"}})).status,200);
  assert.equal((await call("/api/native/messages/"+b.user.id,{token:a.token,body:{content:"hello"}})).status,201);
  const history=await call("/api/native/messages/"+a.user.id,{token:b.token});
  assert.equal(history.status,200);assert.equal(history.body[0].content,"hello");
  assert.equal((await call("/api/native/contacts",{token:b.token})).body[0].username,"alice");
  assert.deepEqual((await call("/api/native/messages/"+a.user.id,{token:c.token})).body,[]);
  assert.equal((await call("/api/native/messages/"+b.user.id,{token:a.token,body:{content:"x".repeat(4001)}})).status,400);
  assert.equal((await call("/api/native/messages/NaN",{token:a.token})).status,400);
  assert.equal((await call("/api/native/messages/"+b.user.id,{token:"invalid"})).status,401);
  const pool=new pg.Pool({connectionString:process.env.DATABASE_URL,ssl:false});
  try{
    await pool.query("INSERT INTO messages(sender_id,receiver_id,type,content,unlock_at) VALUES($1,$2,'text','secret',now()+interval '1 day')",[a.user.id,b.user.id]);
    await pool.query("INSERT INTO messages(sender_id,receiver_id,type,content,expires_at) VALUES($1,$2,'text','expired',now()-interval '1 day')",[a.user.id,b.user.id]);
    await pool.query("INSERT INTO messages(sender_id,receiver_id,type,content,deleted_for) VALUES($1,$2,'text','hidden',ARRAY[$2]::int[])",[a.user.id,b.user.id]);
    const r=await call("/api/native/messages/"+a.user.id,{token:b.token});
    assert.deepEqual(r.body.map(m=>m.content),["hello"]);
  }finally{await pool.end();}
  assert.equal((await call("/api/push/vapid-public-key")).status,404);
  assert.equal((await call("/api/upload",{token:a.token,body:{}})).status,404);
});
