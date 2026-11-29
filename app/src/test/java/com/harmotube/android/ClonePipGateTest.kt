package com.harmotube.android
import org.junit.Assert.*
import org.junit.Test
class ClonePipGateTest {
 @Test fun onePlacementAndNoDuplicateRequest(){
  val gate=ClonePipGate();val id=gate.begin()!!
  assertNull(gate.begin());assertFalse(gate.complete(id));assertFalse(gate.place(id,false))
  assertTrue(gate.place(id,true));assertFalse(gate.place(id,true));assertFalse(gate.complete(id));assertFalse(gate.attach(id,0,100));assertTrue(gate.attach(id,100,100));assertFalse(gate.complete(id));assertTrue(gate.initializeDocument(id));assertFalse(gate.initializeDocument(id));assertTrue(gate.complete(id));assertTrue(gate.ready)
 }
 @Test fun lateCallbacksCannotReopenClosedOrReplacedWindow(){
  val gate=ClonePipGate();val old=gate.begin()!!;gate.close()
  assertFalse(gate.place(old,true));assertFalse(gate.complete(old));assertFalse(gate.pending)
  val next=gate.begin()!!;assertNotEquals(old,next);assertFalse(gate.place(old,true));assertTrue(gate.place(next,true));assertFalse(gate.attach(old,100,100));assertTrue(gate.attach(next,100,100));assertFalse(gate.initializeDocument(old));assertTrue(gate.initializeDocument(next));assertTrue(gate.complete(next))
  gate.close();assertFalse(gate.ready);assertFalse(gate.complete(next))
 }
 @Test fun compositorModeWaitsForDrawAndCoalescesEarlyTransitions(){
  val gate=ClonePipGate();val id=gate.begin()!!
  gate.modeChanged(true);assertNull(gate.takeMode());assertFalse(gate.compositorDrawn(id))
  gate.place(id,true);gate.attach(id,100,100);gate.initializeDocument(id);gate.complete(id)
  assertNull(gate.takeMode()) // Engine setup does not prove compositor readiness.
  gate.modeChanged(false);assertTrue(gate.compositorDrawn(id));assertEquals(false,gate.takeMode());assertNull(gate.takeMode())
  gate.modeChanged(true);assertEquals(true,gate.takeMode());assertNull(gate.takeMode())
 }
 @Test fun closedOrReplacedCompositorCannotDeliverOldMode(){
  val gate=ClonePipGate();val old=gate.begin()!!;gate.modeChanged(true);gate.close()
  assertFalse(gate.compositorDrawn(old));assertNull(gate.takeMode())
  val next=gate.begin()!!;gate.place(next,true);gate.attach(next,100,100);gate.initializeDocument(next)
  assertFalse(gate.compositorDrawn(old));assertNull(gate.takeMode())
  gate.modeChanged(true);assertTrue(gate.compositorDrawn(next));assertEquals(true,gate.takeMode())
 }
 @Test fun reattachedDisplayDoesNotReloadInitialDocument(){
  val g=ClonePipGate();val id=g.begin()!!;g.place(id,true);g.attach(id,1080,2340);assertTrue(g.initializeDocument(id));g.complete(id)
  assertTrue(g.attach(id,601,338));assertFalse(g.initializeDocument(id));assertTrue(g.ready)
 }
}
