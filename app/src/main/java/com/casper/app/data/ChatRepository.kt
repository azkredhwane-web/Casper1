package com.casper.app.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class ChatRepository(
    private val baseUrl: String,
    private val appToken: String = "",
    private val deviceId: String,
    private val localBrain: LocalBrain = LocalBrain()
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS).readTimeout(50, TimeUnit.SECONDS).build()
    private val providerClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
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
            val payload = json.encodeToString(ChatRequest(
                message = message,
                conversationId = conversationId,
                memory = memory,
                history = history,
                imageData = imageData,
                taskMode = taskMode,
                personality = personality
            ))
            val request = Request.Builder()
                .url(baseUrl.trimEnd('/') + "/v1/chat")
                .apply {
                    if (appToken.isNotBlank()) addHeader("X-Casper-Token", appToken)
                    addHeader("X-Casper-Device-ID", deviceId)
                }
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("Server returned ${response.code}")
                val result = json.decodeFromString<ChatResponse>(response.body?.string() ?: error("Empty response"))
                if (result.source == "local" && imageData == null) {
                    localBrain.answer(message, conversationId, memory, history)
                } else {
                    result
                }
            }
        } catch (exception: Exception) {
            if (imageData != null) throw exception
            localBrain.answer(message, conversationId, memory, history)
        }
    }

    fun checkHealth(): HealthResponse {
        val request = Request.Builder()
            .url(baseUrl.trimEnd('/') + "/health")
            .get()
            .build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Health check returned ${response.code}")
            json.decodeFromString<HealthResponse>(
                response.body?.string() ?: error("Empty health response")
            )
        }
    }

    fun answerWithProvider(
        connection: ProviderConnection,
        message: String,
        conversationId: String,
        memory: List<String> = emptyList(),
        history: List<ChatTurn> = emptyList(),
        imageData: String? = null,
        taskMode: String = "chat",
        personality: String = "أنت كاسبر: روبوت رفيق مستقل وذكي وعفوي."
    ): ChatResponse {
        require(connection.id in setOf("chatgpt", "openai", "claude")) {
            "Unknown external provider"
        }
        require(connection.apiKey.isNotBlank()) { "أدخل مفتاح هذا المزوّد من الأدوات أولاً." }
        require(connection.model.isNotBlank()) { "أدخل اسم النموذج لهذا المزوّد." }

        val payload = if (connection.id == "claude") {
            claudePayload(connection, message, memory, history, imageData, taskMode, personality)
        } else {
            openAiPayload(connection, message, memory, history, imageData, taskMode, personality)
        }
        val endpoint = connection.endpoint.trimEnd('/') +
            if (connection.id == "claude") "/messages" else "/chat/completions"
        val request = Request.Builder()
            .url(endpoint)
            .apply {
                if (connection.id == "claude") {
                    addHeader("x-api-key", connection.apiKey)
                    addHeader("anthropic-version", "2023-06-01")
                } else {
                    addHeader("Authorization", "Bearer ${connection.apiKey}")
                }
            }
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        return providerClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("${connection.labelForError()} رفض الطلب (HTTP ${response.code}). تحقق من المفتاح والنموذج والرابط.")
            }
            val body = response.body?.string() ?: error("استجابة المزوّد فارغة.")
            val root = json.parseToJsonElement(body).jsonObject
            val reply = if (connection.id == "claude") {
                root["content"]?.jsonArray
                    ?.firstNotNullOfOrNull { block ->
                        block.jsonObject["text"]?.jsonPrimitive?.contentOrNull
                    }
            } else {
                root["choices"]?.jsonArray?.firstOrNull()
                    ?.jsonObject?.get("message")?.jsonObject
                    ?.get("content")?.let(::readTextContent)
            }?.trim()?.takeIf(String::isNotEmpty)
                ?: error("لم يُرجع المزوّد نصاً قابلاً للعرض.")
            ChatResponse(reply, connection.id, conversationId, "متفاعل")
        }
    }

    fun checkProviderConnection(connection: ProviderConnection) {
        require(connection.id in setOf("chatgpt", "openai", "claude")) {
            "Unknown external provider"
        }
        require(connection.apiKey.isNotBlank()) { "أدخل مفتاح هذا المزوّد من الأدوات أولاً." }
        val endpoint = connection.endpoint.trimEnd('/') + "/models"
        val request = Request.Builder()
            .url(endpoint)
            .apply {
                if (connection.id == "claude") {
                    addHeader("x-api-key", connection.apiKey)
                    addHeader("anthropic-version", "2023-06-01")
                } else {
                    addHeader("Authorization", "Bearer ${connection.apiKey}")
                }
            }
            .get()
            .build()
        providerClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("${connection.labelForError()} أعاد HTTP ${response.code}. تحقق من المفتاح والرابط.")
            }
        }
    }

    private fun openAiPayload(
        connection: ProviderConnection,
        message: String,
        memory: List<String>,
        history: List<ChatTurn>,
        imageData: String?,
        taskMode: String,
        personality: String
    ): String = json.encodeToString(buildJsonObject {
        put("model", connection.model)
        put("temperature", 0.85)
        put("messages", providerMessages(message, memory, history, imageData, taskMode, personality, false))
    })

    private fun claudePayload(
        connection: ProviderConnection,
        message: String,
        memory: List<String>,
        history: List<ChatTurn>,
        imageData: String?,
        taskMode: String,
        personality: String
    ): String {
        val messages = providerMessages(message, memory, history, imageData, taskMode, personality, true)
        val system = messages.first().jsonObject["content"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val conversation = JsonArray(messages.drop(1))
        return json.encodeToString(buildJsonObject {
            put("model", connection.model)
            put("max_tokens", 2048)
            put("system", system)
            put("messages", conversation)
        })
    }

    private fun providerMessages(
        message: String,
        memory: List<String>,
        history: List<ChatTurn>,
        imageData: String?,
        taskMode: String,
        personality: String,
        claude: Boolean
    ): JsonArray {
        val system = buildString {
            appendLine(personality)
            appendLine("تحدث بالعربية بوضوح. ميّز الحقائق عن الافتراضات ولا تختلق معلومات.")
            appendLine("وضع المهمة: $taskMode")
            if (memory.isNotEmpty()) {
                appendLine("ذكريات صرّح المستخدم بحفظها:")
                memory.takeLast(20).forEach { appendLine("- $it") }
            }
        }
        return buildJsonArray {
            add(buildJsonObject {
                put("role", "system")
                put("content", system)
            })
            history.takeLast(20).forEach { turn ->
                add(buildJsonObject {
                    put("role", turn.role)
                    put("content", turn.content)
                })
            }
            add(buildJsonObject {
                put("role", "user")
                if (imageData == null) {
                    put("content", message)
                } else if (claude) {
                    put("content", buildJsonArray {
                        add(buildJsonObject {
                            put("type", "text")
                            put("text", message)
                        })
                        add(claudeImageBlock(imageData))
                    })
                } else {
                    put("content", buildJsonArray {
                        add(buildJsonObject {
                            put("type", "text")
                            put("text", message)
                        })
                        add(buildJsonObject {
                            put("type", "image_url")
                            putJsonObject("image_url") { put("url", imageData) }
                        })
                    })
                }
            })
        }
    }

    private fun claudeImageBlock(imageData: String): JsonObject {
        val separator = imageData.indexOf(',')
        require(separator > 0 && imageData.startsWith("data:image/") && imageData.contains(";base64,")) {
            "صيغة الصورة غير مدعومة لهذا المزوّد."
        }
        val mediaType = imageData.substringAfter("data:").substringBefore(';')
        require(mediaType in setOf("image/jpeg", "image/png", "image/webp", "image/gif")) {
            "نوع الصورة غير مدعوم لهذا المزوّد."
        }
        return buildJsonObject {
            put("type", "image")
            putJsonObject("source") {
                put("type", "base64")
                put("media_type", mediaType)
                put("data", imageData.substring(separator + 1))
            }
        }
    }

    private fun readTextContent(content: JsonElement): String? = when (content) {
        is kotlinx.serialization.json.JsonPrimitive -> content.contentOrNull
        is JsonArray -> content.mapNotNull { block ->
            block.jsonObject["text"]?.jsonPrimitive?.contentOrNull
        }.joinToString("\n")
        else -> null
    }

    private fun ProviderConnection.labelForError(): String = when (id) {
        "claude" -> "Claude"
        "chatgpt" -> "ChatGPT"
        else -> "OpenAI"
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
                response.body?.string() ?: error("Empty image response")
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
                response.body?.string() ?: error("Empty translation response")
            ).text
        }
    }
}
