package dev.benderapps.oralboardsai.data

import dev.benderapps.oralboardsai.BuildConfig
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONException
import org.json.JSONObject

/** A Parse Server error (`{"code": ..., "error": "..."}`) or a transport failure. */
class ParseException(
    val code: Int,
    override val message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    companion object {
        const val OBJECT_NOT_FOUND = 101
        const val CONNECTION_FAILED = 100
        const val EMAIL_NOT_FOUND = 205
        const val INVALID_SESSION_TOKEN = 209
    }
}

/** One Parse server and the keys the app uses to reach it. */
data class ParseBackend(val appId: String, val clientKey: String, val serverUrl: String) {
    val isConfigured: Boolean
        get() = appId.isNotEmpty() && clientKey.isNotEmpty() && serverUrl.isNotEmpty()

    companion object {
        /** Individual users. */
        val Consumer = ParseBackend(
            BuildConfig.PARSE_APP_ID, BuildConfig.PARSE_CLIENT_KEY, BuildConfig.PARSE_SERVER_URL,
        )

        /** Residents enrolled by their program. */
        val Program = ParseBackend(
            BuildConfig.INSTITUTION_APP_ID, BuildConfig.INSTITUTION_CLIENT_KEY,
            BuildConfig.INSTITUTION_SERVER_URL,
        )
    }
}

/**
 * Minimal Parse REST client, so the app doesn't need the full SDK. Calls go to
 * the consumer backend unless another one is named.
 */
object ParseClient {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        // submitOralResponse waits on an LLM round trip.
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    /** Calls a Cloud Code function and returns its `result` object. */
    suspend fun callFunction(
        name: String,
        params: JSONObject,
        backend: ParseBackend = ParseBackend.Consumer,
        sessionToken: String? = null,
    ): JSONObject =
        post("functions/$name", params, backend, sessionToken).optJSONObject("result") ?: JSONObject()

    /** For functions that return a list, or nothing: the raw `result` value. */
    suspend fun callFunctionResult(
        name: String,
        params: JSONObject,
        backend: ParseBackend,
        sessionToken: String?,
    ): Any? = post("functions/$name", params, backend, sessionToken).opt("result")

    /** Posts to a REST path such as `login` and returns the whole response. */
    suspend fun post(
        path: String,
        params: JSONObject,
        backend: ParseBackend,
        sessionToken: String? = null,
        headers: Map<String, String> = emptyMap(),
    ): JSONObject =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(backend.serverUrl.trimEnd('/') + "/" + path)
                .header("X-Parse-Application-Id", backend.appId)
                .header("X-Parse-Client-Key", backend.clientKey)
                .apply {
                    sessionToken?.let { header("X-Parse-Session-Token", it) }
                    headers.forEach { (name, value) -> header(name, value) }
                }
                .post(params.toString().toRequestBody(jsonMediaType))
                .build()

            try {
                http.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    val json = try {
                        JSONObject(body)
                    } catch (e: JSONException) {
                        throw ParseException(
                            code = response.code,
                            message = "Unexpected server response (HTTP ${response.code})",
                            cause = e,
                        )
                    }

                    if (!response.isSuccessful || json.has("error")) {
                        throw ParseException(
                            code = json.optInt("code", response.code),
                            message = json.optString("error", "HTTP ${response.code}"),
                        )
                    }

                    json
                }
            } catch (e: IOException) {
                throw ParseException(
                    code = ParseException.CONNECTION_FAILED,
                    message = e.message ?: "Network connection failed",
                    cause = e,
                )
            }
        }
}

/**
 * Whether a failure looks like a transient network/server problem worth one
 * automatic retry, as opposed to a deterministic request error.
 */
fun Throwable.isTransientRequestFailure(): Boolean {
    if (this is java.io.IOException) return true
    if (this is ParseException && code == ParseException.CONNECTION_FAILED) return true

    val text = (message ?: "").lowercase()
    return listOf(
        "timed out", "timeout", "network", "connection", "offline", "internet",
        "temporarily unavailable", "internal server error", "bad gateway",
        "service unavailable", "gateway timeout", "500", "502", "503", "504",
    ).any { text.contains(it) }
}
