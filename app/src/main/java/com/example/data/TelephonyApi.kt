package com.example.data

import com.example.BuildConfig
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class InitiateCallRequest(
    val destinationE164: String,
    val virtualNumberE164: String,
    val callerIdMode: String,
    val provider: String,
    val encryptedSignaling: Boolean = true,
)

@JsonClass(generateAdapter = true)
data class InitiateCallResponse(
    val callSid: String,
    val status: String,
    val callerIdApplied: String,
    val routeType: String,
    val warning: String? = null,
)

@JsonClass(generateAdapter = true)
data class HangupCallResponse(
    val callSid: String,
    val status: String,
)

interface TelephonyGatewayApi {
    @POST("v1/calls")
    suspend fun initiateCall(
        @Header("Authorization") bearerToken: String,
        @Body request: InitiateCallRequest,
    ): InitiateCallResponse

    @POST("v1/calls/{callSid}/hangup")
    suspend fun hangupCall(
        @Header("Authorization") bearerToken: String,
        @Path("callSid") callSid: String,
    ): HangupCallResponse
}

/**
 * Connects strictly to a server-side VoIP proxy (e.g., backed by Twilio, Exotel, Plivo, or Vonage).
 * Provider API secrets stay on the backend; the client passes only its Firebase ID token.
 */
object TelephonyGatewayClient {
    val proxyBaseUrl: String
        get() = BuildConfig.TELEPHONY_PROXY_URL.trim().trimEnd('/')

    val isConfigured: Boolean
        get() = proxyBaseUrl.startsWith("https://") && proxyBaseUrl.length > 10

    val api: TelephonyGatewayApi? by lazy {
        if (!isConfigured) return@lazy null
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
            redactHeader("Authorization")
        }
        val okHttp = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
        Retrofit.Builder()
            .baseUrl("$proxyBaseUrl/")
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(TelephonyGatewayApi::class.java)
    }
}
