package com.lcr.twittersaver

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class MediaItem(
    val type: Type,
    /** 다운로드할 URL (영상: 최고 비트레이트 mp4, 사진: 원본 후보 기준 URL) */
    val url: String,
    val thumbUrl: String,
    val width: Int,
    val height: Int,
) {
    enum class Type { PHOTO, VIDEO, GIF }
}

data class Tweet(val id: String, val user: String, val media: List<MediaItem>)

object TweetApi {
    private const val UA = "TwitterSaver/1.0 (Android)"

    private val STATUS_RE = Regex(
        """(?:twitter|x|fxtwitter|vxtwitter|fixupx|fixvx|twittpr)\.com/(?:#!/)?([A-Za-z0-9_]+)/(?:web/)?status(?:es)?/(\d+)""",
        RegexOption.IGNORE_CASE
    )

    /** 공유된 텍스트에서 (user, id) 추출 */
    fun parse(text: String): Pair<String, String>? {
        val m = STATUS_RE.find(text) ?: return null
        return m.groupValues[1] to m.groupValues[2]
    }

    fun fetch(user: String, id: String): Tweet {
        val errors = mutableListOf<String>()
        try {
            return fromFx(id, user)
        } catch (e: Exception) {
            errors += "fxtwitter: ${e.message}"
        }
        try {
            return fromVx(id, user)
        } catch (e: Exception) {
            errors += "vxtwitter: ${e.message}"
        }
        throw IOException(errors.joinToString("\n"))
    }

    // ---- fxtwitter ----
    private fun fromFx(id: String, fallbackUser: String): Tweet {
        val root = JSONObject(httpGet("https://api.fxtwitter.com/status/$id"))
        val t = root.optJSONObject("tweet") ?: throw IOException(root.optString("message", "no tweet"))
        val user = t.optJSONObject("author")?.optString("screen_name").orEmpty().ifEmpty { fallbackUser }
        val all = t.optJSONObject("media")?.optJSONArray("all") ?: JSONArray()
        val items = (0 until all.length()).mapNotNull { i ->
            val m = all.getJSONObject(i)
            val w = m.optInt("width"); val h = m.optInt("height")
            when (m.optString("type")) {
                "photo" -> {
                    val u = m.optString("url")
                    MediaItem(MediaItem.Type.PHOTO, u, photoThumb(u), w, h)
                }
                "video", "gif" -> {
                    val best = bestMp4(m.optJSONArray("variants"), "content_type")
                        ?: bestMp4(m.optJSONArray("formats"), "container")
                        ?: m.optString("url")
                    val type = if (m.optString("type") == "gif") MediaItem.Type.GIF else MediaItem.Type.VIDEO
                    MediaItem(type, best, m.optString("thumbnail_url"), w, h)
                }
                else -> null
            }
        }
        return Tweet(id, user, items)
    }

    /** variants/formats 중 mp4 이면서 bitrate 가장 높은 것 */
    private fun bestMp4(arr: JSONArray?, typeKey: String): String? {
        arr ?: return null
        var best: String? = null
        var bestRate = -1L
        for (i in 0 until arr.length()) {
            val v = arr.getJSONObject(i)
            val kind = v.optString(typeKey)
            if (!kind.contains("mp4")) continue
            val rate = v.optLong("bitrate", 0)
            if (rate > bestRate) { bestRate = rate; best = v.optString("url") }
        }
        return best
    }

    // ---- vxtwitter (폴백) ----
    private fun fromVx(id: String, fallbackUser: String): Tweet {
        val root = JSONObject(httpGet("https://api.vxtwitter.com/Twitter/status/$id"))
        val user = root.optString("user_screen_name").ifEmpty { fallbackUser }
        val arr = root.optJSONArray("media_extended") ?: JSONArray()
        val items = (0 until arr.length()).mapNotNull { i ->
            val m = arr.getJSONObject(i)
            val size = m.optJSONObject("size")
            val w = size?.optInt("width") ?: 0; val h = size?.optInt("height") ?: 0
            val u = m.optString("url")
            when (m.optString("type")) {
                "image" -> MediaItem(MediaItem.Type.PHOTO, u, photoThumb(u), w, h)
                "video" -> MediaItem(MediaItem.Type.VIDEO, u, m.optString("thumbnail_url"), w, h)
                "gif" -> MediaItem(MediaItem.Type.GIF, u, m.optString("thumbnail_url"), w, h)
                else -> null
            }
        }
        return Tweet(id, user, items)
    }

    // ---- 사진 URL 유틸 ----
    /** https://pbs.twimg.com/media/ABC.jpg  ->  (base=https://pbs.twimg.com/media/ABC, ext=jpg) */
    private fun splitPhoto(url: String): Pair<String, String> {
        val clean = url.substringBefore('?')
        val q = url.substringAfter('?', "")
        val fmtFromQuery = Regex("""format=(\w+)""").find(q)?.groupValues?.get(1)
        val last = clean.substringAfterLast('/')
        return if (last.contains('.')) {
            clean.substringBeforeLast('.') to last.substringAfterLast('.')
        } else {
            clean to (fmtFromQuery ?: "jpg")
        }
    }

    fun photoThumb(url: String): String {
        val (base, ext) = splitPhoto(url)
        return "$base?format=$ext&name=small"
    }

    /**
     * 최고화질 사진 URL 후보. 4K(4096x4096, X 앱의 "4K로 저장"과 동일)와 원본(orig)을
     * 둘 다 확인해서 더 큰 파일을 고른다. 같으면 4K 쪽.
     */
    fun photoCandidates(url: String): List<String> {
        val (base, ext) = splitPhoto(url)
        return listOf("$base?format=$ext&name=4096x4096", "$base?format=$ext&name=orig")
    }

    fun photoExt(url: String): String = splitPhoto(url).second

    /** HEAD 요청으로 Content-Length 확인 (실패 시 -1) */
    fun contentLength(url: String): Long = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "HEAD"
        c.setRequestProperty("User-Agent", UA)
        c.connectTimeout = 8000; c.readTimeout = 8000
        val len = if (c.responseCode in 200..299) c.getHeaderField("Content-Length")?.toLongOrNull() ?: -1 else -1
        c.disconnect(); len
    } catch (_: Exception) { -1 }

    fun bestPhotoUrl(url: String): String {
        val cands = photoCandidates(url)
        val sized = cands.map { it to contentLength(it) }
        val best = sized.maxByOrNull { it.second } // 동률이면 앞(4K)
        return if (best == null || best.second <= 0) cands.first() else best.first
    }

    fun httpGet(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", UA)
        c.connectTimeout = 10000; c.readTimeout = 15000
        try {
            val code = c.responseCode
            val body = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IOException("HTTP $code")
            return body
        } finally { c.disconnect() }
    }

    fun httpBytes(url: String): ByteArray {
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", UA)
        c.connectTimeout = 10000; c.readTimeout = 15000
        try {
            if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode}")
            return c.inputStream.use { it.readBytes() }
        } finally { c.disconnect() }
    }
}
