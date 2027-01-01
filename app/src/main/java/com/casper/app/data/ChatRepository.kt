package com.casper.app.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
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
    private val modelProvider: () -> File?,
    private val provider: String = "casper"
) {
    private val json = Json { ignoreUnknownKeys = true }

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .callTimeout(180, TimeUnit.SECONDS)
        .build()

    fun answer(
        message: String,
        conversationId: String,
        memory: List<String> = emptyList(),
        history: List<ChatTurn> = emptyList(),
        imageData: String? = null,
        attachmentData: String? = null,
        attachmentName: String? = null,
        attachmentMimeType: String? = null,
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
                    attachmentData = attachmentData,
                    attachmentName = attachmentName,
                    attachmentMimeType = attachmentMimeType,
                    taskMode = taskMode,
                    provider = provider,
                    personality = personality
                )
            )

            val request = Request.Builder()
                .url(baseUrl.trimEnd('/') + "/v1/chat")
                .apply {
                    if (appToken.isNotBlank()) addHeader("X-Casper-Token", appToken)
                    addHeader("X-Casper-Device-ID", deviceId)
                }
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val responseText = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    // Preserve the server's safe diagnostic detail instead of hiding it.
                    val serverDetail = runCatching {
                        json.parseToJsonElement(responseText)
                            .jsonObject["detail"]?.toString()
                            ?.trim('"')
                    }.getOrNull()?.takeIf { it.isNotBlank() }
                    error(serverDetail ?: "Server returned HTTP ${response.code}")
                }
                val result = json.decodeFromString<ChatResponse>(
                    responseText.ifBlank { error("Empty response") }
                )
                if (result.source == "local" && imageData == null && provider == "casper") {
                    localAnswer(message, conversationId, memory, history, personality, taskMode)
                } else {
                    result
                }
            }
        } catch (exception: Exception) {
            if (provider in setOf("chatgpt", "openai", "claude") || imageData != null || attachmentData != null) throw exception
            localAnswer(message, conversationId, memory, history, personality, taskMode)
        }
    }

    /**
     * Prefer genuine on-device generation whenever a valid GGUF model is installed.
     * The rule-based LocalBrain remains a small safety net for devices without a
     * compatible native runtime or installed model.
     */
    private fun localAnswer(
        message: String,
        conversationId: String,
        memory: List<String>,
        history: List<ChatTurn>,
        personality: String,
        taskMode: String
    ): ChatResponse {
        val model = runCatching { modelProvider() }.getOrNull()
        if (model != null && model.isFile) {
            val generated = runCatching {
                if (!localInferenceEngine.load(model)) {
                    error("تعذر تحميل النموذج المحلي.")
                }
                val prompt = buildString {
                    appendLine("أنت كاسبر، مساعد محلي يعمل على الهاتف.")
                    appendLine(personality)
                    appendLine("أجب بالعربية الطبيعية، وافهم الرسالة الحالية في سياق الحوار.")
                    appendLine("لا تستخدم ترحيباً أو تعريفاً ثابتاً إلا إذا طلب المستخدم ذلك.")
                    appendLine("لا تكرر إجابة سابقة. إذا لم تعرف، صرّح بذلك ولا تختلق معلومات.")
                    appendLine("اجعل الرد مركزاً ومفيداً، واسأل سؤالاً واحداً فقط عند الحاجة.")
                    appendLine("وضع المهمة: $taskMode")
                    if (memory.isNotEmpty()) {
                        appendLine("معلومات محفوظة بطلب المستخدم:")
                        memory.takeLast(20).forEach { appendLine("- $it") }
                    }
                    appendLine("سياق المحادثة:")
                    history.takeLast(12).forEach { turn ->
                        val speaker = if (turn.role == "user") "المستخدم" else "كاسبر"
                        appendLine("$speaker: ${turn.content.take(1800)}")
                    }
                    appendLine("المستخدم: $message")
                    append("كاسبر:")
                }
                localInferenceEngine.generate(prompt, 192).trim()
            }.getOrNull()?.takeIf { it.isNotBlank() }

            if (generated != null) {
                return ChatResponse(generated, "local_model", conversationId, "متفاعل")
            }
        }

        return localBrain.answer(message, conversationId, memory, history)
    }

    fun generateImage(prompt: String): String {
        val payload = json.encodeToString(ImageGenerationRequest(prompt))
        val request = Request.Builder()
            .url(baseUrl.trimEnd('/') + "/v1/images/generate")
            .apply {
                if (appToken.isNotBlank()) addHeader("X-Casper-Token", appToken)
                addHeader("X-Casper-Device-ID", deviceId)
            }
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        val imageClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(35, TimeUnit.SECONDS)
            .build()

        return imageClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Image generation server returned ${response.code}")
            json.decodeFromString<ImageGenerationResponse>(
                response.body?.string() ?: error("Empty response")
            ).imageData
        }
    }

    fun translate(text: String): String {
        val payload = json.encodeToString(TranslationRequest(text))
        val request = Request.Builder()
            .url(baseUrl.trimEnd('/') + "/v1/translate")
            .apply {
                if (appToken.isNotBlank()) addHeader("X-Casper-Token", appToken)
                addHeader("X-Casper-Device-ID", deviceId)
            }
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Translation server returned ${response.code}")
            json.decodeFromString<TranslationResponse>(
                response.body?.string() ?: error("Empty response")
            ).text
        }
    }
}
