package com.harmotube.android

import android.net.Uri
import android.os.SystemClock
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.*
import java.util.concurrent.atomic.AtomicLong

/** Debug-only observer; delegates the same requests, reads and exceptions unchanged. */
@UnstableApi
class DiagnosticMediaDataSource(private val upstream:DataSource,private val track:String,private val sourceId:Long):DataSource {
 companion object {
  private val ids=AtomicLong()
  private val active=java.util.concurrent.ConcurrentHashMap<Long,DiagnosticMediaDataSource>()
  fun reportReads(){active.values.forEach {it.reportRead("sample")}}
 }
 private val reads=MediaReadTrace {SystemClock.elapsedRealtime()}
 private fun reportRead(event:String){runCatching {android.util.Log.i("HarmoRead","track=$track source=$sourceId request=$requestId open_index=$attempt event=$event ${reads.snapshot()}")}}
 private var requestId=0L
 private var attempt=0
 private val trace=MediaRequestTrace({SystemClock.elapsedRealtime()}) {
  android.util.Log.i("HarmoRequest","track=$track source=$sourceId request=$requestId open_index=$attempt $it")
 }
 override fun addTransferListener(listener:TransferListener)=upstream.addTransferListener(listener)
 override fun getUri():Uri?=upstream.uri
 override fun getResponseHeaders():Map<String,List<String>> = upstream.responseHeaders
 override fun open(dataSpec:DataSpec):Long {
  requestId=ids.incrementAndGet();attempt++;trace.begin(dataSpec.position,dataSpec.length);reads.begin();active[requestId]=this
  try {return upstream.open(dataSpec).also {trace.ready(it);reads.ready()}}
  catch(e:Exception){reads.failed();reportRead("open_error");trace.error("open_error",e);throw e}
 }
 override fun read(buffer:ByteArray,offset:Int,length:Int):Int {
  val token=reads.start(length)
  try{return upstream.read(buffer,offset,length).also {reads.finish(token,it);trace.received(it)}}
  catch(e:Exception){reads.failed();reportRead("read_error");trace.error("read_error",e);throw e}
 }
 override fun close(){reportRead("before_close");reads.closing();try{upstream.close()}finally{reads.closed();active.remove(requestId);trace.end()}}
}
