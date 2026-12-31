package org.navgurukul.wordpower.data

import java.net.HttpURLConnection
import java.net.URL

actual fun httpGet(url: String): String {
    var target = URL(url)
    repeat(5) {
        val c = target.openConnection() as HttpURLConnection
        c.connectTimeout = 15_000; c.readTimeout = 30_000
        c.instanceFollowRedirects = true
        c.setRequestProperty("Accept", "text/csv,text/plain,*/*")
        try {
            val code = c.responseCode
            if (code in 300..399) { target = URL(target, c.getHeaderField("Location") ?: error("Redirect without a location")); return@repeat }
            if (code != 200) error("HTTP $code")
            return c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally { c.disconnect() }
    }
    error("Too many redirects")
}
