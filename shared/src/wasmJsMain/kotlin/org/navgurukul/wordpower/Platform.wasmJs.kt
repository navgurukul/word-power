package org.navgurukul.wordpower

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** A browser has one thread: "blocking" work runs on it too, so the web host never does any (no downloads). */
internal actual val ioDispatcher: CoroutineDispatcher = Dispatchers.Default
