package com.harmotube.android
import org.junit.Assert.*
import org.junit.Test
class PipDiagnosticsTest {
 @Test fun fixedSchemaHasOnlySequenceTriggerStageAndElapsed(){var clock=100L;val lines=mutableListOf<String>();val d=PipDiagnostics({clock},lines::add);val a=d.begin(PipDiagnostics.Trigger.Drag);clock=145;d.record(a,PipDiagnostics.Stage.TimeoutEngine);assertEquals("request=1 trigger=Drag stage=TimeoutEngine elapsedMs=45",lines.last());assertTrue(lines.all {it.matches(Regex("request=[0-9]+ trigger=[A-Za-z]+ stage=[A-Za-z]+ elapsedMs=[0-9]+"))})}
 @Test fun attemptIdentityAndStartTimeStayIndependent(){var clock=100L;val lines=mutableListOf<String>();val d=PipDiagnostics({clock},lines::add);val a=d.begin(PipDiagnostics.Trigger.Back);clock=200;val b=d.begin(PipDiagnostics.Trigger.Home);clock=250;d.record(a,PipDiagnostics.Stage.Closed);d.record(b,PipDiagnostics.Stage.PlacementReceived);assertEquals("request=1 trigger=Back stage=Closed elapsedMs=150",lines[2]);assertEquals("request=2 trigger=Home stage=PlacementReceived elapsedMs=50",lines[3])}
}
