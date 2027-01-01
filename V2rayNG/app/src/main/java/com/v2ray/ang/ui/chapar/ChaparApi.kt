package com.v2ray.ang.ui.chapar

import com.google.gson.Gson
import com.google.gson.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

/**
 * An error from the Chapar backend. [code] is the backend's `error` value (for example
 * `gmail_only`, `nickname_taken`, `signed_out`), or one of the local codes below.
 */
class ChaparApiException(val code: String, val httpStatus: Int = 0) : Exception(code) {
    companion object {
        /** The request never reached the server (no route, no DNS, connection refused). */
        const val NETWORK = "network"

        /**
         * The connection broke after the request may have reached the server (a timeout or reset while
         * waiting for the answer). The server may have acted on it, for example replaced the key.
         */
        const val NETWORK_AFTER_SEND = "network_after_send"

        /** The TLS connection to the server could not be verified: not "offline", possibly intercepted. */
        const val INSECURE = "insecure"
        const val BAD_RESPONSE = "bad_response"
    }
}

data class SignedIn(val token: String, val nickname: String)

/** The account as the backend reports it (backend/chapar/api.py, `/api/v1/me`). */
data class AccountInfo(
    val nickname: String,
    /** `active`, `over_quota`, or `disabled`. */
    val status: String,
    val usedBytes: Long,
    val quotaBytes: Long,
    /** ISO-8601 instant of the next monthly reset (UTC). */
    val resetsAt: String,
    /** No monthly limit (D-064): [quotaBytes] is then only a stand-in for older apps. */
    val unlimited: Boolean = false,
)

/**
 * The app API (D-042). Blocking calls: run them on Dispatchers.IO. Never logs tokens or responses.
 */
class ChaparApi(
    baseUrl: String,
    private val client: OkHttpClient = defaultClient(),
) {
    private val base = baseUrl.trimEnd('/')
    private val gson = Gson()

    /** For [status]: the user waits for a word, so this gives up long before a Connect would. */
    private val quickClient = client.newBuilder()
        .connectTimeout(STATUS_SECONDS, TimeUnit.SECONDS)
        .callTimeout(STATUS_SECONDS, TimeUnit.SECONDS)
        .build()

    val isConfigured: Boolean get() = base.startsWith("https://")

    fun signIn(idToken: String, nickname: String?): SignedIn {
        val body = JsonObject().apply {
            addProperty("id_token", idToken)
            if (nickname != null) addProperty("nickname", nickname)
        }
        val json = call(post("/api/v1/auth/google", body.toString(), token = null))
        return SignedIn(json.string("token"), json.string("nickname"))
    }

    fun account(token: String): AccountInfo {
        val json = call(Request.Builder().url(url("/api/v1/me")).bearer(token).get().build())
        return AccountInfo(
            nickname = json.string("nickname"),
            status = json.string("status"),
            usedBytes = json.long("used_bytes"),
            quotaBytes = json.long("quota_bytes"),
            resetsAt = json.string("resets_at"),
            unlimited = json.get("unlimited")?.takeIf { it.isJsonPrimitive }?.asBoolean ?: false,
        )
    }

    /**
     * A new key for this account as share-link lines, one per mode (D-043). The server cancels the
     * previous key at the same moment, so a copied link stops working on the next Connect.
     */
    fun connect(token: String): String = execute(post("/api/v1/connect", "", token)) { it.limitedBody() }

    /** A message to the admin (D-056): [kind] is FeedbackKind.code; [report] only if the user chose to attach it. */
    fun sendFeedback(token: String, kind: String, message: String, report: String?) {
        val body = JsonObject().apply {
            addProperty("kind", kind)
            addProperty("message", message)
            if (report != null) addProperty("report", report)
        }
        execute(post("/api/v1/feedback", body.toString(), token)) { }
    }

    /** The website's newest version if it is newer than [installed] (D-086), else null. Sends nothing about the user. */
    fun newerVersion(installed: String, abis: List<String>): AppUpdate? =
        ChaparUpdate.parse(execute(Request.Builder().url(url("/version.json")).get().build()) { it.limitedBody() }, installed, base, abis)

    /** What the server says about itself (D-089); UNREACHABLE when it does not answer. Sends nothing about the user. */
    fun status(): ServerStatus = try {
        val request = Request.Builder().url(url("/api/v1/status")).get().build()
        ServerStatus.fromWord(call(request, quickClient).string("state"))
    } catch (e: ChaparApiException) {
        when {
            e.code == ChaparApiException.NETWORK || e.code == ChaparApiException.NETWORK_AFTER_SEND -> ServerStatus.UNREACHABLE
            e.httpStatus >= 500 -> ServerStatus.UNREACHABLE // the web server is up, the service behind it is not
            else -> ServerStatus.UNKNOWN // a server without this answer, or a network that answers in its place
        }
    }

    fun logout(token: String) {
        execute(post("/api/v1/logout", "", token)) { }
    }

    fun deleteAccount(token: String) {
        execute(Request.Builder().url(url("/api/v1/me")).bearer(token).delete().build()) { }
    }

    private fun post(path: String, json: String, token: String?): Request =
        Request.Builder().url(url(path)).apply { if (token != null) bearer(token) }
            .post(json.toRequestBody(JSON)).build()

    /** Checked before OkHttp parses the URL, which throws on a missing scheme. */
    private fun url(path: String): String {
        if (!isConfigured) throw ChaparApiException(ChaparApiException.NETWORK)
        return "$base$path"
    }

    private fun Request.Builder.bearer(token: String) = header("Authorization", "Bearer $token")

    private fun call(request: Request, by: OkHttpClient = client): JsonObject = execute(request, by) { response ->
        gson.fromJson(response.limitedBody(), JsonObject::class.java)
            ?: throw ChaparApiException(ChaparApiException.BAD_RESPONSE, response.code)
    }

    /** Every answer of this API is a few hundred bytes; a larger one is not from it and is never read whole. */
    private fun Response.limitedBody(): String {
        val source = body.source()
        if (source.request(MAX_BODY_BYTES + 1)) throw ChaparApiException(ChaparApiException.BAD_RESPONSE, code)
        return source.buffer.readUtf8()
    }

    /**
     * Runs [request] and [onSuccess]. Every failure becomes a [ChaparApiException]: reading the body can fail
     * after the headers arrived, and a malformed answer must never crash the app.
     */
    private fun <T> execute(request: Request, by: OkHttpClient = client, onSuccess: (Response) -> T): T {
        val response = try {
            by.newCall(request).execute()
        } catch (e: IOException) {
            throw ChaparApiException(classify(e))
        }
        try {
            response.use {
                if (it.isSuccessful) return onSuccess(it)
                val code = runCatching {
                    gson.fromJson(it.limitedBody(), JsonObject::class.java)?.get("error")?.asString
                }.getOrNull()
                throw ChaparApiException(code ?: ChaparApiException.BAD_RESPONSE, it.code)
            }
        } catch (e: ChaparApiException) {
            throw e
        } catch (e: IOException) {
            throw ChaparApiException(ChaparApiException.NETWORK_AFTER_SEND, response.code)
        } catch (e: RuntimeException) { // JSON, number, or state errors in a malformed answer
            throw ChaparApiException(ChaparApiException.BAD_RESPONSE, response.code)
        }
    }

    private fun JsonObject.string(name: String): String =
        get(name)?.takeIf { it.isJsonPrimitive }?.asString ?: throw ChaparApiException(ChaparApiException.BAD_RESPONSE)

    // These run after execute() returned, so a parse error must become a ChaparApiException here: a raw
    // NumberFormatException would escape the callers and crash the app on every resume.
    private fun JsonObject.long(name: String): Long =
        get(name)?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asLong }.getOrNull() }
            ?: throw ChaparApiException(ChaparApiException.BAD_RESPONSE)

    companion object {
        private val JSON = "application/json".toMediaType()
        private const val MAX_BODY_BYTES = 64L * 1024
        private const val STATUS_SECONDS = 6L

        /** Only failures that happen before anything was sent count as "offline" ([ChaparApiException.NETWORK]). */
        internal fun classify(e: IOException): String = when (e) {
            is UnknownHostException, is ConnectException, is NoRouteToHostException -> ChaparApiException.NETWORK
            is SSLException -> ChaparApiException.INSECURE
            else -> ChaparApiException.NETWORK_AFTER_SEND
        }

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .callTimeout(40, TimeUnit.SECONDS)
            // The API never redirects; following one could send the session token somewhere else.
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }
}
