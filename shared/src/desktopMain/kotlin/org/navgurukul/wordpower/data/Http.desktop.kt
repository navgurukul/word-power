package org.navgurukul.wordpower.data

import java.net.HttpURLConnection
import java.net.URI

actual fun httpGet(url: String): String {
    val c = URI(url).toURL().openConnection() as HttpURLConnection
    c.connectTimeout = 30_000; c.readTimeout = 30_000
    c.instanceFollowRedirects = true
    c.setRequestProperty("Accept", "text/csv,text/plain,*/*")
    try {
        if (c.responseCode != 200) error("HTTP ${c.responseCode}")
        return c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
    } finally { c.disconnect() }
}
