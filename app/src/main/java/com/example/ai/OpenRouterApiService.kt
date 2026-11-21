package com.example.ai

import androidx.annotation.Keep
import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Streaming

const val OPENROUTER_BASE_URL = "https://openrouter.ai/api/v1/"
const val OPENROUTER_FREE_MODEL = "openrouter/free"
const val OPENROUTER_HTTP_REFERER = "https://github.com/jevibeapexer/Manux"
const val OPENROUTER_APP_TITLE = "Absolute Magin"

@Keep
data class OpenRouterMessage(
    @Json(name = "role") val role: String,
    @Json(name = "content") val content: String
)

@Keep
data class OpenRouterResponseFormat(
    @Json(name = "type") val type: String = "json_object"
)

@Keep
data class OpenRouterChatRequest(
    @Json(name = "model") val model: String = OPENROUTER_FREE_MODEL,
    @Json(name = "messages") val messages: List<OpenRouterMessage>,
    @Json(name = "temperature") val temperature: Double = 0.2,
    @Json(name = "stream") val stream: Boolean = false,
    @Json(name = "response_format") val responseFormat: OpenRouterResponseFormat? = null
)

@Keep
data class OpenRouterChatResponse(
    @Json(name = "id") val id: String? = null,
    @Json(name = "model") val model: String? = null,
    @Json(name = "choices") val choices: List<OpenRouterChoice>? = null
)

@Keep
data class OpenRouterChoice(
    @Json(name = "index") val index: Int? = null,
    @Json(name = "message") val message: OpenRouterMessage? = null,
    @Json(name = "finish_reason") val finishReason: String? = null
)

interface OpenRouterApiService {

    @POST("chat/completions")
    suspend fun createChatCompletion(
        @Header("Authorization") authorization: String,
        @Header("HTTP-Referer") httpReferer: String = OPENROUTER_HTTP_REFERER,
        @Header("X-Title") appTitle: String = OPENROUTER_APP_TITLE,
        @Body request: OpenRouterChatRequest
    ): Response<OpenRouterChatResponse>

    @Streaming
    @POST("chat/completions")
    suspend fun streamChatCompletion(
        @Header("Authorization") authorization: String,
        @Header("HTTP-Referer") httpReferer: String = OPENROUTER_HTTP_REFERER,
        @Header("X-Title") appTitle: String = OPENROUTER_APP_TITLE,
        @Body request: OpenRouterChatRequest
    ): Response<ResponseBody>
}

object OpenRouterServiceFactory {

    fun createMoshi(): Moshi {
        return Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    fun create(
        okHttpClient: OkHttpClient,
        moshi: Moshi = createMoshi(),
        baseUrl: String = OPENROUTER_BASE_URL
    ): OpenRouterApiService {
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(OpenRouterApiService::class.java)
    }
}
