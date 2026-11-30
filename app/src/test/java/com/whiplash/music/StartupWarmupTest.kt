// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music

import com.whiplash.music.ui.home.QuickPicksRefreshPolicy.Decision
import com.whiplash.music.ui.home.QuickPicksRefreshPolicy.Network
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StartupWarmupTest {

    @Test fun searchesRunOnWifiWhenHomeWillRebuild() {
        assertTrue(StartupWarmup.warmSearches(Network.UNMETERED, Decision.REFRESH))
    }

    @Test fun keptListNeedsNoSearches() {
        assertFalse(StartupWarmup.warmSearches(Network.UNMETERED, Decision.KEEP))
    }

    @Test fun mobileDataSkipsSearchesHomeWillRunAnyway() {
        assertFalse(StartupWarmup.warmSearches(Network.METERED, Decision.REFRESH))
    }

    @Test fun offlineSkipsSearches() {
        assertFalse(StartupWarmup.warmSearches(Network.OFFLINE, Decision.WAIT_FOR_NETWORK))
    }
}
