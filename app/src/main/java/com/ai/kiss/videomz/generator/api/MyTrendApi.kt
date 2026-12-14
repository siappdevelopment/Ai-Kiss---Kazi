package com.ai.kiss.videomz.generator.api

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** One template from GET /api/mytrend/templates. */
class RemoteTemplate(
    val id: String,
    val name: String,
    val thumbUrl: String?,
    val videoUrl: String?,
    val category: String?,
    val twoPhotos: Boolean,
    val slotLabels: List<String> = emptyList()
)

/** State of one video job from GET /api/mytrend/generate/<task_id>. */
sealed interface TrendStatus {
    data class Pending(val progress: Int = 0) : TrendStatus
    data class Done(val videoUrl: String) : TrendStatus
    data class Failed(val message: String) : TrendStatus
}

/**
 * The free "mytrend" video API: no device id, no coins. All calls block (HttpURLConnection), so
 * run them off the main thread. The server's JSON field names are read tolerantly (several
 * spellings), because the response shape is not fixed in the API notes.
 */
object MyTrendApi {

    /** GET /api/mytrend/templates */
    fun templates(): List<RemoteTemplate> {
        val root = get("/api/mytrend/templates", 20_000)
        val arr = findArray(root) ?: return emptyList()
        val out = ArrayList<RemoteTemplate>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = str(o, "template_id", "id", "_id", "slug") ?: continue
            val video = str(o, "video_url", "video", "preview_video", "preview_url", "preview", "url")
            val thumb = str(o, "thumbnail_url", "thumbnail", "thumb", "cover", "image_url", "image", "poster")
            out += RemoteTemplate(
                id = id,
                name = prettify(str(o, "name", "title", "label") ?: id),
                thumbUrl = thumb ?: video?.takeIf { isImage(it) },
                videoUrl = video?.takeIf { !isImage(it) },
                category = str(o, "category", "type", "group")?.let { prettify(it) },
                twoPhotos = twoPhotosOf(o),
                slotLabels = o.optJSONArray("slot_labels")?.let { a -> (0 until a.length()).mapNotNull { a.optString(it).takeIf { t -> t.isNotBlank() } } }.orEmpty()
            )
        }
        return out
    }

    /**
     * POST /api/mytrend/generate (multipart). [second] is only sent for a two-person template.
     * The age and rights confirmations come from the consent the user already gave on screen.
     */
    fun start(first: File, second: File?, templateId: String?): String {
        val fields = LinkedHashMap<String, String>().apply {
            put("age_confirmed", "true")
            put("rights_confirmed", "true")
            if (second != null) {
                put("age_confirmed_2", "true")
                put("rights_confirmed_2", "true")
            }
            if (!templateId.isNullOrBlank()) put("template_id", templateId)
        }
        val files = LinkedHashMap<String, File>().apply {
            put("image", first)
            if (second != null) put("image_2", second)
        }
        val json = post("/api/mytrend/generate", fields, files, 120_000)
        if (json.has("success") && !json.optBoolean("success")) throw ApiException(errorOf(json))
        return str(json, "task_id", "taskId", "id") ?: throw ApiException("No task id")
    }

    /** GET /api/mytrend/generate/<task_id> */
    fun status(taskId: String): TrendStatus {
        val json = get("/api/mytrend/generate/$taskId", 30_000)
        if (json.has("success") && !json.optBoolean("success")) {
            return TrendStatus.Failed(errorOf(json))
        }
        val node = json.optJSONObject("data") ?: json
        val state = (str(node, "status", "state") ?: str(json, "status", "state")).orEmpty().lowercase()
        val video = str(node, "video_url", "video", "result_url", "output_url", "url", "result", "output")
            ?: str(json, "video_url", "video", "result_url", "output_url", "url")
        return when {
            state in FAILED -> TrendStatus.Failed(
                str(node, "error", "message", "reason") ?: str(json, "error", "message") ?: "Generation failed"
            )
            video != null && video.startsWith("http") && (state.isEmpty() || state in DONE) -> TrendStatus.Done(video)
            else -> TrendStatus.Pending((node.optInt("progress", json.optInt("progress", 0))).coerceIn(0, 100))
        }
    }

    // ---- helpers -----------------------------------------------------------------------------

    private val DONE = setOf("completed", "complete", "success", "succeeded", "done", "finished", "ready")
    private val FAILED = setOf("failed", "fail", "error", "cancelled", "canceled", "rejected")

    /** "face_kiss" -> "Face Kiss". */
    private fun prettify(raw: String): String =
        if (raw.contains(' ')) raw else raw.split('_', '-').filter { it.isNotEmpty() }
            .joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }

    private fun isImage(url: String): Boolean {
        val path = url.substringBefore('?').lowercase()
        return path.endsWith(".jpg") || path.endsWith(".jpeg") || path.endsWith(".png") || path.endsWith(".webp")
    }

    private fun twoPhotosOf(o: JSONObject): Boolean {
        for (key in listOf("two_photos", "requires_two", "needs_two_images", "multi_person")) {
            if (o.has(key)) return o.optBoolean(key, true)
        }
        for (key in listOf("faces", "image_count", "images_required", "persons", "people", "photos")) {
            if (o.has(key)) {
                val n = o.optInt(key, 2)
                if (n > 0) return n >= 2
            }
        }
        // The API example always sends two photos
        return true
    }

    private fun str(o: JSONObject, vararg keys: String): String? {
        for (k in keys) {
            val v = o.opt(k)
            if (v is String && v.isNotBlank()) return v
            if (v is Number) return v.toString()
        }
        return null
    }

    private fun findArray(root: JSONObject): JSONArray? {
        for (k in listOf("templates", "data", "items", "results")) {
            val v = root.opt(k)
            if (v is JSONArray) return v
            if (v is JSONObject) findArray(v)?.let { return it }
        }
        return null
    }

    private fun errorOf(json: JSONObject) = str(json, "error", "message") ?: "Request failed"

    private fun get(path: String, timeoutMs: Int): JSONObject = call(path, "GET", null, null, timeoutMs)

    private fun post(path: String, fields: Map<String, String>, files: Map<String, File>, timeoutMs: Int) =
        call(path, "POST", fields, files, timeoutMs)

    private fun call(path: String, method: String, fields: Map<String, String>?, files: Map<String, File>?, timeoutMs: Int): JSONObject {
        val conn = (URL(KissApi.BASE_URL + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            readTimeout = timeoutMs
            setRequestProperty("Accept", "application/json")
        }
        try {
            if (fields != null && files != null) {
                val boundary = "----kiss${System.currentTimeMillis()}"
                conn.doOutput = true
                conn.setChunkedStreamingMode(0)
                conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                conn.outputStream.use { out ->
                    fields.forEach { (k, v) ->
                        out.write("--$boundary\r\nContent-Disposition: form-data; name=\"$k\"\r\n\r\n$v\r\n".toByteArray())
                    }
                    files.forEach { (k, f) ->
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
            val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            return try {
                // The list may come back as a bare array
                if (text.trimStart().startsWith("[")) JSONObject().put("data", JSONArray(text)) else JSONObject(text)
            } catch (e: Exception) {
                throw ApiException("Bad response (HTTP ${conn.responseCode})")
            }
        } finally {
            conn.disconnect()
        }
    }
}
