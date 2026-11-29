package com.harmotube.android
import org.junit.Assert.*
import org.junit.Test
class BrowserImmersivePolicyTest {
    @Test fun fullscreenRecoveryYieldsToOtherPresentationOwners(){
        assertTrue(BrowserUiPolicy.browserImmersive(true,true,false,false,false))
        assertFalse(BrowserUiPolicy.browserImmersive(false,true,false,false,false))
        assertFalse(BrowserUiPolicy.browserImmersive(true,false,false,false,false))
        assertFalse(BrowserUiPolicy.browserImmersive(true,true,true,false,false))
        assertFalse(BrowserUiPolicy.browserImmersive(true,true,false,true,false))
        assertFalse(BrowserUiPolicy.browserImmersive(true,true,false,false,true))
    }
}
