package org.navgurukul.wordpower.data

import kotlinx.cinterop.BetaInteropApi
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.setValue
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.dispatch_semaphore_create
import platform.darwin.dispatch_semaphore_signal
import platform.darwin.dispatch_semaphore_wait
import platform.darwin.dispatch_time

@OptIn(BetaInteropApi::class)
actual fun httpGet(url: String): String {
    val address = NSURL.URLWithString(url) ?: error("Bad address")
    val req = NSMutableURLRequest.requestWithURL(address).apply {
        setTimeoutInterval(30.0)
        setValue("text/csv,text/plain,*/*", forHTTPHeaderField = "Accept")
    }
    val done = dispatch_semaphore_create(0)
    var body: String? = null
    var problem: String? = null
    // NSURLSession follows redirects itself.
    NSURLSession.sharedSession.dataTaskWithRequest(req) { data, response, error ->
        val code = (response as? NSHTTPURLResponse)?.statusCode?.toInt() ?: 0
        when {
            error != null -> problem = error.localizedDescription
            code != 200 -> problem = "HTTP $code"
            data != null -> body = NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString()
        }
        dispatch_semaphore_signal(done)
    }.resume()
    dispatch_semaphore_wait(done, dispatch_time(DISPATCH_TIME_NOW, 60_000_000_000L))
    return body ?: error(problem ?: "No answer")
}
