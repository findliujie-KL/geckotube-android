package com.harmotube.android

import org.junit.Assert.*
import org.junit.Test

class LegacyMiniDisabledTest {
    @Test fun retirementAdapterCannotCaptureOrStartPlayback() {
        val feature=LegacyMiniPlayer.Disabled
        assertNull(feature.source)
        assertFalse(feature.playing)
        assertFalse(feature.canEnter())
        assertFalse(feature.enter())
        assertFalse(feature.openFromFeed("feed","https://m.youtube.com/watch?v=abcdefghijk"))
        assertFalse(feature.returnToFeed())
        assertNull(feature.geckoSession())
        feature.start();feature.reconcile();feature.settingsChanged();feature.expand()
        feature.close();feature.closeLinkedTab("feed");feature.playing("watch");feature.stop()
        assertNull(feature.source)
    }
}
