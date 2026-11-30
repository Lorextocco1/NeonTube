package com.example.newpipe

import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

class OkHttpDownloader : Downloader() {
    private val client: OkHttpClient = OkHttpClient.Builder()
        .readTimeout(25, TimeUnit.SECONDS)
        .connectTimeout(20, TimeUnit.SECONDS)
        .callTimeout(35, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    @Throws(IOException::class)
    override fun execute(request: Request): Response {
        val httpMethod = request.httpMethod()
        val url = request.url()
        val headers = request.headers()
        val dataToSend = request.dataToSend()

        val requestBuilder = okhttp3.Request.Builder()
            .url(url)

        headers.forEach { (key, list) ->
            list.forEach { value ->
                requestBuilder.addHeader(key, value)
            }
        }

        val requestBody = if (dataToSend != null) {
            okhttp3.RequestBody.create(null, dataToSend)
        } else {
            null
        }

        when (httpMethod) {
            "GET" -> requestBuilder.get()
            "POST" -> requestBuilder.post(requestBody ?: okhttp3.internal.EMPTY_REQUEST)
            "HEAD" -> requestBuilder.head()
            "DELETE" -> requestBuilder.delete(requestBody)
            "PUT" -> requestBuilder.put(requestBody ?: okhttp3.internal.EMPTY_REQUEST)
        }

        val response = client.newCall(requestBuilder.build()).execute()
        
        val responseHeaders = mutableMapOf<String, List<String>>()
        response.headers.names().forEach { name ->
            responseHeaders[name] = response.headers.values(name)
        }

        val responseBody = response.body?.string()

        return Response(
            response.code,
            response.message,
            responseHeaders,
            responseBody,
            response.request.url.toString()
        )
    }
}
