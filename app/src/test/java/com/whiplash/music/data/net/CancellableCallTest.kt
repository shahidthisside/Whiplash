// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class CancellableCallTest {

    @Test fun cancellingTheCoroutineCancelsTheCall() = runBlocking {
        val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            // A slow server: waits until the call is cancelled.
            // Bounded so a broken helper fails the test instead of hanging it.
            val until = System.currentTimeMillis() + 5_000
            while (!chain.call().isCanceled() && System.currentTimeMillis() < until) Thread.sleep(10)
            throw IOException("Canceled")
        }).build()
        val call = client.newCall(Request.Builder().url("https://example.invalid/").build())
        val started = System.currentTimeMillis()
        var thrown: Throwable? = null
        val job = launch { try { call.executeCancellable { it.code } } catch (e: Throwable) { thrown = e } }
        delay(200)
        job.cancel()
        job.join()
        assertTrue(call.isCanceled())
        // Comes back as a cancel, not as a network error.
        assertTrue(thrown is kotlinx.coroutines.CancellationException)
        assertTrue(System.currentTimeMillis() - started < 3_000)
    }

    @Test fun aNormalCallReturnsItsResponse() = runBlocking {
        val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body("hi".toResponseBody()).build()
        }).build()
        val body = withContext(Dispatchers.IO) {
            client.newCall(Request.Builder().url("https://example.invalid/").build()).executeCancellable { it.body.string() }
        }
        assertEquals("hi", body)
    }
}
