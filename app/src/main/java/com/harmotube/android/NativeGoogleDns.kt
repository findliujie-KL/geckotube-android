package com.harmotube.android

import java.net.InetAddress
import java.net.UnknownHostException
import java.time.Duration
import java.util.concurrent.TimeUnit
import okhttp3.Dns
import okhttp3.OkHttpClient
import org.xbill.DNS.ARecord
import org.xbill.DNS.Lookup
import org.xbill.DNS.SimpleResolver
import org.xbill.DNS.Type

/** Native-only direct DNS, with no system resolver fallback. */
object NativeGoogleDns {
    fun client():OkHttpClient {
        val dns=object:Dns { override fun lookup(hostname:String):List<InetAddress> {
            val start=System.nanoTime()
            try {
                val resolver=SimpleResolver("8.8.8.8").apply {setTimeout(Duration.ofSeconds(3))}
                val lookup=Lookup(hostname,Type.A).apply {setResolver(resolver);setCache(null)}
                val addresses=lookup.run()?.mapNotNull {(it as? ARecord)?.address}?.distinct().orEmpty()
                if(addresses.isEmpty())throw UnknownHostException("Direct DNS lookup failed")
                if(BuildConfig.DEBUG)android.util.Log.i("HarmoDns","mode=google_udp event=success elapsed_ms=${(System.nanoTime()-start)/1000000} addresses=${addresses.size}")
                return addresses
            }catch(e:Exception) {
                if(BuildConfig.DEBUG)android.util.Log.i("HarmoDns","mode=google_udp event=error elapsed_ms=${(System.nanoTime()-start)/1000000} category=${if(e is UnknownHostException) "dns" else MediaRequestTrace.category(e)}")
                if(e is UnknownHostException)throw e
                throw UnknownHostException("Direct DNS lookup failed").apply {initCause(e)}
            }
        }}
        return OkHttpClient.Builder().connectTimeout(15,TimeUnit.SECONDS).readTimeout(25,TimeUnit.SECONDS).dns(dns).build()
    }
}
