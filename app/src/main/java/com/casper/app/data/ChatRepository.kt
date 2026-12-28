
package com.casper.app.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import java.io.File

class ChatRepository(
    private val baseUrl: String,
    private val appToken: String = "",
    private val deviceId: String,
    private val localBrain: LocalBrain = LocalBrain(),
    private val localInferenceEngine: LocalInferenceEngine,
    private val modelProvider: () -> File?
) {
    private val json = Json { ignoreUnknownKeys = true }

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    fun answer(
        message: String,
        conversationId: String,
        memory: List<String> = emptyList(),
        history: List<ChatTurn> = emptyList(),
        imageData: String? = null,
        taskMode: String = "chat",
        personality: String = "أنت كاسبر: روبوت رفيق مستقل وذكي وعفوي."
    ): ChatResponse {
        return try {
            val payload = json.encodeToString(
                ChatRequest(
                    message = message,
                    conversationId = conversationId,
                    memory = memory,
                    history = history,
                    imageData = imageData,
                    taskMode = taskMode,
                    personality = personality
                )
            )

            val request = Request.Builder()
                .url(baseUrl.trimEnd('/') + "/v1/chat")
                .apply {
                    if (appToken.isNotBlank()) {
                        addHeader("X-Casper-Token", appToken)
                    }
                    addHeader("X-Casper-Device-ID", deviceId)
                }
                .post(
                    payload.toRequestBody(
                        "application/json; charset=utf-8".toMediaType()
                    )
                )
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("Server returned ${response.code}")
                }

                val result = json.decodeFromString<ChatResponse>(
                    response.body?.string() ?: error("Empty response")
                )

                if (result.source == "local" && imageData == null) {
                    localBrain.answer(
                        message,
                        conversationId,
                        memory,
                        history
                    )
                } else {
                    result
                }
            }
        } catch (exception: Exception) {
            if (imageData != null) {
                throw exception
            }

            localBrain.answer(
                message,
                conversationId,
                memory,
                history
            )
        }
    }

    fun generateImage(prompt: String): String {
        val payload = json.encodeToString(
            ImageGenerationRequest(prompt)
        )

        val request = Request.Builder()
            .url(baseUrl.trimEnd('/') + "/v1/images/generate")
            .apply {
                if (appToken.isNotBlank()) {
                    addHeader("X-Casper-Token", appToken)
                }
                addHeader("X-Casper-Device-ID", deviceId)
            }
            .post(
                payload.toRequestBody(
                    "application/json; charset=utf-8".toMediaType()
                )
            )
            .build()

        val imageClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(35, TimeUnit.SECONDS)
            .build()

        return imageClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("Image generation server returned ${response.code}")
            }

            json.decodeFromString<ImageGenerationResponse>(
                response.body?.string() ?: error("Empty image response")
            ).imageData
        }
    }

    fun translate(text: String): String {
        val payload = json.encodeToString(
            TranslationRequest(text)
        )

        val request = Request.Builder()
            .url(baseUrl.trimEnd('/') + "/v1/translate")
            .apply {
                if (appToken.isNotBlank()) {
                    addHeader("X-Casper-Token", appToken)
                }
                addHeader("X-Casper-Device-ID", deviceId)
            }
            .post(
                payload.toRequestBody(
                    "application/json; charset=utf-8".toMediaType()
                )
            )
            .build()

        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("Translation server returned ${response.code}")
            }

            json.decodeFromString<TranslationResponse>(
                response.body?.string() ?: error("Empty translation response")
            ).text
        }
    }
}
