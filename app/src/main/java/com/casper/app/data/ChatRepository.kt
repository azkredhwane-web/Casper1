package com.casper.app.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.concurrent.TimeUnit

class ChatRepository(
    private val baseUrl: String,
    private val appToken: String = "",
    private val deviceId: String,
    private val localBrain: LocalBrain = LocalBrain(),
    private val localInferenceEngine: LocalInferenceEngine? = null,
    private val modelProvider: () -> File? = { null }
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS).readTimeout(50, TimeUnit.SECONDS).build()

    /** Chat is local-only. The network is reserved for separately invoked tools. */
    fun answer(
        message: String,
        conversationId: String,
        memory: List<String> = emptyList(),
        history: List<ChatTurn> = emptyList(),
        imageData: String? = null,
        taskMode: String = "chat",
        personality: String = "أنت كاسبر: روبوت رفيق مستقل وذكي وعفوي."
    ): ChatResponse {
        if (imageData != null) {
            return ChatResponse(
                "استلمت صورة، لكن تحليل الصور محلياً لم يُفعّل بعد. لم أرسل الصورة إلى أي خادم.",
                "local", conversationId, "مفكر"
            )
        }

        val engine = localInferenceEngine
        val model = runCatching { modelProvider() }.getOrNull()
        var inferenceIssue: String? = null
        if (engine != null && model != null) {
            try {
                if (!engine.isLoaded() && !engine.load(model)) {
                    throw IllegalStateException("تعذر تحميل ملف GGUF من مجلد النماذج.")
                }
                val prompt = buildString {
                    append("<|im_start|>system\n")
                    append(personality)
                    append("\nأجب باللغة العربية ما لم يطلب المستخدم غير ذلك. حلّل السؤال، وميّز الحقائق عن الاحتمالات، ولا تختلق معلومات. اجعل الرد واضحاً ومباشراً.")
                    if (memory.isNotEmpty()) {
                        append("\nمعلومات محفوظة عن المستخدم: ")
                        append(memory.takeLast(12).joinToString("؛ "))
                    }
                    append("<|im_end|>\n")
                    history.takeLast(8).forEach { turn ->
                        val role = if (turn.role == "assistant") "assistant" else "user"
                        append("<|im_start|>").append(role).append("\n")
                        append(turn.content.takeLast(1200))
                        append("<|im_end|>\n")
                    }
                    append("<|im_start|>user\n").append(message.take(3000))
                    append("<|im_end|>\n<|im_start|>assistant\n")
                }
                val generated = engine.generate(prompt).trim()
                if (generated.isNotBlank()) {
                    return ChatResponse(generated, "local-model", conversationId, "متفاعل")
                }
                inferenceIssue = "محرك النموذج أعاد إجابة فارغة."
            } catch (exception: Exception) {
                inferenceIssue = exception.message ?: exception.javaClass.simpleName
            }
        } else if (model == null) {
            inferenceIssue = "لم يعثر التطبيق على ملف GGUF صالح داخل مجلد «مساحتي/نماذج الذكاء الاصطناعي»."
        } else if (engine == null) {
            inferenceIssue = "محرك الاستدلال المحلي غير مهيأ."
        }

        // Never hide local inference failures behind the generic fallback response.
        val fallback = localBrain.answer(message, conversationId, memory, history)
        return ChatResponse(
            reply = fallback.reply + "\n\nتشخيص كاسبر: " + (inferenceIssue ?: "النموذج المحلي غير متاح."),
            source = "local-fallback",
            conversationId = conversationId,
            mood = fallback.mood
        )
    }

    private fun remoteEndpoint(path: String): String {
        val cleanBase = baseUrl.trim()
        require(cleanBase.startsWith("https://", ignoreCase = true)) {
            "الخدمة الخارجية غير مهيأة. أضف عنوان خادم HTTPS من إعدادات الاتصال عند الحاجة؛ المحادثة المحلية لا تحتاج إليه."
        }
        val parsed = cleanBase.toHttpUrlOrNull()
            ?: error("عنوان الخادم غير صالح.")
        require(parsed.isHttps) { "يُسمح باتصالات HTTPS فقط." }
        return parsed.newBuilder().addPathSegments(path.trimStart('/')).build().toString()
    }

    fun generateImage(prompt: String): String {
        val payload = json.encodeToString(ImageGenerationRequest(prompt))
        val request = Request.Builder()
            .url(remoteEndpoint("v1/images/generate"))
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
            .url(remoteEndpoint("v1/translate"))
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
