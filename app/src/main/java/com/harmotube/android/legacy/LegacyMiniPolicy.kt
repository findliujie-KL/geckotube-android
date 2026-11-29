package com.harmotube.android.legacy

/** Eligibility specific to the obsolete floating browser window. */
object LegacyMiniPolicy {
    fun canEnterInApp(enabled:Boolean,hasSource:Boolean,busy:Boolean,eligible:Boolean,playing:Boolean)=
        enabled && !hasSource && !busy && eligible && playing
}
