package com.harmotube.android

import mozilla.components.feature.media.service.AbstractMediaSessionService

/** Mozilla browser media service; native HDR uses NativePlaybackService. */
class GeckoMediaService : AbstractMediaSessionService() {
    private val app get() = application as HarmoApplication
    override val store get() = app.store
    override val crashReporter = null
    override val notificationsDelegate get() = app.notifications
}
