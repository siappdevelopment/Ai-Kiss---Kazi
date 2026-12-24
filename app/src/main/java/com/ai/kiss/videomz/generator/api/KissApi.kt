package com.ai.kiss.videomz.generator.api

import android.content.Context
import com.ai.kiss.videomz.generator.repo.CreditsRepo
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

class ApiException(message: String, val code: String? = null) : Exception(message) {
    val isNoCoins get() = code == "INSUFFICIENT_TOKENS" || code == "INSUFFICIENT_COINS" || code == "NOT_ENOUGH_TOKENS"
}

/** Result of one generation: the picture URL and the coin balance left on the server. */
class GenResult(val imageUrl: String, val tokens: Int)

/**
 * Our backend (aikiss.triviawealth.com). Coins live on the server per device_id. All calls are
 * blocking (HttpURLConnection): run them off the main thread.
 */
object KissApi {
    const val BASE_URL = "https://aikiss.triviawealth.com"
    private const val TAG = "KissUpload"

    private const val PREFS = "device"
    private const val KEY_ID = "device_id"

    /**
     * The id the server keeps the coins under. It must survive Clear data and uninstall/reinstall, so
     * it comes from ANDROID_ID (stable for this device + user + app signing key, reset only by a
     * factory reset) and is hashed, so the server only sees an opaque value. A random id is the
     * fallback for devices that return no usable ANDROID_ID.
     */
    fun deviceId(context: Context): String {
        cached?.let { return it }
        val app = context.applicationContext
        val androidId = runCatching {
            android.provider.Settings.Secure.getString(app.contentResolver, android.provider.Settings.Secure.ANDROID_ID)
        }.getOrNull()
        val id = if (!androidId.isNullOrBlank() && androidId != "9774d56d682e549c") {
            java.security.MessageDigest.getInstance("SHA-256")
                .digest("kiss:$androidId".toByteArray())
                .joinToString("") { "%02x".format(it) }
                .substring(0, 32)
        } else {
            val p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            p.getString(KEY_ID, null) ?: UUID.randomUUID().toString().also { p.edit().putString(KEY_ID, it).apply() }
        }
        cached = id
        return id
    }

    @Volatile
    private var cached: String? = null

    /** POST /api/register-device: registers the device (welcome coins on the first call) and syncs the balance. */
    fun registerDevice(context: Context): Int {
        val json = request("/api/register-device", "POST", body = """{"device_id":"${deviceId(context)}"}""", multipart = null, timeoutMs = 20_000)
        return syncTokens(json) ?: throw ApiException(errorOf(json), json.optString("code"))
    }

    /** Watch & earn state from the server: [limit] ads a day, [watched] so far, [remaining] left, [resetsIn] seconds until the day restarts. */
    class RewardInfo(val tokens: Int?, val rewardTokens: Int, val limit: Int, val watched: Int, val remaining: Int, val resetsIn: Long)

    private fun rewardInfoOf(json: JSONObject, fallbackReward: Int): RewardInfo {
        val limit = json.optInt("daily_limit", 5)
        val watched = json.optInt("watched_today", 0)
        return RewardInfo(
            tokens = if (json.has("tokens")) json.optInt("tokens") else null,
            rewardTokens = json.optInt("reward_tokens", fallbackReward),
            limit = limit,
            watched = watched,
            remaining = json.optInt("remaining", (limit - watched).coerceAtLeast(0)),
            resetsIn = json.optLong("resets_in_seconds", 0)
        )
    }

    /** GET /api/rewards/status: how many reward ads are left today. Throws [ApiException] on a bad reply. */
    fun rewardStatus(context: Context, fallbackReward: Int): RewardInfo {
        val json = request("/api/rewards/status?device_id=${deviceId(context)}", "GET", null, null, 20_000)
        if (!json.optBoolean("success", true)) throw ApiException(errorOf(json), json.optString("code").ifEmpty { null })
        syncTokens(json)
        return rewardInfoOf(json, fallbackReward)
    }

    /**
     * POST /api/rewards/claim: call after the rewarded video was watched. Adds the reward coins on the server and syncs
     * the balance. HTTP 429 = the daily limit is used up: [ApiException] with code "LIMIT" (the reply's numbers are still read).
     */
    fun rewardClaim(context: Context, fallbackReward: Int): RewardInfo {
        val json = request("/api/rewards/claim", "POST", """{"device_id":"${deviceId(context)}"}""", null, 20_000)
        syncTokens(json)
        if (json.optInt("_http") == 429) throw ApiException(errorOf(json), "LIMIT")
        if (!json.optBoolean("success", true)) throw ApiException(errorOf(json), json.optString("code").ifEmpty { null })
        return rewardInfoOf(json, fallbackReward)
    }

    /** One still-image template of GET /api/images. */
    class ImageTemplate(
        val id: String, val name: String, val category: String, val previewUrl: String?,
        val cost: Int, val endpoint: String, val numInputs: Int, val fields: List<String>,
        val isPaid: Boolean = false
    )

    /**
     * GET /api/images?category=<category>: the still-image templates (all categories when [category] is null).
     * [list] is the reply array to read: "paid" (campaign users), "unpaid" (Play Store users) or "data" (everything);
     * "data" is the fallback when the reply has no such array.
     */
    fun imageTemplates(category: String?, list: String = "data"): List<ImageTemplate> {
        val q = if (category.isNullOrBlank()) "limit=50" else "category=$category&limit=50"
        val json = request("/api/images?$q", "GET", null, null, 20_000)
        val arr = json.optJSONArray(list) ?: json.optJSONArray("data") ?: return emptyList()
        val out = ArrayList<ImageTemplate>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id").ifEmpty { continue }
            out += ImageTemplate(
                id = id,
                name = o.optString("name").ifEmpty { id },
                category = o.optString("category").ifEmpty { "ai_photography" },
                previewUrl = o.optString("preview_url").takeIf { it.isNotBlank() && it != "null" },
                cost = o.optInt("cost_coins", 30),
                endpoint = o.optString("endpoint").ifEmpty { "/api/templates/$id/generate" },
                numInputs = o.optInt("num_inputs", 1).coerceAtLeast(1),
                fields = o.optJSONArray("fields")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty(),
                isPaid = o.optBoolean("is_paid", false)
            )
        }
        return out
    }

    /** GET /api/images: tool id -> coin cost. */
    fun catalogCosts(): Map<String, Int> {
        val json = request("/api/images?limit=50", "GET", null, null, 20_000)
        val arr = json.optJSONArray("data") ?: return emptyMap()
        val out = HashMap<String, Int>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out[o.optString("id")] = o.optInt("cost_coins")
        }
        return out
    }

    /**
     * POST [endpoint] (multipart): [files] are field name -> file, [fields] are plain text fields.
     * device_id is added here. Throws [ApiException] when the server says success=false.
     */
    fun generate(context: Context, endpoint: String, files: Map<String, File>, fields: Map<String, String>): GenResult {
        val all = LinkedHashMap(fields).apply { put("device_id", deviceId(context)) }
        val json = request(endpoint, "POST", null, Multipart(all, files), 180_000)
        val tokens = syncTokens(json)
        if (!json.optBoolean("success")) throw ApiException(errorOf(json), json.optString("code").ifEmpty { null })
        val image = json.optString("image")
        if (image.isEmpty()) throw ApiException("No result image")
        return GenResult(image, tokens ?: CreditsRepo.balance)
    }

    private class Multipart(val fields: Map<String, String>, val files: Map<String, File>)

    /** The server sends the balance on most replies, even errors: keep the app in step with it. */
    private fun syncTokens(json: JSONObject): Int? {
        if (!json.has("tokens")) return null
        val t = json.optInt("tokens", -1)
        if (t < 0) return null
        CreditsRepo.syncServer(t)
        return t
    }

    private fun errorOf(json: JSONObject) = json.optString("error").ifEmpty { "Request failed" }

    private fun request(path: String, method: String, body: String?, multipart: Multipart?, timeoutMs: Int): JSONObject {
        val conn = (URL(BASE_URL + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            readTimeout = timeoutMs
            setRequestProperty("Accept", "application/json")
        }
        try {
            when {
                multipart != null -> {
                    val boundary = "----kiss${System.currentTimeMillis()}"
                    conn.doOutput = true
                    conn.setChunkedStreamingMode(0)
                    conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                    android.util.Log.d(TAG, "UPLOAD POST $path fields=${multipart.fields.keys} files=${multipart.files.size}")
                    conn.outputStream.use { out ->
                        multipart.fields.forEach { (k, v) ->
                            out.write("--$boundary\r\nContent-Disposition: form-data; name=\"$k\"\r\n\r\n$v\r\n".toByteArray())
                        }
                        multipart.files.forEach { (key, f) ->
                            // "image#2" = the same field sent a second time (two photos of one template)
                            val k = key.substringBefore('#')
                            android.util.Log.d(TAG, "UPLOAD part: appKey=$key -> sentFieldName=$k file=${f.name} size=${f.length()} bytes")
                            out.write(
                                ("--$boundary\r\nContent-Disposition: form-data; name=\"$k\"; filename=\"${f.name}\"\r\n" +
                                    "Content-Type: image/jpeg\r\n\r\n").toByteArray()
                            )
                            f.inputStream().use { it.copyTo(out) }
                            out.write("\r\n".toByteArray())
                        }
                        out.write("--$boundary--\r\n".toByteArray())
                    }
                }
                body != null -> {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.outputStream.use { it.write(body.toByteArray()) }
                }
            }
            val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (multipart != null) android.util.Log.d(TAG, "UPLOAD response $path HTTP ${conn.responseCode}: ${text.take(800)}")
            return try {
                JSONObject(text).also { it.put("_http", conn.responseCode) }
            } catch (e: Exception) {
                throw ApiException("Bad response (HTTP ${conn.responseCode})")
            }
        } finally {
            conn.disconnect()
        }
    }
}
