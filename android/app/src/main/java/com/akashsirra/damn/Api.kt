package com.akashsirra.damn

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONArray
import java.net.URI
import java.net.HttpURLConnection

data class Person(val id: Int, val username: String)
data class Session(val token: String, val user: Person)
data class Message(val id: Int, val sender: Int, val content: String, val created: String)

class Api(server: String) {
    private val base: String
    init {
        val u = URI(server.trim().trimEnd('/'))
        require(u.host != null && u.userInfo == null && u.query == null && u.fragment == null &&
            (u.path.isNullOrEmpty() || u.path == "/") &&
            (u.scheme == "https" || (u.scheme == "http" && u.host in listOf("localhost","127.0.0.1")))) {
            "Use an HTTPS server or local 127.0.0.1 address."
        }
        base = u.toString().trimEnd('/')
    }
    private suspend fun request(path: String, token: String? = null, body: JSONObject? = null): String = withContext(Dispatchers.IO) {
        val conn = URI(base + "/api/" + path).toURL().openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8000
            conn.readTimeout = 10000
            conn.instanceFollowRedirects = false
            conn.useCaches = false
            conn.setRequestProperty("Accept","application/json")
            token?.let { conn.setRequestProperty("Authorization","Bearer " + it) }
            if (body != null) {
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Content-Type","application/json")
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if(code in 200..299) conn.inputStream else conn.errorStream
            val output = StringBuilder()
            stream?.bufferedReader()?.use { reader ->
                val buffer = CharArray(4096)
                while(true) {
                    val count = reader.read(buffer)
                    if(count < 0) break
                    require(output.length + count <= 2_000_000) { "Response too large" }
                    output.append(buffer,0,count)
                }
            }
            val text = output.toString()
            if(code !in 200..299) {
                val detail = runCatching { JSONObject(text).optString("error") }.getOrDefault("")
                throw PreviewHttpFailure(code, if(code == 401) "Sign in again or check credentials." else detail.take(180).ifBlank { "Server returned HTTP " + code })
            }
            text
        } finally { conn.disconnect() }
    }
    private fun person(o: JSONObject) = Person(o.getInt("id"),o.getString("username"))
    suspend fun signIn(name: String, password: String, register: Boolean): Session {
        val o = JSONObject(request("auth/" + if(register) "register" else "login", body = JSONObject().put("username",name).put("password",password)))
        return Session(o.getString("token"),person(o.getJSONObject("user")))
    }
    suspend fun contacts(s: Session): List<Person> {
        val a = JSONArray(request("native/contacts",s.token))
        return List(a.length()) { person(a.getJSONObject(it)) }
    }
    suspend fun add(s: Session,name: String) = person(JSONObject(request("native/contacts",s.token,JSONObject().put("username",name))))
    private fun message(o: JSONObject) = Message(o.getInt("id"),o.getInt("sender_id"),o.getString("content"),o.optString("created_at"))
    suspend fun history(s: Session,p: Person): List<Message> {
        val a=JSONArray(request("native/messages/"+p.id,s.token))
        return List(a.length()) { index -> message(a.getJSONObject(index)) }
    }
    suspend fun send(s: Session,p: Person,content: String): Message =
        message(JSONObject(request("native/messages/"+p.id,s.token,JSONObject().put("content",content))))

}
