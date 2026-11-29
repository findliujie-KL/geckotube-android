package com.harmotube.android
import org.junit.Assert.*
import org.junit.Test
class PipDragGestureTest {
 @Test fun siteCancelPrecedesFullDragAndCommitWaitsForRelease(){val p=PipDragGesture(16f,80f);p.begin(0f,0f);assertFalse(p.move(0f,10f));assertTrue(p.move(0f,20f));assertTrue(p.claimed);assertFalse(p.move(0f,100f));assertTrue(p.release(0f,100f,false));assertFalse(p.claimed)}
 @Test fun partialAndReversedDragsDoNotCommit(){val p=PipDragGesture(16f,80f);p.begin(0f,0f);p.move(0f,20f);assertFalse(p.release(0f,30f,false));p.begin(0f,0f);p.move(0f,120f);assertFalse(p.release(0f,20f,false))}
 @Test fun systemCancelAndMultiTouchInvalidateAdmission(){val p=PipDragGesture(16f,80f);p.begin(0f,0f);p.move(0f,100f);assertFalse(p.release(0f,100f,true));p.begin(0f,0f);p.move(0f,100f);p.invalidate();assertFalse(p.release(0f,100f,false))}
 @Test fun horizontalAndUpwardMotionRemainSiteGestures(){val p=PipDragGesture(16f,80f);p.begin(0f,0f);assertFalse(p.move(100f,20f));assertFalse(p.move(0f,-100f));assertFalse(p.release(0f,-100f,false))}
 @Test fun staleReleaseCannotCommitTwice(){val p=PipDragGesture(16f,80f);p.begin(0f,0f);p.move(0f,100f);assertTrue(p.release(0f,100f,false));assertFalse(p.release(0f,100f,false))}
}
