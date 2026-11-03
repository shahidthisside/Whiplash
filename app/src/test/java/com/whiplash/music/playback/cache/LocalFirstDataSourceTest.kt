// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.playback.cache

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalFirstDataSourceTest {

    @Test fun phoneFilesAreReadDirectly() {
        listOf("content", "file", "CONTENT", "android.resource", "asset", "data", null).forEach {
            assertTrue("$it should be local", LocalFirstDataSourceFactory.isLocalScheme(it))
        }
    }

    @Test fun streamsAndTheCachePlaceholderGoThroughTheCache() {
        listOf("https", "http", TogglableCacheDataSourceFactory.PLACEHOLDER_SCHEME).forEach {
            assertFalse("$it should use the network chain", LocalFirstDataSourceFactory.isLocalScheme(it))
        }
    }
}
