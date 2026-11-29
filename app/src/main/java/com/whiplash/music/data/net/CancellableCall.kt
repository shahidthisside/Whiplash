// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.net

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Runs the call and hands its response to [read] (which reads the body),
 * closing it afterwards. Cancelling the calling coroutine cancels the
 * request at any point, including mid-body, so leaving a screen or
 * cancelling an import frees the thread at once instead of when the
 * call's timeout runs out. A cancel comes back as a cancel, not as an
 * [IOException].
 */
suspend fun <T> Call.executeCancellable(read: (Response) -> T): T = coroutineScope {
    val call = this@executeCancellable
    val finished = AtomicBoolean(false)
    // Started at once and parked; it's cancelled the moment the caller is,
    // while the blocking work below is still running.
    val watcher = launch(start = CoroutineStart.UNDISPATCHED) {
        try {
            awaitCancellation()
        } finally {
            if (!finished.get()) call.cancel()
        }
    }
    try {
        withContext(Dispatchers.IO) {
            try {
                // Read inside, so the response is always closed here, even
                // if the caller was cancelled the moment it arrived.
                call.execute().use(read)
            } catch (e: IOException) {
                // OkHttp reports its own cancel as IOException("Canceled").
                ensureActive()
                throw e
            }
        }
    } finally {
        finished.set(true)
        watcher.cancel()
    }
}
