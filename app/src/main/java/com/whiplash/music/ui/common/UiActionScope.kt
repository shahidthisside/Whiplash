// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.common

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * For work a menu or dialog starts and that must finish after it closes
 * (loading an album's songs, removing downloads). rememberCoroutineScope()
 * is cancelled the moment its sheet leaves the screen, which silently
 * dropped these actions.
 */
internal object UiActionScope {
    // A failed save or delete (disk full, say) says so instead of closing the app.
    private val onError = kotlinx.coroutines.CoroutineExceptionHandler { _, e ->
        android.util.Log.w("UiActionScope", "Action failed", e)
        ToastController.show("Something went wrong. Try again")
    }

    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + onError)
}
