package org.navgurukul.wordpower

import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Anonymous usage stats from the computer app, sent to the same Google Analytics property as the phones through
 * GA4's Measurement Protocol. Same privacy rules as Android's Analytics.kt: never what a learner typed or said, only
 * counts and coarse categories, and the learner can switch it off in Settings.
 *
 * Built for laptops that are offline most of the time: every event is first written to a file
 * (`analytics-queue.txt` in the app's data folder), and a background thread sends what is waiting whenever the
 * internet is there, a little after start and then every few minutes. Nothing a learner does ever waits for it.
 * Events that waited more than three days go without their own time (GA refuses older ones) and carry `days_late`.
 *
 * Every event carries `platform=desktop` and the user properties `app_platform=desktop`, `os` and `distribution`
 * (`sama_rms` for the all-users installer that IT pushes to Sama laptops, `download` for the one a learner
 * downloads), so the computers can be told apart from phones.
 *
 * [streamId] is the GA stream: a Firebase app id ("1:…:android:…") or a web measurement id ("G-…"); with none it
 * does nothing at all. With a stream but no [secret] (GA's key for sending) it only queues, so a later version that
 * has the secret sends what this one saved.
 */
class DesktopAnalytics(
    private val dir: File,
    private val streamId: String,
    private val secret: String,
    private val distribution: String,
    private val os: String,
    private val version: String,
    private val clientId: () -> String,
    private val send: (url: String, body: String) -> Boolean = ::post,
    private val now: () -> Long = System::currentTimeMillis,
    startThread: Boolean = true,
) {
    val configured = streamId.isNotBlank()
    val canSend = configured && secret.isNotBlank()
    private val queue = File(dir, QUEUE)
    private val session = (now() / 1000).toString()
    private val props = LinkedHashMap<String, String>()
    private val worker = if (configured && startThread) Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "analytics").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }
    } else null

    init {
        if (canSend) worker?.scheduleWithFixedDelay({ runCatching { flush() } }, FIRST_SEND_S, EVERY_S, TimeUnit.SECONDS)
    }

    /** Queues one event; returns at once (the file write happens on the background thread). */
    fun event(name: String, params: List<Pair<String, Any>>) {
        if (!configured) return
        // GA drops events with its own reserved names (the app's "session_start" is a lesson, not GA's session).
        val line = line(if (name in RESERVED || RESERVED_PREFIXES.any { name.startsWith(it) }) "wp_$name" else name, params, now())
        // Switching stats off: clear() forgets the queue next, so this last event goes straight out, once, if online.
        if (name == OFF) background { if (canSend) send(url(), body(listOf(line))) } else background { append(line) }
    }

    private fun background(task: () -> Unit) {
        if (worker != null) worker.execute { runCatching(task) } else task()
    }

    fun property(name: String, value: String?) {
        synchronized(props) { if (value == null) props.remove(name) else props[name] = value.take(36) }
    }

    /** Forgets everything not yet sent (the learner switched stats off). */
    fun clear() = background { wipe() }

    // Locked like append() and flush(), so a send that is under way can't write the queue back after it is forgotten.
    @Synchronized private fun wipe() { queue.delete(); File(dir, "$QUEUE.tmp").delete() }

    @Synchronized private fun append(line: String) {
        dir.mkdirs()
        queue.appendText(line + "\n")
        // A laptop that never comes online must not fill its disk: keep the newest events only.
        if (queue.length() > MAX_BYTES) rewrite(queue.readLines().takeLast(MAX_EVENTS / 2))
    }

    /**
     * Replaces the queue with [lines] in one step: written to a side file, then moved over the queue. The app closing
     * (or the laptop losing power) half-way through can't leave a cut-off queue and lose the offline backlog.
     */
    private fun rewrite(lines: List<String>) {
        if (lines.isEmpty()) { queue.delete(); return }
        val tmp = File(dir, "$QUEUE.tmp")
        tmp.writeText(lines.joinToString("") { it + "\n" })
        try {
            Files.move(tmp.toPath(), queue.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(tmp.toPath(), queue.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    /** Sends everything waiting, 25 events (GA's limit) a request; stops at the first failure and tries again later. */
    @Synchronized fun flush(): Int {
        if (!canSend || !queue.isFile) return 0
        var sent = 0
        var lines = queue.readLines().filter { it.isNotBlank() }
        while (lines.isNotEmpty()) {
            val batch = lines.take(BATCH)
            if (!send(url(), body(batch))) break
            sent += batch.size
            lines = lines.drop(batch.size)
        }
        // Once, after sending: stopped part-way, the next start sends a few events twice instead of losing any.
        if (sent > 0) rewrite(lines)
        return sent
    }

    /** At exit: tries a last send, but never holds up closing for more than two seconds. */
    fun flushSoon() {
        if (!canSend) return
        val t = Thread { runCatching { flush() } }.apply { isDaemon = true }
        t.start(); t.join(2_000)
    }

    private fun url(): String {
        val id = if (streamId.startsWith("G-")) "measurement_id" else "firebase_app_id"
        return "https://www.google-analytics.com/mp/collect?$id=${enc(streamId)}&api_secret=${enc(secret)}"
    }

    /** One request: the queued events (each a JSON object with its time in `t`) with who sent them. */
    fun body(lines: List<String>): String {
        val idKey = if (streamId.startsWith("G-")) "client_id" else "app_instance_id"
        val user = synchronized(props) {
            LinkedHashMap(props).apply {
                put("app_platform", "desktop"); put("os", os); put("distribution", distribution); put("app_version", version)
            }
        }
        val events = lines.mapNotNull { l ->
            val t = Regex(",\"t\":(\\d+)\\}$").find(l)?.groupValues?.get(1)?.toLongOrNull() ?: return@mapNotNull null
            // A school laptop's clock is often wrong (an old date after a flat battery). GA drops events whose own time
            // is in the future or over three days old, so the time goes only when the clock looks right and the
            // event is recent; otherwise GA uses the time it receives it.
            val age = now() - t
            val late = age > MAX_AGE_MS
            val days = age / 86_400_000
            val timed = age in 0..MAX_AGE_MS && t >= CLOCK_FLOOR_MS
            // {"n":"name","p":{...},"t":123} → {"name":"name","params":{...}} plus a time when GA still takes it.
            val name = Regex("\"n\":\"([^\"]*)\"").find(l)?.groupValues?.get(1) ?: return@mapNotNull null
            var params = Regex("\"p\":(\\{.*\\}),\"t\"").find(l)?.groupValues?.get(1) ?: "{}"
            if (late) params = params.dropLast(1) + (if (params.length > 2) "," else "") + "\"days_late\":$days}"
            "{\"name\":\"$name\",\"params\":$params" + (if (timed) ",\"timestamp_micros\":${t * 1000}" else "") + "}"
        }
        return "{\"$idKey\":\"${clientId()}\"," +
            "\"user_properties\":{" + user.entries.joinToString(",") { "\"${esc(it.key)}\":{\"value\":\"${esc(it.value)}\"}" } + "}," +
            "\"events\":[" + events.joinToString(",") + "]}"
    }

    /** One queued event as a line of JSON. */
    fun line(name: String, params: List<Pair<String, Any>>, at: Long): String {
        val all = params + listOf("platform" to "desktop", "session_id" to session, "engagement_time_msec" to 100)
        val p = all.distinctBy { it.first }.joinToString(",") { (k, v) ->
            "\"${esc(k.take(40))}\":" + when (v) {
                is Int, is Long -> v.toString()
                is Double, is Float -> v.toString()
                else -> "\"${esc(v.toString().take(100))}\""
            }
        }
        return "{\"n\":\"${esc(name.take(40))}\",\"p\":{$p},\"t\":$at}"
    }

    companion object {
        const val QUEUE = "analytics-queue.txt"
        /** The event the app sends when the learner switches stats off. */
        const val OFF = "analytics_off"
        /** Event names GA's Measurement Protocol refuses. */
        private val RESERVED = setOf(
            "ad_activeview", "ad_click", "ad_exposure", "ad_impression", "ad_query", "ad_reward", "adunit_exposure",
            "app_background", "app_clear_data", "app_exception", "app_remove", "app_store_refund",
            "app_store_subscription_cancel", "app_store_subscription_convert", "app_store_subscription_renew",
            "app_update", "app_upgrade", "dynamic_link_app_open", "dynamic_link_app_update", "dynamic_link_first_open",
            "error", "first_open", "first_visit", "in_app_purchase", "notification_dismiss", "notification_foreground",
            "notification_open", "notification_receive", "os_update", "session_start", "session_start_with_rollout",
            "user_engagement",
        )
        private val RESERVED_PREFIXES = listOf("_", "firebase_", "ga_", "google_", "gtag.")
        private const val BATCH = 25
        private const val MAX_EVENTS = 20_000
        private const val MAX_BYTES = MAX_EVENTS * 300L
        private const val FIRST_SEND_S = 45L
        private const val EVERY_S = 300L
        private const val MAX_AGE_MS = 71L * 3_600_000
        /** 1 Dec 2026, before this code existed: a clock earlier than this is wrong. */
        private const val CLOCK_FLOOR_MS = 1_796_083_200_000L

        private fun enc(s: String) = java.net.URLEncoder.encode(s, Charsets.UTF_8)
        private fun esc(s: String) = buildString {
            s.forEach { c ->
                when {
                    c == '"' -> append("\\\""); c == '\\' -> append("\\\\")
                    c < ' ' -> append(String.format("\\u%04x", c.code))
                    else -> append(c)
                }
            }
        }

        /** A new random id in the form GA expects for an app (32 hex digits). */
        fun newId(): String = UUID.randomUUID().toString().replace("-", "")

        /** POSTs [body]; true when GA took it (any 2xx). Short timeouts: a slow network just means "later". */
        fun post(url: String, body: String): Boolean = runCatching {
            val c = URI(url).toURL().openConnection() as HttpURLConnection
            c.connectTimeout = 10_000; c.readTimeout = 10_000
            c.requestMethod = "POST"; c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            try {
                c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                c.responseCode in 200..299
            } finally { c.disconnect() }
        }.getOrDefault(false)
    }
}
