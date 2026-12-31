package org.navgurukul.wordpower

/** The few browser features the web app uses, as plain calls. */
@Suppress("UNUSED_PARAMETER")
object Web {
    fun load(key: String): String? = lsGet(key)
    fun save(key: String, value: String) = lsSet(key, value)
    fun remove(key: String) = lsRemove(key)
    fun canShare(): Boolean = jsCanShare()
    fun share(title: String, text: String) = jsShare(title, text)
    fun copy(text: String) = jsCopy(text)
    fun open(url: String) = jsOpen(url)
    fun userAgent(): String = jsUserAgent()
    fun canSpeak(): Boolean = jsCanSpeak()
    fun say(text: String, rate: Double, queue: Boolean) = jsSay(text, rate, queue)
    fun stopSpeaking() = jsStopSpeaking()
}

private fun lsGet(key: String): String? = js("{ try { return localStorage.getItem(key); } catch (e) { return null; } }")
private fun lsSet(key: String, value: String): Unit = js("{ try { localStorage.setItem(key, value); } catch (e) {} }")
private fun lsRemove(key: String): Unit = js("{ try { localStorage.removeItem(key); } catch (e) {} }")
private fun jsCanShare(): Boolean = js("!!(navigator.share && /Android|iPhone|iPad/i.test(navigator.userAgent))")
private fun jsShare(title: String, text: String): Unit = js("{ navigator.share({ title: title, text: text }).catch(function () {}); }")
private fun jsCopy(text: String): Unit = js("{ if (navigator.clipboard) navigator.clipboard.writeText(text).catch(function () {}); }")
private fun jsOpen(url: String): Unit = js("{ if (url.startsWith('mailto:')) window.location.href = url; else window.open(url, '_blank', 'noopener'); }")
private fun jsUserAgent(): String = js("navigator.userAgent")
private fun jsCanSpeak(): Boolean = js("!!window.speechSynthesis")
private fun jsSay(text: String, rate: Double, queue: Boolean): Unit = js("""{
    var s = window.speechSynthesis;
    if (!s) return;
    if (!queue) s.cancel();
    var u = new SpeechSynthesisUtterance(text);
    u.rate = rate;
    u.lang = 'en-IN';
    var vs = s.getVoices();
    var v = vs.find(function (x) { return x.lang === 'en-IN' || x.lang === 'en_IN'; }) || vs.find(function (x) { return /^en[-_]/.test(x.lang); });
    if (v) u.voice = v;
    s.speak(u);
}""")
private fun jsStopSpeaking(): Unit = js("{ if (window.speechSynthesis) window.speechSynthesis.cancel(); }")

/**
 * Google Analytics through gtag.js, which app.html loads with the web stream's id (window.GA_ID). Without an id,
 * nothing is sent and the Settings switch is hidden.
 */
object WebAnalytics {
    val configured: Boolean get() = jsGaId().isNotEmpty()
    fun event(name: String, params: List<Pair<String, Any>>) = jsGaEvent(name, json(params))
    fun userProperty(name: String, value: String?) = jsGaUserProperty(name, value ?: "")
    /** Stops (or restarts) gtag from sending anything at all. */
    fun disable(off: Boolean) = jsGaDisable(off)

    /** The params as a JSON object: numbers and booleans as they are, everything else as text. */
    internal fun json(params: List<Pair<String, Any>>): String = params.joinToString(",", "{", "}") { (k, v) ->
        val value = when (v) {
            is Int, is Long -> v.toString()
            is Double -> if (v.isFinite()) v.toString() else quote(v.toString())
            is Float -> if (v.isFinite()) v.toString() else quote(v.toString())
            is Boolean -> v.toString()
            else -> quote(v.toString())
        }
        "${quote(k)}:$value"
    }

    private fun quote(s: String) = buildString {
        append('"')
        s.forEach { c ->
            when {
                c == '"' -> append("\\\"")
                c == '\\' -> append("\\\\")
                c < ' ' -> append("\\u").append(c.code.toString(16).padStart(4, '0'))
                else -> append(c)
            }
        }
        append('"')
    }
}

private fun jsGaId(): String = js("window.GA_ID || ''")
// try: a stats event must never break the app.
private fun jsGaEvent(name: String, json: String): Unit =
    js("{ try { if (window.gtag && window.GA_ID) window.gtag('event', name, JSON.parse(json)); } catch (e) {} }")
private fun jsGaUserProperty(name: String, value: String): Unit =
    js("{ if (window.gtag && window.GA_ID) { var o = {}; o[name] = value; window.gtag('set', 'user_properties', o); } }")
private fun jsGaDisable(off: Boolean): Unit = js("{ if (window.GA_ID) window['ga-disable-' + window.GA_ID] = off; }")
