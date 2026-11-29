package com.harmotube.android

import java.io.EOFException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.net.ConnectException
import javax.net.ssl.SSLException

/** Fixed-schema diagnostics. No URLs, headers, titles, exception messages or credentials. */
class MediaRequestTrace(private val now:()->Long,private val emit:(String)->Unit) {
 private var start=0L;private var opened=0L;private var bytes=0L;private var first=false;private var active=false
 private fun log(value:String){runCatching {emit(value)}}
 fun begin(position:Long,length:Long){start=now();opened=start;bytes=0;first=false;active=true;log("stage=open_start position=$position requested_bytes=$length")}
 fun ready(length:Long){opened=now();log("stage=open_ready open_ms=${opened-start} available_bytes=$length")}
 fun received(count:Int){if(count<=0)return;bytes+=count;if(!first){first=true;log("stage=first_byte elapsed_ms=${now()-start} after_open_ms=${now()-opened}")}}
 fun error(stage:String,error:Throwable){log("stage=$stage elapsed_ms=${now()-start} bytes=$bytes category=${category(error)}")}
 fun end(){if(active){log("stage=close elapsed_ms=${now()-start} bytes=$bytes first_byte=$first");active=false}}
 companion object {
  fun category(error:Throwable):String {
   var cause:Throwable?=error
   repeat(8){
    when(cause){
     is UnknownHostException->return "dns"
     is SocketTimeoutException->return "timeout"
     is ConnectException->return "connect"
     is SSLException->return "tls"
     is EOFException->return "early_eof"
    }
    cause=cause?.cause
   }
   return "io_or_other"
  }
 }
}
