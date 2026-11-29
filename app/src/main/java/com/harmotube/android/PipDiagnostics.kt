package com.harmotube.android

/** Only fixed enums, an in-process sequence and elapsed milliseconds may enter PiP logs. */
class PipDiagnostics(private val now:()->Long,private val write:(String)->Unit) {
 enum class Trigger {Drag,Back,Home,Menu,AutoHome}
 enum class Stage {Start,GestureReleased,CancelAcknowledged,HandoffRejected,HandoffTimeout,HandoffCancelled,SourceChanged,RequestSent,PlacementReceived,WindowLaunched,DisplayWatchStarted,DisplayAwaitingAttach,DisplayZeroSize,DisplayStaleRequest,DisplayStaleView,DisplayStaleSession,DisplayWatchStopped,DisplayAttached,DocumentInitialized,EngineReady,AndroidEntered,AndroidExited,AndroidRejected,RequestRejected,MissingPlacement,InvalidPlacement,DisplayMissing,DocumentMissing,WindowFailed,DisplayFailed,TimeoutPlacement,TimeoutDisplay,TimeoutEngine,Closed,ClosedPaused}
 data class Attempt internal constructor(val number:Long,val trigger:Trigger,val started:Long)
 private var sequence=0L
 fun begin(trigger:Trigger)=Attempt(++sequence,trigger,now()).also {record(it,Stage.Start)}
 fun record(attempt:Attempt,stage:Stage){write("request=${attempt.number} trigger=${attempt.trigger.name} stage=${stage.name} elapsedMs=${(now()-attempt.started).coerceAtLeast(0)}")}
}
