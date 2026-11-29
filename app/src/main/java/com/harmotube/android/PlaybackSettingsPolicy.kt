package com.harmotube.android

/** User choices, independent of Android storage and player implementation. */
object PlaybackSettingsPolicy {
 enum class Native(val label:String) { HDR("HDR videos only"), ALL("All supported videos"), OFF("Never") }
 enum class Leaving(val label:String,val pip:Boolean,val audio:Boolean) {
  PIP("Picture-in-picture",true,true), AUDIO("Audio only",false,true), PAUSE("Pause",false,false)
 }
 fun migrateNative(hdr:Boolean,sdr:Boolean)=if(sdr)Native.ALL else if(hdr)Native.HDR else Native.OFF
 // Conflicting old per-player settings cannot all survive: preserve the enabled capability.
 fun migrateLeaving(browserPip:Boolean,nativePip:Boolean,browserAudio:Boolean,nativeAudio:Boolean)=
  if(browserPip || nativePip)Leaving.PIP else if(browserAudio || nativeAudio)Leaving.AUDIO else Leaving.PAUSE
 fun nativeFlags(mode:Native)=Pair(mode!=Native.OFF,mode==Native.ALL)
}
