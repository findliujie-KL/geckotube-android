package com.harmotube.android

import android.net.Uri
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.*
import java.io.EOFException
import java.io.IOException

/** Give Media3 a finite tail length; it emits Range without changing signed URLs. */
@UnstableApi
class BoundedMediaDataSource(private val upstream:DataSource,private val total:Long,
 private val report:(Evidence)->Unit={}):DataSource {
 data class Evidence(val known:Boolean,val bounded:Boolean,val requestedBytes:Long,val response:Int,val verified:Boolean)
 class Factory(private val upstream:DataSource.Factory,private val total:Long,
  private val report:(Evidence)->Unit={}):DataSource.Factory {
  override fun createDataSource():DataSource=BoundedMediaDataSource(upstream.createDataSource(),total,report)
 }
 private var opened=false
 private var remaining=-1L
 private var uri:Uri?=null
 override fun addTransferListener(listener:TransferListener){upstream.addTransferListener(listener)}
 override fun getUri():Uri?=if(opened)upstream.uri ?: uri else uri
 override fun getResponseHeaders():Map<String,List<String>> = if(opened)upstream.responseHeaders else emptyMap()
 override fun open(dataSpec:DataSpec):Long {
  check(!opened);uri=dataSpec.uri
  val planned=try{if(dataSpec.httpMethod==DataSpec.HTTP_METHOD_GET)MediaRangeBounds.length(total,dataSpec.position,dataSpec.length) else dataSpec.length}
   catch(_:IllegalArgumentException){throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)}
  remaining=planned
  if(planned==0L)return 0
  val bounded=planned>0 && dataSpec.httpMethod==DataSpec.HTTP_METHOD_GET
  val request=if(bounded)dataSpec.buildUpon().setLength(planned).setFlags(dataSpec.flags and DataSpec.FLAG_ALLOW_GZIP.inv()).build() else dataSpec
  opened=true
  try {
   val actual=upstream.open(request)
   val code=(upstream as? HttpDataSource)?.responseCode ?: 0
   val contentRange=upstream.responseHeaders.entries.firstOrNull {it.key.equals("Content-Range",true)}?.value?.firstOrNull()
   val verified=bounded && code==206 && MediaRangeBounds.matches(contentRange,dataSpec.position,planned,total)
   runCatching {report(Evidence(total>0,bounded,planned,code,verified))}
   if(bounded && code==206 && !verified)throw IOException("Unexpected media byte range.")
   if(remaining<0)remaining=actual
   return if(planned>0)planned else actual
  }catch(e:Exception){runCatching {upstream.close()};opened=false;throw e}
 }
 override fun read(buffer:ByteArray,offset:Int,length:Int):Int {
  if(length==0)return 0
  if(!opened || remaining==0L)return -1
  val count=upstream.read(buffer,offset,if(remaining<0)length else minOf(length.toLong(),remaining).toInt())
  if(count<0 && remaining>0)throw EOFException("Media range ended early.")
  if(count>0 && remaining>0)remaining-=count
  return count
 }
 override fun close(){try{if(opened)upstream.close()}finally{opened=false;remaining=0}}
}
