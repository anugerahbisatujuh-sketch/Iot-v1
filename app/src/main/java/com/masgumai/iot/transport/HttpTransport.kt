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
    private val soap12MediaType = "application/soap+xml; charset=utf-8".toMediaType()
    private val soap11MediaType = "text/xml; charset=utf-8".toMediaType()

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

    suspend fun postXml(
        url: String,
        xmlBody: String,
        soapAction: String? = null,
        useSoap12: Boolean = true,
        headers: Map<String, String> = emptyMap()
    ): Result<HttpResponseData> = withContext(Dispatchers.IO) {
        runCatching {
            val mediaType = if (useSoap12) {
                if (!soapAction.isNullOrBlank()) {
                    "application/soap+xml; charset=utf-8; action=\"$soapAction\"".toMediaType()
                } else {
                    soap12MediaType
                }
            } else {
                soap11MediaType
            }
            val builder = Request.Builder()
                .url(url)
                .post(xmlBody.toRequestBody(mediaType))
            if (!useSoap12 && !soapAction.isNullOrBlank()) {
                builder.addHeader("SOAPAction", "\"$soapAction\"")
            }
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
