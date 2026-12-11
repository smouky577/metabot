package com.drbaysinger.metabot.meta

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class Downloaded(val bytes: ByteArray, val name: String)

class NoImageException : IOException("no image")
class TooBigException : IOException("too big")

/** Downloads a picture from a link. A web page is searched for its og:image / twitter:image. */
object Downloader {
    private const val MAX_BYTES = 60 * 1024 * 1024
    private const val AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Mobile Safari/537.36"

    fun fetch(link: String): Downloaded {
        val first = get(normalize(link))
        if (ImageFormat.detect(first.bytes) != ImageFormat.OTHER || first.isImage) return first.toDownloaded()
        // A page, not a picture: look for the picture the page advertises.
        val html = String(first.bytes, 0, minOf(first.bytes.size, 2_000_000), Charsets.UTF_8)
        val image = pageImage(html, first.url) ?: throw NoImageException()
        val second = get(image)
        if (ImageFormat.detect(second.bytes) == ImageFormat.OTHER && !second.isImage) throw NoImageException()
        return second.toDownloaded()
    }

    fun normalize(link: String): String {
        val l = link.trim()
        return if (l.startsWith("http://", true) || l.startsWith("https://", true)) l else "https://$l"
    }

    private class Response(val bytes: ByteArray, val url: URL, val contentType: String) {
        val isImage get() = contentType.startsWith("image/")

        fun toDownloaded(): Downloaded {
            val format = ImageFormat.detect(bytes)
            val ext = if (format != ImageFormat.OTHER) format.ext
            else contentType.substringAfter("image/", "").substringBefore(';').ifBlank { "img" }
            var base = url.path.substringAfterLast('/').substringBeforeLast('.')
                .replace(Regex("[^A-Za-z0-9._-]"), "_").take(60)
            if (base.isBlank()) base = "web_${System.currentTimeMillis()}"
            return Downloaded(bytes, "$base.$ext")
        }
    }

    private fun get(link: String): Response {
        var url = URL(link)
        repeat(6) {
            val c = url.openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.setRequestProperty("User-Agent", AGENT)
            c.setRequestProperty("Accept", "image/*,text/html;q=0.9,*/*;q=0.8")
            try {
                val code = c.responseCode
                if (code in 300..399) {
                    val loc = c.getHeaderField("Location") ?: throw IOException("HTTP $code")
                    url = URL(url, loc)
                    return@repeat
                }
                if (code !in 200..299) throw IOException("HTTP $code")
                if (c.contentLengthLong > MAX_BYTES) throw TooBigException()
                val out = ByteArrayOutputStream()
                c.inputStream.use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        if (out.size() > MAX_BYTES) throw TooBigException()
                    }
                }
                return Response(out.toByteArray(), url, c.contentType?.lowercase() ?: "")
            } finally {
                c.disconnect()
            }
        }
        throw IOException("Too many redirects")
    }

    private fun pageImage(html: String, base: URL): String? {
        val keys = listOf("og:image:secure_url", "og:image:url", "og:image", "twitter:image", "twitter:image:src")
        val metas = Regex("""<meta\s[^>]*>""", RegexOption.IGNORE_CASE).findAll(html).map { it.value }.toList()
        for (key in keys) {
            for (m in metas) {
                val name = attr(m, "property") ?: attr(m, "name") ?: continue
                if (!name.equals(key, true)) continue
                val content = attr(m, "content")?.let(::unescape)?.takeIf { it.isNotBlank() } ?: continue
                return runCatching { URL(base, content).toString() }.getOrNull()
            }
        }
        return null
    }

    private fun attr(tag: String, name: String): String? =
        Regex("""\b$name\s*=\s*("([^"]*)"|'([^']*)')""", RegexOption.IGNORE_CASE).find(tag)
            ?.let { it.groupValues[2].ifEmpty { it.groupValues[3] } }

    private fun unescape(s: String) = s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
        .replace("&lt;", "<").replace("&gt;", ">").replace("\\/", "/")
}
