package com.harmotube.android

import android.widget.FrameLayout
import kotlinx.coroutines.CoroutineScope
import mozilla.components.feature.session.SessionFeature
import org.json.JSONObject

/** Sole construction/state/settings boundary for the optional legacy floating player.
 * Retiring it means returning Disabled, disabling this gate and removing legacy/.
 * Never clear retainedHome or current PiP state here.
 */
class LegacyMiniIntegration(private val app:HarmoApplication) {
    companion object { const val PREFERENCE="browser_miniplayer" }
    val enabled get()=!app.retainedHome.enabled && app.getSharedPreferences("settings",0).getBoolean(PREFERENCE,false)
    var source:String?=null
    var video:String?=null
    var watch:String?=null
    var browse:String?=null
    var onNavigate:((String,String)->Boolean)?=null
    /** Called only after HdrBridge has verified the message origin and associated tab. */
    fun handleNavigation(tabId:String,url:String,message:JSONObject,reply:(JSONObject)->Unit):Boolean {
        if(message.optString("type")!="mini-browse")return false
        val destination=message.optString("url")
        val accepted=tabId==app.store.state.selectedTabId && HdrBridge.videoId(url)==message.optString("id") &&
            enabled && app.hdr.browserPipEligible(tabId) && HdrBridge.trusted(destination) && HdrBridge.videoId(destination).isBlank() &&
            onNavigate?.invoke(tabId,destination)==true
        runCatching {reply(JSONObject().put("type","mini").put("id",message.optString("id")).put("action","browse-result")
            .put("token",message.optString("token").take(100)).put("accepted",accepted))}
        return true
    }
    fun visible(ids:List<String>)=BrowserPlaybackPolicy.visibleIds(ids,watch,browse,source!=null)
    fun create(activity:MainActivity,frame:FrameLayout,session:SessionFeature,scope:CoroutineScope,changed:()->Unit):LegacyMiniPlayer =
        LegacyMiniPlayer.Disabled
}
