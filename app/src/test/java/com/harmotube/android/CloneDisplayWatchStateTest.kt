package com.harmotube.android
import org.junit.Assert.*
import org.junit.Test
class CloneDisplayWatchStateTest {
 private fun poll(s:CloneDisplayWatchState,w:Int=600,h:Int=338,attached:Boolean=true,request:Boolean=true,view:Boolean=true,session:Boolean=true)=s.poll(request,view,session,attached,w,h)
 @Test fun zeroFirstLayoutCanInitializeAfterResize(){val s=CloneDisplayWatchState();assertEquals(CloneDisplayWatchState.Decision.WaitSize,poll(s,0,0));assertEquals(CloneDisplayWatchState.Decision.WaitSize,poll(s,600,0));assertEquals(CloneDisplayWatchState.Decision.Initialize,poll(s));s.finish(true);assertEquals(CloneDisplayWatchState.Decision.Stopped,poll(s,1080,2340))}
 @Test fun detachedViewWaitsForAttachEvenWithOldPositiveBounds(){val s=CloneDisplayWatchState();assertEquals(CloneDisplayWatchState.Decision.WaitAttach,poll(s,attached=false));assertEquals(CloneDisplayWatchState.Decision.Initialize,poll(s));s.finish(true)}
 @Test fun repeatedCallbacksCannotInitializeConcurrentlyOrTwice(){val s=CloneDisplayWatchState();assertEquals(CloneDisplayWatchState.Decision.Initialize,poll(s));assertEquals(CloneDisplayWatchState.Decision.Stopped,poll(s));s.finish(true);assertEquals(CloneDisplayWatchState.Decision.Stopped,poll(s))}
 @Test fun staleRequestViewAndSessionHaveDistinctOutcomes(){assertEquals(CloneDisplayWatchState.Decision.StaleRequest,poll(CloneDisplayWatchState(),request=false));assertEquals(CloneDisplayWatchState.Decision.StaleView,poll(CloneDisplayWatchState(),view=false));assertEquals(CloneDisplayWatchState.Decision.StaleSession,poll(CloneDisplayWatchState(),session=false))}
 @Test fun stoppingDuringPendingLayoutPreventsEveryLateCallback(){val s=CloneDisplayWatchState();assertEquals(CloneDisplayWatchState.Decision.WaitSize,poll(s,0,0));s.stop();s.finish(false);assertEquals(CloneDisplayWatchState.Decision.Stopped,poll(s));assertEquals(CloneDisplayWatchState.Decision.Stopped,poll(s,attached=false))}
 @Test fun transientRejectedInitializationCanRetryButClosedOneCannot(){val s=CloneDisplayWatchState();assertEquals(CloneDisplayWatchState.Decision.Initialize,poll(s));s.finish(false);assertEquals(CloneDisplayWatchState.Decision.Initialize,poll(s));s.stop();s.finish(false);assertEquals(CloneDisplayWatchState.Decision.Stopped,poll(s))}
}
