package com.harmotube.android

import android.content.SharedPreferences
import java.lang.reflect.Proxy
import org.junit.Assert.*
import org.junit.Test

class PlaybackSettingsTest {
 private fun storage(values:MutableMap<String,Any>):SharedPreferences {
  val pending=mutableMapOf<String,Any>()
  val editor=Proxy.newProxyInstance(SharedPreferences.Editor::class.java.classLoader,arrayOf(SharedPreferences.Editor::class.java)){proxy,method,args ->
   when(method.name){
    "putBoolean","putString" -> {pending[args!![0] as String]=args[1];proxy}
    "apply" -> {values.putAll(pending);pending.clear();null}
    else -> error(method.name)
   }
  } as SharedPreferences.Editor
  return Proxy.newProxyInstance(SharedPreferences::class.java.classLoader,arrayOf(SharedPreferences::class.java)){_,method,args ->
   when(method.name){
    "getAll" -> values.toMap()
    "getBoolean","getString" -> values[args!![0]] ?: args[1]
    "edit" -> editor
    else -> error(method.name)
   }
  } as SharedPreferences
 }
 @Test fun freshInstallUsesHdrAndPip(){
  val values=mutableMapOf<String,Any>();val settings=PlaybackSettings(storage(values));settings.initialize()
  assertEquals(PlaybackSettingsPolicy.Native.HDR,settings.nativeMode)
  assertEquals(PlaybackSettingsPolicy.Leaving.PIP,settings.leavingMode)
  assertEquals(false,values["native_sdr_test"])
 }
 @Test fun existingTestBuildAndUnrelatedChoicesSurvive(){
  val values=mutableMapOf<String,Any>("native_hdr" to true,"signed_out_background" to false,"native_height" to 1440)
  val settings=PlaybackSettings(storage(values));settings.initialize()
  assertEquals(PlaybackSettingsPolicy.Native.ALL,settings.nativeMode)
  assertEquals(false,values["signed_out_background"]);assertEquals(1440,values["native_height"])
  assertEquals(true,values["inline_native"]);assertEquals(true,values["gecko_clone_pip"])
  assertEquals(false,values["browser_miniplayer"])
 }
 @Test fun everyNativeSelectionProjectsConsistentFlagsAndSurvivesRestart(){
  val values=mutableMapOf<String,Any>();val prefs=storage(values);val settings=PlaybackSettings(prefs)
  for(mode in PlaybackSettingsPolicy.Native.entries){
   settings.native(mode);PlaybackSettings(prefs).initialize()
   assertEquals(mode,settings.nativeMode)
   assertEquals(mode!=PlaybackSettingsPolicy.Native.OFF,values["native_hdr"])
   assertEquals(mode==PlaybackSettingsPolicy.Native.ALL,values["native_sdr_test"])
  }
 }
 @Test fun leavingSelectionAppliesToBothPlayersWithoutErasingExperiment(){
  val values=mutableMapOf<String,Any>("signed_out_background" to true);val settings=PlaybackSettings(storage(values))
  for(mode in PlaybackSettingsPolicy.Leaving.entries){
   settings.leaving(mode);settings.initialize()
   for(key in listOf("native_pip","browser_pip"))assertEquals(mode.pip,values[key])
   for(key in listOf("native_background","background_audio"))assertEquals(mode.audio,values[key])
   assertEquals(true,values["signed_out_background"])
  }
 }
 @Test fun conflictingLegacySettingsMigrateDeterministically(){
  for(bp in listOf(false,true))for(np in listOf(false,true))for(ba in listOf(false,true))for(na in listOf(false,true)){
   val expected=if(bp||np)PlaybackSettingsPolicy.Leaving.PIP else if(ba||na)PlaybackSettingsPolicy.Leaving.AUDIO else PlaybackSettingsPolicy.Leaving.PAUSE
   assertEquals(expected,PlaybackSettingsPolicy.migrateLeaving(bp,np,ba,na))
  }
  assertEquals(PlaybackSettingsPolicy.Native.ALL,PlaybackSettingsPolicy.migrateNative(false,true))
  assertEquals(PlaybackSettingsPolicy.Native.OFF,PlaybackSettingsPolicy.migrateNative(false,false))
 }
}
