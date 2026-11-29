package com.harmotube.android
import org.junit.Assert.*
import org.junit.Test
class MediaRequestTraceTest {
 @Test fun separatesOpeningFromFirstByteAndResetsOnReopen(){
  var now=0L;val logs=mutableListOf<String>();val t=MediaRequestTrace({now}){logs+=it}
  t.begin(0,100);now=19000;t.ready(100);now=19500;t.received(10);t.received(20);t.end();t.end()
  assertTrue(logs.any {it.contains("open_ms=19000")})
  assertTrue(logs.any {it.contains("after_open_ms=500")})
  assertEquals(1,logs.count {it.contains("stage=first_byte")})
  assertEquals(1,logs.count {it.contains("stage=close")})
  assertTrue(logs.last().contains("bytes=30"))
  t.begin(30,70);now=20000;t.error("open_error",java.net.SocketTimeoutException("secret-url"));t.end()
  assertTrue(logs.any {it.contains("category=timeout")});assertFalse(logs.joinToString().contains("secret-url"))
  assertTrue(logs.last().contains("first_byte=false"))
 }
 @Test fun loggingFailureCannotFailPlayback(){
  val t=MediaRequestTrace({0L}){error("logger unavailable")}
  t.begin(0,10);t.ready(10);t.received(1);t.error("read_error",java.io.IOException());t.end()
 }
 @Test fun classifiesWrappedErrorsWithoutMessages(){
  assertEquals("dns",MediaRequestTrace.category(java.io.IOException(java.net.UnknownHostException("private"))))
  assertEquals("tls",MediaRequestTrace.category(javax.net.ssl.SSLException("private")))
 }
}
