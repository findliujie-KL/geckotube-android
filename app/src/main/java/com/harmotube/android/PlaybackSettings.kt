package com.harmotube.android

import android.content.SharedPreferences

/** Canonical choices project atomically onto the existing player preference contracts.
 * No player, load-control, stream or PiP startup policy lives here.
 */
class PlaybackSettings(private val prefs:SharedPreferences) {
 private val nativeKey="playback_native_mode"
 private val leavingKey="playback_leaving_mode"
 val nativeMode get()=PlaybackSettingsPolicy.Native.entries.firstOrNull {it.name==prefs.getString(nativeKey,null)}
  ?: PlaybackSettingsPolicy.migrateNative(prefs.getBoolean("native_hdr",true),prefs.getBoolean("native_sdr_test",prefs.all.isNotEmpty()))
 val leavingMode get()=PlaybackSettingsPolicy.Leaving.entries.firstOrNull {it.name==prefs.getString(leavingKey,null)}
  ?: PlaybackSettingsPolicy.migrateLeaving(prefs.getBoolean("browser_pip",true),prefs.getBoolean("native_pip",true),prefs.getBoolean("background_audio",true),prefs.getBoolean("native_background",true))
 fun initialize(){write(nativeMode,leavingMode)}
 fun native(mode:PlaybackSettingsPolicy.Native){write(mode,leavingMode)}
 fun leaving(mode:PlaybackSettingsPolicy.Leaving){write(nativeMode,mode)}
 private fun write(native:PlaybackSettingsPolicy.Native,leaving:PlaybackSettingsPolicy.Leaving){
  val flags=PlaybackSettingsPolicy.nativeFlags(native)
  prefs.edit().putString(nativeKey,native.name).putString(leavingKey,leaving.name)
   .putBoolean("native_hdr",flags.first).putBoolean("native_sdr_test",flags.second)
   .putBoolean("browser_pip",leaving.pip).putBoolean("native_pip",leaving.pip)
   .putBoolean("background_audio",leaving.audio).putBoolean("native_background",leaving.audio)
   .putBoolean("gecko_clone_pip",true).putBoolean("inline_native",true)
   .putBoolean(LegacyMiniIntegration.PREFERENCE,false).apply()
 }
}
