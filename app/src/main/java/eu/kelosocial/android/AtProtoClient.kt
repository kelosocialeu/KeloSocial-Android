package eu.kelosocial.android

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import org.json.JSONObject
import org.json.JSONArray
import java.util.concurrent.TimeUnit

data class KeloSession(
    val did: String,
    val handle: String,
    val accessJwt: String,
    val refreshJwt: String,
    val pdsUrl: String
)

data class KeloPost(
    val uri: String,
    val displayName: String,
    val handle: String,
    val text: String,
    val likes: Int,
    val replies: Int
)

object AtProtoClient {
    private const val PDS = "https://pds.kelosocial.eu"
    private const val APP_VIEW = "https://public.api.bsky.app"
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun login(identifier: String, password: String): KeloSession = withContext(Dispatchers.IO) {
        val payload = JSONObject().put("identifier", identifier).put("password", password)
        val request = Request.Builder()
            .url("$PDS/xrpc/com.atproto.server.createSession")
            .post(payload.toString().toRequestBody(jsonType))
            .header("Accept", "application/json")
            .build()
        val response = http.newCall(request).execute()
        val body = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
            val message = runCatching { JSONObject(body).optString("message") }.getOrNull()
            throw IllegalStateException(message?.takeIf { it.isNotBlank() } ?: "Connexion refusée par le PDS (${response.code}).")
        }
        val data = JSONObject(body)
        KeloSession(
            did = data.getString("did"),
            handle = data.getString("handle"),
            accessJwt = data.getString("accessJwt"),
            refreshJwt = data.getString("refreshJwt"),
            pdsUrl = PDS
        )
    }

    suspend fun getKeloFeed(): List<KeloPost> = withContext(Dispatchers.IO) {
        val feedUri = "at://did:web:kelosocial.eu/app.bsky.feed.generator/kelo-medium"
        val url = "$APP_VIEW/xrpc/app.bsky.feed.getFeed?feed=" + java.net.URLEncoder.encode(feedUri, "UTF-8") + "&limit=30"
        val request = Request.Builder().url(url).header("Accept", "application/json").build()
        val response = http.newCall(request).execute()
        val body = response.body?.string().orEmpty()
        if (!response.isSuccessful) throw IllegalStateException("Le fil Kelo Social est indisponible (${response.code}).")
        val feed = JSONObject(body).optJSONArray("feed") ?: JSONArray()
        buildList {
            for (i in 0 until feed.length()) {
                val post = feed.optJSONObject(i)?.optJSONObject("post") ?: continue
                val author = post.optJSONObject("author") ?: JSONObject()
                val record = post.optJSONObject("record") ?: JSONObject()
                add(
                    KeloPost(
                        uri = post.optString("uri", "post-$i"),
                        displayName = author.optString("displayName").ifBlank { author.optString("handle", "Kelo Social") },
                        handle = author.optString("handle", "unknown"),
                        text = record.optString("text", ""),
                        likes = post.optInt("likeCount", 0),
                        replies = post.optInt("replyCount", 0)
                    )
                )
            }
        }
    }

    suspend fun createPost(session: KeloSession, text: String) = withContext(Dispatchers.IO) {
        val record = JSONObject()
            .put("\$type", "app.bsky.feed.post")
            .put("text", text)
            .put("createdAt", java.time.Instant.now().toString())
        val payload = JSONObject()
            .put("repo", session.did)
            .put("collection", "app.bsky.feed.post")
            .put("record", record)
        val request = Request.Builder()
            .url("${session.pdsUrl}/xrpc/com.atproto.repo.createRecord")
            .post(payload.toString().toRequestBody(jsonType))
            .header("Authorization", "Bearer ${session.accessJwt}")
            .header("Accept", "application/json")
            .build()
        val response = http.newCall(request).execute()
        val body = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
            val message = runCatching { JSONObject(body).optString("message") }.getOrNull()
            throw IllegalStateException(message?.takeIf { it.isNotBlank() } ?: "Publication refusée (${response.code}).")
        }
    }
}
