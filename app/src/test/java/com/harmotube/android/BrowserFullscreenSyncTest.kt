package com.harmotube.android
import org.junit.Assert.*
import org.junit.Test
class BrowserFullscreenSyncTest {
 @Test fun staleFullscreenClearsAfterStableDocumentReports(){
  val p=BrowserFullscreenSync()
  assertNull(p.reconcile("page",false,true,true,0))
  assertNull(p.reconcile("page",false,true,true,500))
  assertEquals(false,p.reconcile("page",false,true,true,1000))
 }
 @Test fun normalTransitionsAndExcludedPresentationsDoNotRepair(){
  val p=BrowserFullscreenSync()
  p.reconcile("page",false,true,true,0)
  assertNull(p.reconcile("page",true,true,true,300))
  assertNull(p.reconcile("page",false,true,true,1000))
  assertNull(p.reconcile("page",false,true,false,2000))
  assertNull(p.reconcile("page",false,true,true,3000))
 }
 @Test fun navigationOrReconnectionRestartsEvidenceWindow(){
  val p=BrowserFullscreenSync()
  p.reconcile("old",false,true,true,0)
  assertNull(p.reconcile("new",false,true,true,1000))
  assertNull(p.reconcile("new",false,true,true,1500))
  assertEquals(false,p.reconcile("new",false,true,true,1800))
 }
 @Test fun missedEntryAlsoReconcilesWithoutRequestingFullscreen(){
  val p=BrowserFullscreenSync()
  assertNull(p.reconcile("page",true,false,true,0))
  assertEquals(true,p.reconcile("page",true,false,true,800))
 }
}
