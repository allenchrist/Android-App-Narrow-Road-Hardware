package com.example.smartvehicledashboard.core

import com.example.smartvehicledashboard.AppConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** A request failed: [message] is short and readable, for the screen. */
class HttpException(message: String) : IOException(message)

/**
 * One HTTP client for the whole app: the vehicle server, place search and
 * routing all share its connections. Every call runs on the IO dispatcher.
 */
object Http {

    private val JSON = "application/json; charset=utf-8".toMediaType()

    val client: OkHttpClient = OkHttpClient.Builder()
        // A sleeping free server can take a while to wake up
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor { chain ->
            val request = chain.request()
            val builder = request.newBuilder().header("User-Agent", AppConfig.USER_AGENT)
            // JSON unless the caller asked for something else (the update download)
            if (request.header("Accept") == null) builder.header("Accept", "application/json")
            chain.proceed(builder.build())
        }
        .build()

    /** GET [url] and return its JSON body. Throws [HttpException] on any failure. */
    suspend fun getJson(url: String, headers: Map<String, String> = emptyMap()): JSONObject =
        execute(Request.Builder().url(url).get().apply { headers.forEach { (k, v) -> header(k, v) } }.build())

    /** POST [body] as JSON to [url] and return the JSON reply. Throws [HttpException] on any failure. */
    suspend fun postJson(url: String, body: JSONObject, headers: Map<String, String> = emptyMap()): JSONObject =
        execute(
            Request.Builder().url(url)
                .post(body.toString().toRequestBody(JSON))
                .apply { headers.forEach { (k, v) -> header(k, v) } }
                .build()
        )

    private suspend fun execute(request: Request): JSONObject = withContext(Dispatchers.IO) {
        try {
            client.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                val json = text.takeIf { it.isNotBlank() }
                    ?.let { runCatching { JSONObject(it) }.getOrNull() }
                if (!response.isSuccessful) {
                    // Servers usually explain themselves in "message"
                    val reason = json?.optString("message").orEmpty()
                    throw HttpException(reason.ifBlank { "Server error ${response.code}" })
                }
                json ?: throw HttpException("The server sent an empty or invalid reply")
            }
        } catch (e: HttpException) {
            throw e
        } catch (e: IOException) {
            throw HttpException(e.message?.let { "No connection ($it)" } ?: "No connection")
        }
    }
}
