package com.casper.app.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Base64
import android.util.Log
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.casper.app.data.CasperDatabase
import com.casper.app.monitor.CasperErrorLogger
import com.casper.app.BuildConfig
import com.casper.app.data.ChatMessage
import com.casper.app.data.ChatMessageEntity
import com.casper.app.data.ChatRepository
import com.casper.app.data.ChatTurn
import com.casper.app.data.LocalInferenceEngine
import com.casper.app.data.LocalModelManager
import com.casper.app.data.DeviceIdentity
import com.casper.app.data.SavedMemoryEntity
import com.casper.app.data.SecureMemoryStore
import com.casper.app.data.SelfUpdateRepository
import com.casper.app.data.MiniAppEntity
import com.casper.app.search.CasperSearchRepository
import com.casper.app.search.CasperSearchResult
import com.casper.app.workspace.CasperWorkspace
import com.casper.app.workspace.WorkspaceArea
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.UUID
import java.security.MessageDigest
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

private const val WELCOME_MESSAGE = "أهلاً! أنا كاسبر. ما الذي يشغل بالك اليوم؟"

data class CasperState(
    val messages: List<ChatMessage> = listOf(ChatMessage(-1, WELCOME_MESSAGE, false, "local")),
    val busy: Boolean = false,
    val mood: String = "فضولي",
    val mode: String = "هجين",
    val connectionProvider: String = "casper",
    val personality: String = "فضولي",
    val expression: String = "neutral",
    val speaking: Boolean = false,
    val speechReady: Boolean = false,
    val avatarPath: String? = null,
    val voiceName: String = "افتراضي",
    val voiceProfile: String = "ثنائي",
    val screenText: String = "",
    val miniApps: List<MiniAppEntity> = emptyList()
)

class CasperViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("casper_learning", android.content.Context.MODE_PRIVATE)
    private val connectionPrefs = app.getSharedPreferences("casper_connection", android.content.Context.MODE_PRIVATE)
    private val personalityPrefs = app.getSharedPreferences("casper_personality", android.content.Context.MODE_PRIVATE)
    private val securityPrefs = app.getSharedPreferences("casper_security", android.content.Context.MODE_PRIVATE)
    private val voicePrefs = app.getSharedPreferences("casper_voice", android.content.Context.MODE_PRIVATE)
    private val database = CasperDatabase.create(app)
    private val dao = database.casperDao()
    val deviceBindingId = DeviceIdentity.hashedAndroidId(app)
    private val memory = mutableListOf<String>()
    private val secureMemory = SecureMemoryStore(app)
    private var speechReady = false
    private var textToSpeech: TextToSpeech? = null
    private val selfUpdater = SelfUpdateRepository(app)
    private val workspace = CasperWorkspace(app)
    private val localModelManager = LocalModelManager(app)
    private val webSearch = CasperSearchRepository(app)
    private val localInferenceEngine = LocalInferenceEngine()
    // Initialize the repository only after its local engine and model manager exist.
    // Previously repo was created first, permanently capturing a null inference engine.
    private var repo = createRepository()
    val serverUrl: String
        get() = connectionPrefs.getString("server_url", BuildConfig.DEFAULT_API_BASE).orEmpty()
    private val cloudEnabled: Boolean
        get() = connectionPrefs.getBoolean("cloud_enabled", true)
    val appToken: String
        get() = connectionPrefs.getString("app_token", BuildConfig.APP_API_TOKEN).orEmpty()
    val connectionProvider: String
        get() = connectionPrefs.getString("provider", "casper").orEmpty()
    private val session = prefs.getString("conversation_id", null) ?: UUID.randomUUID().toString().also {
        prefs.edit().putString("conversation_id", it).apply()
    }
    private var initialPersonality = personalityPrefs.getString("profile", "فضولي") ?: "فضولي"
    private var dualVoiceTurn = false
    private var voiceProfile = voicePrefs.getString("profile", "ثنائي") ?: "ثنائي"
    private val initialAvatar = prefs.getString("avatar_path", null)
    private var currentAvatarPath = initialAvatar
    private var selectedVoiceId: String? = null
    private val _state = MutableStateFlow(
        CasperState(
            personality = initialPersonality,
            connectionProvider = connectionProvider,
            avatarPath = initialAvatar,
            voiceProfile = voiceProfile
        )
    )
    val state: StateFlow<CasperState> = _state

    private val initialization = viewModelScope.async(Dispatchers.IO) {
        val legacyFacts = (prefs.getStringSet("memory", emptySet()).orEmpty() +
            dao.getMemories().map { it.fact }).distinct().takeLast(100)
        val encryptedFile = java.io.File(app.filesDir, "casper_secure/learned-memory.enc")
        val encryptedFacts = try { secureMemory.load() } catch (exception: Exception) {
            Log.e("CasperViewModel", "Secure memory could not be opened; legacy data retained", exception)
            null
        }
        if (encryptedFacts != null) {
            if (encryptedFacts.isEmpty() && legacyFacts.isNotEmpty() && !encryptedFile.exists()) {
                secureMemory.save(legacyFacts)
                memory.addAll(legacyFacts)
            } else {
                memory.addAll(encryptedFacts)
            }
            dao.clearMemories()
            prefs.edit().remove("memory").apply()
        }
    }

    init {
        textToSpeech = TextToSpeech(app) { status ->
            if (status == TextToSpeech.SUCCESS) {
                var languageResult = textToSpeech?.setLanguage(Locale.forLanguageTag("ar"))
                    ?: TextToSpeech.LANG_NOT_SUPPORTED
                if (languageResult == TextToSpeech.LANG_MISSING_DATA ||
                    languageResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                    languageResult = textToSpeech?.setLanguage(Locale("ar", "SA"))
                        ?: TextToSpeech.LANG_NOT_SUPPORTED
                }
                speechReady = languageResult != TextToSpeech.LANG_MISSING_DATA &&
                    languageResult != TextToSpeech.LANG_NOT_SUPPORTED
                _state.value = _state.value.copy(speechReady = speechReady)
            } else {
                speechReady = false
                _state.value = _state.value.copy(speechReady = false)
            }
        }
        textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _state.value = _state.value.copy(speaking = true)
            }
            override fun onDone(utteranceId: String?) {
                _state.value = _state.value.copy(speaking = false)
            }
            override fun onError(utteranceId: String?) {
                _state.value = _state.value.copy(speaking = false)
            }
        })
        viewModelScope.launch(Dispatchers.IO) {
            initialization.await()
            _state.value = _state.value.copy(miniApps = dao.getMiniApps())
            dao.observeMessages(session).collect { stored ->
                val messages = stored.map {
                    ChatMessage(it.id, it.text, it.fromUser, it.source, it.imagePath)
                }.ifEmpty {
                    listOf(ChatMessage(-1, WELCOME_MESSAGE, false, "local"))
                }
                _state.value = _state.value.copy(messages = messages)
            }
        }
    }

    private fun parseVoiceCommand(text: String): String? {
        // Only accept a complete, explicit voice-setting command.
        // Do not scan arbitrary chat text: for example, "اذكر" contains "ذكر".
        val match = Regex(
            """^(?:من فضلك\s*)?(?:اجعل|اجعلي|غيّر|غير|بدّل|بدل|أريد|اريد|اختر|استعمل|استخدم)\s+(?:(?:صوتك|الصوت|صوت)\s+)?(أنثى|أنثوية|أنثوياً|امرأة|ذكر|ذكراً|رجلاً|رجولي|ثنائي)(?:\s*[.!؟،])?$"""
        ).matchEntire(text.trim()) ?: return null
        return when (match.groupValues[1]) {
            "أنثى", "أنثوية", "أنثوياً", "امرأة" -> "أنثى"
            "ذكر", "ذكراً", "رجلاً", "رجولي" -> "ذكر"
            "ثنائي" -> "ثنائي"
            else -> null
        }
    }

    fun send(text: String, providerOverride: String? = null) {
        val clean = text.trim()
        when {
            clean.startsWith("احفظ الأمر:") -> {
                val command = clean.removePrefix("احفظ الأمر:").trim()
                if (command.isNotBlank()) {
                    runCatching { workspace.saveCommand("command_${System.currentTimeMillis()}", command) }
                    _state.value = _state.value.copy(messages = _state.value.messages + ChatMessage(
                        System.currentTimeMillis(), "حفظت الأمر في مساحة كاسبر المحلية.", false, "local"
                    ))
                }
                return
            }
            clean.startsWith("احفظ معرفة:") -> {
                val note = clean.removePrefix("احفظ معرفة:").trim()
                if (note.isNotBlank()) {
                    runCatching { workspace.saveKnowledge("knowledge_${System.currentTimeMillis()}", note) }
                    _state.value = _state.value.copy(messages = _state.value.messages + ChatMessage(
                        System.currentTimeMillis(), "حفظت المعلومة في مساحة المعرفة المحلية.", false, "local"
                    ))
                }
                return
            }
        }
        val voiceCommand = parseVoiceCommand(clean)
        if (voiceCommand != null) {
            setVoiceProfile(voiceCommand)
            val confirmation = if (voiceCommand == "ثنائي") {
                "فعّلت وضع الصوت الثنائي: أنثى وذكر بالتناوب."
            } else {
                "فعّلت صوت $voiceCommand دون تغيير أوامر الشخصية أو الأسلوب."
            }
            _state.value = _state.value.copy(
                messages = _state.value.messages + ChatMessage(
                    System.currentTimeMillis(),
                    confirmation,
                    false,
                    "local"
                )
            )
            return
        }
        if (clean.startsWith("أنشئ تطبيق")) {
            val name = clean
                .removePrefix("أنشئ تطبيق فرعي")
                .removePrefix("أنشئ تطبيق")
                .trim()
                .trimStart(':', ' ')
                .ifBlank { "تطبيق فرعي" }
            if (createMiniApp(name, "مخصص")) {
                _state.value = _state.value.copy(
                    messages = _state.value.messages + ChatMessage(
                        System.currentTimeMillis(),
                        "أنشأت التطبيق الفرعي «$name» داخل Casper.",
                        false,
                        "local"
                    )
                )
            }
            return
        }
        if (clean.startsWith("احذف تطبيق فرعي") || clean.startsWith("احذف تطبيق")) {
            val name = clean
                .removePrefix("احذف تطبيق فرعي")
                .removePrefix("احذف تطبيق")
                .trim()
            val target = _state.value.miniApps.firstOrNull { it.name.contains(name, ignoreCase = true) }
            if (target != null) {
                deleteMiniApp(target.id)
                _state.value = _state.value.copy(
                    messages = _state.value.messages + ChatMessage(
                        System.currentTimeMillis(),
                        "حذفت التطبيق الفرعي «${target.name}».",
                        false,
                        "local"
                    )
                )
            } else {
                _state.value = _state.value.copy(
                    messages = _state.value.messages + ChatMessage(
                        System.currentTimeMillis(),
                        "لم أجد تطبيقاً فرعياً بهذا الاسم.",
                        false,
                        "local"
                    )
                )
            }
            return
        }
        submit(clean, null, null, "chat", providerOverride = providerOverride)
    }

    fun sendInMode(text: String, mode: String) {
        val clean = text.trim()
        submit(clean, null, null, mode)
    }

    // Send engineering diagnostics through ChatGPT without changing the user's saved Sho Sho provider.
    fun sendToChatGPT(text: String, mode: String = "fix") {
        val clean = text.trim()
        submit(clean, null, null, mode, providerOverride = "chatgpt")
    }

    fun sendAttachment(uri: Uri, question: String, providerOverride: String? = null) {
        val mime = getApplication<Application>().contentResolver.getType(uri).orEmpty().lowercase()
        if (mime.startsWith("image/")) {
            analyzeImage(uri, question, providerOverride)
            return
        }
        if (mime.startsWith("video/")) {
            val prompt = question.trim().ifEmpty {
                "حلّل الفيديو اعتماداً على اللقطات الزمنية المرفقة، وصف تسلسل المشاهد وما يمكن استنتاجه. وضّح أن الصوت غير مرفق."
            }
            submit(prompt, null, null, "analyze", providerOverride = providerOverride, videoUri = uri)
            return
        }
        val prompt = question.trim().ifEmpty { "حلّل الملف المرفق واستخرج أهم المعلومات منه." }
        submit(prompt, null, null, "analyze", providerOverride = providerOverride, attachmentUri = uri)
    }

    fun analyzeImage(uri: Uri, question: String, providerOverride: String? = null) {
        val prompt = question.trim().ifEmpty {
            "حلل الصورة المرفقة، وصف ما يظهر فيها، وميّز بوضوح بين ما تراه وما تستنتجه."
        }
        submit(prompt, uri, null, "analyze", providerOverride = providerOverride)
    }

    fun analyzeImage(bitmap: Bitmap, question: String) {
        val prompt = question.trim().ifEmpty {
            "حلل الصورة المرفقة، وصف ما يظهر فيها، وميّز بوضوح بين ما تراه وما تستنتجه."
        }
        submit(prompt, null, bitmap, "analyze")
    }

    fun generateImage(prompt: String) {
        val clean = prompt.trim()
        if (clean.isEmpty() || _state.value.busy) return
        _state.value = _state.value.copy(busy = true)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                initialization.await()
                dao.insertMessage(ChatMessageEntity(
                    conversationId = session,
                    text = "إنشاء صورة: $clean",
                    fromUser = true
                ))
                val imagePath = saveImage(Base64.decode(repo.generateImage(clean), Base64.DEFAULT), "png")
                dao.insertMessage(ChatMessageEntity(
                    conversationId = session,
                    text = "أنشأت الصورة المطلوبة.",
                    fromUser = false,
                    source = "cloud",
                    imagePath = imagePath
                ))
                _state.value = _state.value.copy(busy = false, mode = "متصل")
            } catch (exception: Exception) {
                Log.e("CasperViewModel", "Image generation failed", exception)
                CasperErrorLogger.record(getApplication<Application>(), "image-generation", exception)
                _state.value = _state.value.copy(
                    messages = _state.value.messages + ChatMessage(
                        System.currentTimeMillis(),
                        "تعذّر إنشاء الصورة. تحقق من إعدادات نموذج الصور ورصيد API.",
                        false,
                        "local"
                    ),
                    busy = false
                )
            }
        }
    }

    fun translateText(text: String, onResult: (String) -> Unit) {
        val clean = text.trim()
        if (clean.isEmpty() || _state.value.busy) return
        _state.value = _state.value.copy(busy = true)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val translated = repo.translate(clean)
                dao.insertMessage(ChatMessageEntity(
                    conversationId = session,
                    text = "ترجمة: $translated",
                    fromUser = false,
                    source = "cloud"
                ))
                onResult(translated)
                _state.value = _state.value.copy(busy = false, mode = "متصل")
            } catch (exception: Exception) {
                Log.e("CasperViewModel", "Translation failed", exception)
                CasperErrorLogger.record(getApplication<Application>(), "translation", exception)
                onResult("تعذرت الترجمة. تحقق من إعدادات الخادم واتصال الإنترنت.")
                _state.value = _state.value.copy(busy = false)
            }
        }
    }

    fun saveConnectionSettings(serverUrl: String, appToken: String, provider: String = connectionProvider): Boolean {
        val normalizedUrl = serverUrl.trim().trimEnd('/') + "/"
        val uri = Uri.parse(normalizedUrl)
        if (uri.host.isNullOrBlank() || uri.scheme !in setOf("https", "http")) return false
        if (provider !in setOf("casper", "chatgpt", "openai", "claude")) return false
        connectionPrefs.edit()
            .putString("server_url", normalizedUrl)
            .putString("app_token", appToken.trim())
            .putString("provider", provider)
            .putBoolean("cloud_enabled", true)
            .apply()
        repo = createRepository()
        _state.value = _state.value.copy(connectionProvider = provider)
        return true
    }

    fun speak(text: String): Boolean {
        val engine = textToSpeech ?: return false
        if (!speechReady) return false
        engine.stop()
        _state.value = _state.value.copy(expression = "speaking")
        val selectedProfile = if (voiceProfile == "ثنائي") {
            dualVoiceTurn = !dualVoiceTurn
            if (dualVoiceTurn) "أنثى" else "ذكر"
        } else voiceProfile
        engine.setPitch(
            when (selectedProfile) {
                "أنثى" -> 1.12f
                "ذكر" -> 0.78f
                else -> 1.0f
            }
        )
        return engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString()) != TextToSpeech.ERROR
    }

    fun setVoiceProfile(profile: String) {
        if (profile !in setOf("أنثى", "ذكر", "ثنائي")) return
        voiceProfile = profile
        voicePrefs.edit().putString("profile", profile).apply()
        _state.value = _state.value.copy(voiceProfile = profile)
    }

    fun setPersonality(profile: String) {
        if (profile !in setOf("فضولي", "هادئ", "مغامر")) return
        initialPersonality = profile
        personalityPrefs.edit().putString("profile", profile).apply()
        _state.value = _state.value.copy(
            personality = profile,
            expression = "neutral"
        )
    }

    fun setAvatar(uri: Uri): Boolean {
        return try {
            val avatarDirectory = File(getApplication<Application>().filesDir, "casper_avatar")
            if (!avatarDirectory.exists() && !avatarDirectory.mkdirs()) return false
            val avatarFile = File(avatarDirectory, "avatar.jpg")
            getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                avatarFile.outputStream().use { output -> input.copyTo(output) }
            } ?: return false
            prefs.edit().putString("avatar_path", avatarFile.absolutePath).apply()
            currentAvatarPath = avatarFile.absolutePath
            _state.value = _state.value.copy(avatarPath = avatarFile.absolutePath)
            true
        } catch (exception: Exception) {
            Log.e("CasperViewModel", "Unable to save avatar image", exception)
            false
        }
    }

    fun clearAvatar() {
        currentAvatarPath?.let { path ->
            try {
                File(path).delete()
            } catch (_: Exception) {
            }
        }
        currentAvatarPath = null
        prefs.edit().remove("avatar_path").apply()
        _state.value = _state.value.copy(avatarPath = null)
    }

    fun availableVoices(): List<Pair<String, String>> {
        val voices = textToSpeech?.voices?.filter { voice ->
            voice.locale.language == "ar" || voice.locale.language == "en"
        }.orEmpty()
        return voices.distinctBy { it.name }.take(8).map { voice ->
            val language = if (voice.locale.language == "ar") "عربي" else "English"
            "$language · ${voice.name}" to voice.name
        }
    }

    fun setVoice(voiceId: String) {
        val voice = textToSpeech?.voices?.firstOrNull { it.name == voiceId }
        if (voice != null) {
            textToSpeech?.voice = voice
            selectedVoiceId = voiceId
            _state.value = _state.value.copy(voiceName = voice.name)
        }
    }

    val hasAppPin: Boolean
        get() = securityPrefs.getString("pin_hash", null)?.isNotBlank() == true

    fun setAppPin(pin: String): Boolean {
        val clean = pin.filter(Char::isDigit)
        if (clean.length !in 4..12) return false
        securityPrefs.edit().putString("pin_hash", hashPin(clean)).apply()
        return true
    }

    fun verifyAppPin(pin: String): Boolean =
        securityPrefs.getString("pin_hash", null) == hashPin(pin.filter(Char::isDigit))

    fun clearAppPin() {
        securityPrefs.edit().remove("pin_hash").apply()
    }

    private fun hashPin(pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(pin.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun searchPhoneMedia(query: String): List<String> {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) return emptyList()
        val matches = mutableListOf<String>()
        val collections = listOf(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        )
        collections.forEach { collection ->
            val projection = arrayOf(
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.RELATIVE_PATH
            )
            getApplication<Application>().contentResolver.query(
                collection,
                projection,
                null,
                null,
                "${MediaStore.MediaColumns.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val pathIndex = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                while (cursor.moveToNext() && matches.size < 40) {
                    val name = if (nameIndex >= 0) cursor.getString(nameIndex).orEmpty() else ""
                    val path = if (pathIndex >= 0) cursor.getString(pathIndex).orEmpty() else ""
                    if (name.lowercase().contains(needle) || path.lowercase().contains(needle)) {
                        matches.add("${if (path.isBlank()) "" else "$path/"}$name")
                    }
                }
            }
        }
        return matches.distinct().take(40)
    }

    fun setScreenText(text: String) {
        _state.value = _state.value.copy(screenText = text.take(12000))
    }

    private fun personalityPrompt(profile: String): String = when (profile) {
        "هادئ" -> "أنت كاسبر: رفيق هادئ وواثق، تتحدث باختصار وبدون مبالغة، وتظهر التعاطف مع وضوح الرأي."
        "مغامر" -> "أنت كاسبر: رفيق فضولي ومغامر، تقترح تجارب وأفكاراً مبتكرة، وتبقي الأسئلة ذات صلة."
        else -> "أنت كاسبر: رفيق فضولي ومتحمس للتفاصيل، تستخدم أسئلة ذكية وتقدّم رأياً مستقلاً."
    }

    fun checkForUpdate(onResult: (String, Uri?) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val releaseName = selfUpdater.latestReleaseName()
                val apkUri = selfUpdater.downloadLatestUpdate()
                val message = "تتوفر حزمة التحديث $releaseName."
                viewModelScope.launch(Dispatchers.Main) { onResult(message, apkUri) }
            } catch (exception: Exception) {
                Log.e("CasperViewModel", "Self-update check failed", exception)
                viewModelScope.launch(Dispatchers.Main) {
                    onResult("لا يتوفر تحديث جاهز الآن أو تعذر الاتصال بـ GitHub.", null)
                }
            }
        }
    }

    fun installUpdate(uri: Uri) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        getApplication<Application>().startActivity(intent)
    }

    fun readErrorLog(): String = CasperErrorLogger.read(getApplication<Application>())

    fun disconnectCloud() {
        connectionPrefs.edit().putBoolean("cloud_enabled", false).apply()
        repo = createRepository()
        _state.value = _state.value.copy(mode = "محلي")
    }

    fun reconnectCloud(): Boolean {
        if (serverUrl.isBlank()) return false
        connectionPrefs.edit().putBoolean("cloud_enabled", true).apply()
        repo = createRepository()
        _state.value = _state.value.copy(mode = "هجين")
        return true
    }

    private fun createRepository(provider: String = connectionProvider) = ChatRepository(
        // Explicit GPT turns must always use the configured cloud endpoint,
        // even when the general CASPER local/cloud switch is disabled.
        baseUrl = if (cloudEnabled || provider in setOf("chatgpt", "openai", "claude")) serverUrl else "",
        appToken = appToken,
        deviceId = deviceBindingId,
        provider = provider,
        localInferenceEngine = localInferenceEngine,
        modelProvider = { localModelManager.selectedModel() }
    )

    private fun submit(text: String, imageUri: Uri?, capturedBitmap: Bitmap?, taskMode: String, providerOverride: String? = null, attachmentUri: Uri? = null, videoUri: Uri? = null) {
        if (text.isBlank() || _state.value.busy) return
        _state.value = _state.value.copy(busy = true)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                initialization.await()
                val activeRepo = providerOverride?.let(::createRepository) ?: repo
                learnFromInstruction(text)
                val image = imageUri?.let(::prepareImage)
                    ?: capturedBitmap?.let(::prepareBitmap)
                    ?: videoUri?.let { uri ->
                        val contactSheet = prepareVideoContactSheet(uri)
                        try {
                            prepareBitmap(contactSheet)
                        } finally {
                            contactSheet.recycle()
                        }
                    }
                val attachment = attachmentUri?.let(::prepareAttachment)
                val history = dao.getRecentMessages(session, 20).asReversed().map {
                    ChatTurn(if (it.fromUser) "user" else "assistant", it.text)
                }
                dao.insertMessage(ChatMessageEntity(
                    conversationId = session,
                    text = if (attachment != null) "$text\\n\\nمرفق: ${attachment.third}" else text,
                    fromUser = true,
                    imagePath = image?.second
                ))
                // Search the live web only when the user explicitly asks for current information.
                val wantsSearch = image == null && attachment == null && shouldSearchWeb(text)
                val webResults = if (wantsSearch) runCatching {
                    webSearch.search(extractSearchQuery(text))
                }.getOrElse { emptyList() } else emptyList()
                val promptForAssistant = if (webResults.isNotEmpty()) {
                    text + "\n\nنتائج بحث حديثة من الإنترنت (استخدمها للإجابة، ولا تضف حقائق غير موجودة فيها):\n" +
                        webResults.take(8).joinToString("\n") { item ->
                            "- ${item.title}: ${item.snippet} (المصدر: ${item.url})"
                        }
                } else text
                val result = activeRepo.answer(
                    promptForAssistant,
                    session,
                    memory.toList(),
                    history,
                    image?.first,
                    attachment?.first,
                    attachment?.third,
                    attachment?.second,
                    taskMode,
                    personalityPrompt(initialPersonality)
                )
                val finalReply = buildString {
                    append(result.reply)
                    if (wantsSearch && webResults.isEmpty()) {
                        append("\n\nلم أتمكن من جلب نتائج الإنترنت الآن. تحقق من الاتصال وحاول مجدداً.")
                    } else if (webResults.isNotEmpty()) {
                        append("\n\nالمصادر التي عُثر عليها:")
                        webResults.take(5).forEachIndexed { index, item ->
                            append("\n${index + 1}. ${item.title}\n${item.url}")
                        }
                    }
                }
                dao.insertMessage(ChatMessageEntity(
                    conversationId = session,
                    text = finalReply,
                    fromUser = false,
                    source = if (webResults.isNotEmpty()) "web+${result.source}" else result.source
                ))
                // Keep a rolling local transcript backup in CASPER Workspace.
                runCatching {
                    val snapshot = JSONArray()
                    (history + listOf(
                        ChatTurn("user", text),
                        ChatTurn("assistant", result.reply)
                    )).takeLast(40).forEach { turn ->
                        snapshot.put(JSONObject().put("role", turn.role).put("text", turn.content))
                    }
                    workspace.store(
                        WorkspaceArea.BACKUPS,
                        "conversation_latest.json",
                        JSONObject()
                            .put("conversation_id", session)
                            .put("saved_at", System.currentTimeMillis())
                            .put("turns", snapshot)
                            .toString(2).toByteArray(Charsets.UTF_8)
                    )
                }.onFailure { Log.w("CasperWorkspace", "Could not save conversation backup", it) }

                // Archive code/build outputs as immutable local revisions.
                if (taskMode.contains("code", ignoreCase = true) ||
                    taskMode.contains("build", ignoreCase = true) ||
                    text.contains("اكتب كود", ignoreCase = true) ||
                    text.contains("أنشئ كود", ignoreCase = true)) {
                    runCatching {
                        workspace.saveRevision(
                            "assistant_output.txt",
                            result.reply.toByteArray(Charsets.UTF_8),
                            "طلب: ${text.take(300)}"
                        )
                    }.onFailure { Log.w("CasperWorkspace", "Could not archive code output", it) }
                }
                _state.value = _state.value.copy(
                    busy = false,
                    mood = result.mood,
                    expression = when {
                        result.mood.contains("فرح") || result.mood.contains("متفاعل") -> "happy"
                        result.mood.contains("قلق") || result.mood.contains("متأمل") -> "thinking"
                        else -> "neutral"
                    },
                    mode = if (result.source == "cloud") "متصل" else "محلي"
                )
            } catch (exception: Exception) {
                Log.e("CasperViewModel", "Chat submission failed", exception)
                CasperErrorLogger.record(
                    getApplication<Application>(),
                    "chat/${taskMode}/provider=${providerOverride ?: connectionProvider}",
                    exception
                )
                val errorReply = if (imageUri != null || capturedBitmap != null || attachmentUri != null || videoUri != null) {
                    "تعذّر تحليل الصورة. يمكنك إرسال رسالة نصية، أو مراجعة سجل الأخطاء من أدوات كاسبر."
                } else {
                    "تعذّر إكمال الرد بسبب خطأ داخلي: ${exception.localizedMessage ?: exception.javaClass.simpleName}. لم تُحذف رسالتك؛ افتح سجل الأخطاء من أدوات كاسبر."
                }
                // Persist the failure reply: the Room message observer replaces transient UI state.
                runCatching {
                    dao.insertMessage(
                        ChatMessageEntity(
                            conversationId = session,
                            text = errorReply,
                            fromUser = false,
                            source = "error"
                        )
                    )
                }.onFailure { dbError ->
                    Log.e("CasperViewModel", "Could not persist chat error", dbError)
                    _state.value = _state.value.copy(
                        messages = _state.value.messages + ChatMessage(
                            System.currentTimeMillis(), errorReply, false, "error"
                        )
                    )
                }
                _state.value = _state.value.copy(busy = false)
            }
        }
    }

    private fun shouldSearchWeb(text: String): Boolean {
        val value = text.trim().lowercase(Locale("ar"))
        val cues = listOf(
            "ابحث", "بحث في الإنترنت", "ابحث في الانترنت", "على الإنترنت", "على الانترنت",
            "آخر الأخبار", "اخر الاخبار", "اليوم", "حالياً", "حاليا", "最新", "آخر تحديث",
            "اخر تحديث", "سعر اليوم", "ما الجديد", "مصادر", "مواقع"
        )
        return cues.any { value.contains(it) }
    }

    private fun extractSearchQuery(text: String): String {
        return text.trim()
            .removePrefix("ابحث عن").removePrefix("ابحث لي عن")
            .removePrefix("ابحث في الإنترنت عن").removePrefix("ابحث في الانترنت عن")
            .trim().ifBlank { text.trim() }
    }


    private fun prepareAttachment(uri: Uri): Triple<String, String, String> {
        val resolver = getApplication<Application>().contentResolver
        val mime = resolver.getType(uri)?.lowercase() ?: "application/octet-stream"
        require(!mime.startsWith("video/")) { "Video analysis is not enabled yet" }
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "attachment"
        val bytes = resolver.openInputStream(uri)?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                require(total <= 12 * 1024 * 1024) { "Attachment exceeds 12 MB" }
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        } ?: error("Unable to read selected attachment")
        require(bytes.isNotEmpty()) { "Selected attachment is empty" }
        return Triple(Base64.encodeToString(bytes, Base64.NO_WRAP), mime, name)
    }

    private fun prepareImage(uri: Uri): Pair<String, String> {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        getApplication<Application>().contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        } ?: error("Unable to read selected image")
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Selected file is not an image" }

        var sampleSize = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > 2048) sampleSize *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = getApplication<Application>().contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: error("Unable to decode selected image")
        return prepareBitmap(bitmap)
    }

    private fun prepareVideoContactSheet(uri: Uri): Bitmap {
        val retriever = MediaMetadataRetriever()
        val frames = mutableListOf<Pair<Long, Bitmap>>()
        try {
            retriever.setDataSource(getApplication<Application>(), uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?: error("Unable to read video duration")
            require(durationMs > 0L) { "The selected video is empty or unreadable" }
            require(durationMs <= 5 * 60 * 1000L) { "Video analysis is limited to clips up to 5 minutes" }

            val sampleTimes = (0..5).map { index -> durationMs * index / 5 }
            sampleTimes.forEach { timeMs ->
                retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?.let { frame -> frames.add(timeMs to frame) }
            }
            require(frames.isNotEmpty()) { "No readable frames could be extracted from the video" }

            val cellWidth = 320
            val imageHeight = 180
            val cellHeight = 204
            val columns = 3
            val rows = (frames.size + columns - 1) / columns
            val sheet = Bitmap.createBitmap(cellWidth * columns, cellHeight * rows, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(sheet)
            canvas.drawColor(android.graphics.Color.BLACK)
            val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                textSize = 16f
            }

            frames.forEachIndexed { index, entry ->
                val (timeMs, frame) = entry
                val column = index % columns
                val row = index / columns
                val left = (column * cellWidth).toFloat()
                val top = (row * cellHeight).toFloat()
                val scale = minOf(cellWidth.toFloat() / frame.width, imageHeight.toFloat() / frame.height)
                val width = frame.width * scale
                val height = frame.height * scale
                val destination = RectF(
                    left + (cellWidth - width) / 2f,
                    top + (imageHeight - height) / 2f,
                    left + (cellWidth + width) / 2f,
                    top + (imageHeight + height) / 2f
                )
                canvas.drawBitmap(frame, null, destination, imagePaint)
                val seconds = timeMs / 1000.0
                canvas.drawText("Frame ${index + 1} • ${"%.1f".format(Locale.US, seconds)}s", left + 8f, top + 198f, labelPaint)
                frame.recycle()
            }
            return sheet
        } finally {
            frames.forEach { (_, frame) -> if (!frame.isRecycled) frame.recycle() }
            retriever.release()
        }
    }

    private fun prepareBitmap(bitmap: Bitmap): Pair<String, String> {
        val scale = minOf(1.0, 1024.0 / maxOf(bitmap.width, bitmap.height))
        val normalized = if (scale < 1.0) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).roundToInt().coerceAtLeast(1),
                (bitmap.height * scale).roundToInt().coerceAtLeast(1),
                true
            )
        } else bitmap
        val output = ByteArrayOutputStream()
        check(normalized.compress(Bitmap.CompressFormat.JPEG, 85, output)) { "Unable to compress selected image" }
        if (normalized !== bitmap) normalized.recycle()
        val bytes = output.toByteArray()
        return "data:image/jpeg;base64,${Base64.encodeToString(bytes, Base64.NO_WRAP)}" to saveImage(bytes, "jpg")
    }

    private fun saveImage(bytes: ByteArray, extension: String): String {
        val directory = File(getApplication<Application>().filesDir, "casper_media")
        check(directory.exists() || directory.mkdirs()) { "Unable to create local image storage" }
        val file = File(directory, "${UUID.randomUUID()}.$extension")
        file.writeBytes(bytes)
        return file.absolutePath
    }

    fun clear() {
        viewModelScope.launch(Dispatchers.IO) {
            initialization.await()
            dao.getConversationImages(session).forEach { path ->
                if (!File(path).delete()) Log.w("CasperViewModel", "Unable to delete local image file")
            }
            dao.clearConversation(session)
        }
    }

    fun createMiniApp(name: String, kind: String = "مخصص"): Boolean {
        val cleanName = name.trim().take(40)
        if (cleanName.isEmpty()) return false
        viewModelScope.launch(Dispatchers.IO) {
            val miniApp = MiniAppEntity(
                id = UUID.randomUUID().toString(),
                name = cleanName,
                kind = kind
            )
            dao.insertMiniApp(miniApp)
            _state.value = _state.value.copy(miniApps = dao.getMiniApps())
        }
        return true
    }

    fun deleteMiniApp(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.deleteMiniApp(id)
            _state.value = _state.value.copy(miniApps = dao.getMiniApps())
        }
    }

    private suspend fun learnFromInstruction(text: String) {
        val normalized = text.trim()
        val prefixes = listOf("تذكر أن ", "تذكري أن ", "احفظ أن ")
        val fact = prefixes.firstOrNull { normalized.startsWith(it) }
            ?.let { normalized.removePrefix(it).trim().trimEnd('.', '!', '؟') }
        if (!fact.isNullOrBlank()) {
            if (!memory.contains(fact)) {
                memory.add(fact)
                while (memory.size > 100) memory.removeAt(0)
                secureMemory.save(memory)
            }
        }

        if (normalized.startsWith("انسَ ") || normalized.startsWith("انسى ")) {
            val forgotten = normalized.removePrefix("انسَ ").removePrefix("انسى ").trim()
            val forgottenFacts = memory.filter { it.contains(forgotten) }
            forgottenFacts.forEach { memory.remove(it) }
            secureMemory.save(memory)
        }
    }

    override fun onCleared() {
        super.onCleared()
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        database.close()
    }

}
