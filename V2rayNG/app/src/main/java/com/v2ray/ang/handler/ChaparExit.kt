package com.v2ray.ang.handler

import com.v2ray.ang.AppConfig
import com.v2ray.ang.dto.ExitCountry
import com.v2ray.ang.util.LogUtil
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit

/**
 * Finds the country websites see while the VPN runs (D-080), for the welcome on the home screen.
 *
 * The question goes through the core's local inbound, so only the daemon can ask it: the app itself is kept out
 * of the VPN and would see the phone's real address. It asks Cloudflare's trace page, which sees the VPN server's
 * address and nothing about the user; our own API cannot answer, because the exit blocks our main server.
 * Of the answer only the country is read: never the address, and nothing is stored, logged, or put into the report.
 */
object ChaparExit {
    private const val URL = "https://www.cloudflare.com/cdn-cgi/trace"
    private const val TIMEOUT_SECONDS = 8L
    private const val MAX_ANSWER = 4096L

    private val COUNTRY = Regex("[A-Z]{2}")
    private val UNKNOWN = ExitCountry(null)

    /** Blocking. An answer that cannot be had or read is an empty country, never an error. */
    fun lookUp(): ExitCountry = try {
        val login = Credentials.basic(SettingsManager.getSocksUsername(), SettingsManager.getSocksPassword())
        val client = OkHttpClient.Builder()
            .proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress(AppConfig.LOOPBACK, SettingsManager.getHttpPort())))
            // Only for the local inbound's CONNECT. On the request itself the header would travel to the website.
            .proxyAuthenticator { _, response ->
                if (response.request.header("Proxy-Authorization") != null) null
                else response.request.newBuilder().header("Proxy-Authorization", login).build()
            }
            .callTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .followRedirects(false)
            .build()
        client.newCall(Request.Builder().url(URL).header("Connection", "close").build()).execute().use { response ->
            if (response.isSuccessful) parse(response.peekBody(MAX_ANSWER).string()) else UNKNOWN
        }
    } catch (e: Exception) {
        // The class only: a message could hold an address.
        LogUtil.w(AppConfig.TAG, "ChaparExit: address lookup failed: ${e.javaClass.simpleName}")
        UNKNOWN
    }

    /** The trace page is lines of `name=value`; only `loc` is read. */
    internal fun parse(text: String): ExitCountry {
        val code = text.lines().firstOrNull { it.startsWith("loc=") }?.substringAfter('=')?.trim()
        return ExitCountry(code?.takeIf { COUNTRY.matches(it) && it != "XX" })
    }
}
