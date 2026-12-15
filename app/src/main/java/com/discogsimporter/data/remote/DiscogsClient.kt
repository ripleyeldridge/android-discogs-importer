package com.discogsimporter.data.remote

import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okio.BufferedSink
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * Supplies credentials at request time. Implementations must not log tokens or embed them in the APK.
 * Token storage and account-connection UI belong to the application's authentication layer.
 */
fun interface DiscogsTokenProvider {
    fun token(): String?
}

object DiscogsClient {
    private val json = Json { ignoreUnknownKeys = true }

    fun create(tokenProvider: DiscogsTokenProvider): DiscogsApi =
        create(tokenProvider, "https://api.discogs.com/".toHttpUrl())

    // Non-production URLs are available only to local JVM tests.
    internal fun create(tokenProvider: DiscogsTokenProvider, baseUrl: HttpUrl): DiscogsApi {
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(45, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .followRedirects(false)
            .followSslRedirects(false)
            .addInterceptor { chain ->
                val token = tokenProvider.token()?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?: throw DiscogsException.AuthenticationRequired()
                if (!token.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it in "-._~" }) {
                    throw DiscogsException.AuthenticationRequired()
                }
                val original = chain.request()
                val request = original.newBuilder()
                    .header("Authorization", "Discogs token=$token")
                    .header("User-Agent", "DiscogsImporter/0.1.0 (Android; personal collection manager)")
                    .header("Accept", "application/vnd.discogs.v2.discogs+json")
                if (original.method == "POST") {
                    // One-shot bodies also prevent OkHttp's automatic HTTP 408/503 follow-ups.
                    val body = checkNotNull(original.body)
                    request.method("POST", object : RequestBody() {
                        override fun contentType(): MediaType? = body.contentType()
                        override fun contentLength(): Long = body.contentLength()
                        override fun isOneShot(): Boolean = true
                        override fun writeTo(sink: BufferedSink) = body.writeTo(sink)
                    })
                }
                chain.proceed(request.build())
            }
            .build()
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(
                json.asConverterFactory("application/json".toMediaType()),
            )
            .build()
            .create(DiscogsApi::class.java)
    }
}
