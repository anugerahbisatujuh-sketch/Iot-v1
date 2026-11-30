package com.masgumai.iot.transport

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

data class HttpResponseData(
    val code: Int,
    val body: String
)

@Singleton
class HttpTransport @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun get(
        url: String,
        headers: Map<String, String> = emptyMap()
    ): Result<HttpResponseData> = withContext(Dispatchers.IO) {
        runCatching {
            val builder = Request.Builder().url(url).get()
            headers.forEach { (k, v) -> builder.addHeader(k, v) }
            okHttpClient.newCall(builder.build()).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("HTTP ${response.code}: $text")
                }
                HttpResponseData(response.code, text)
            }
        }
    }

    suspend fun postJson(
        url: String,
        jsonBody: String,
        headers: Map<String, String> = emptyMap()
    ): Result<HttpResponseData> = withContext(Dispatchers.IO) {
        runCatching {
            val builder = Request.Builder()
                .url(url)
                .post(jsonBody.toRequestBody(jsonMediaType))
            headers.forEach { (k, v) -> builder.addHeader(k, v) }
            okHttpClient.newCall(builder.build()).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("HTTP ${response.code}: $text")
                }
                HttpResponseData(response.code, text)
            }
        }
    }

    suspend fun putJson(
        url: String,
        jsonBody: String,
        headers: Map<String, String> = emptyMap()
    ): Result<HttpResponseData> = withContext(Dispatchers.IO) {
        runCatching {
            val builder = Request.Builder()
                .url(url)
                .put(jsonBody.toRequestBody(jsonMediaType))
            headers.forEach { (k, v) -> builder.addHeader(k, v) }
            okHttpClient.newCall(builder.build()).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("HTTP ${response.code}: $text")
                }
                HttpResponseData(response.code, text)
            }
        }
    }
}
