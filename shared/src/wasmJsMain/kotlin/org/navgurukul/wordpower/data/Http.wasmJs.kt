package org.navgurukul.wordpower.data

/** A browser can't wait for a download on its one thread; the web app's lists come with the page (WebHost.contentUrl is empty). */
actual fun httpGet(url: String): String = error("No blocking downloads in a browser")
