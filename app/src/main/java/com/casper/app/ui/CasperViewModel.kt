package com.casper.app.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.Log
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.casper.app.data.CasperDatabase
import com.casper.app.BuildConfig
import com.casper.app.data.ChatMessage
import com.casper.app.data.ChatMessageEntity
import com.casper.app.data.ChatRepository
import com.casper.app.data.ChatTurn
import com.casper.app.data.DeviceIdentity
import com.casper.app.data.SavedMemoryEntity
import com.casper.app.data.SelfUpdateRepository
import com.casper.app.data.MiniAppEntity
import com.casper.app.data.ProviderConnection
import com.casper.app.data.ProviderConnectionStore
import com.casper.app.data.ProviderConnectionSummary
import com.casper.app.data.InstalledAppSummary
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

private const val WELCOME_MESSAGE = "أهلاً! أنا كاسبر. ما الذي يشغل بالك اليوم؟"

data class CasperState(
    val messages: List<ChatMessage> = listOf(ChatMessage(-1, WELCOME_MESSAGE, false, "local")),
    val busy: Boolean = false,
    val mood: String = "فضولي",
    val mode: String = "هجين",
    val personality: String = "فضولي",
    val expression: String = "neutral",
    val speaking: Boolean = false,
    val avatarPath: String? = null,
    val voiceName: String = "افتراضي",
    val voiceProfile: String = "ثنائي",
    val screenText: String = "",
    val miniApps: List<MiniAppEntity> = emptyList(),
    val activeProvider: String = "casper",
    val installedApps: List<InstalledAppSummary> = emptyList()
)

class CasperViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("casper_learning", android.content.Context.MODE_PRIVATE)
    private val connectionPrefs = app.getSharedPreferences("casper_connection", android.content.Context.MODE_PRIVATE)
    private val providerConnectionStore = ProviderConnectionStore(app)
    private val personalityPrefs = app.getSharedPreferences("casper_personality", android.content.Context.MODE_PRIVATE)
    private val securityPrefs = app.getSharedPreferences("casper_security", android.content.Context.MODE_PRIVATE)
    private val voicePrefs = app.getSharedPreferences("casper_voice", android.content.Context.MODE_PRIVATE)
    private val database = CasperDatabase.create(app)
    private val dao = database.casperDao()
    val deviceBindingId = DeviceIdentity.hashedAndroidId(app)
    private val memory = mutableListOf<String>()
    private var speechReady = false
    private var textToSpeech: TextToSpeech? = null
    private var repo = createRepository()
    private val selfUpdater = SelfUpdateRepository(app)
    val serverUrl: String
        get() = connectionPrefs.getString("server_url", BuildConfig.DEFAULT_API_BASE).orEmpty()
    val appToken: String
        get() = providerConnectionStore.apiKey("casper").ifBlank {
            connectionPrefs.getString("app_token", BuildConfig.APP_API_TOKEN).orEmpty()
        }
    private val initialProvider = connectionPrefs.getString("active_provider", "casper")
        ?.takeIf { it in PROVIDER_IDS } ?: "casper"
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
            avatarPath = initialAvatar,
            voiceProfile = voiceProfile,
            activeProvider = initialProvider
        )
    )
    val state: StateFlow<CasperState> = _state

    private val initialization = viewModelScope.async(Dispatchers.IO) {
        val oldMemory = prefs.getStringSet("memory", emptySet()).orEmpty()
        dao.insertMemories(oldMemory.map { SavedMemoryEntity(it) })
        if (oldMemory.isNotEmpty()) prefs.edit().remove("memory").apply()
        memory.addAll(dao.getMemories().map { it.fact })
    }

    init {
        migrateLegacyAppToken()
        textToSpeech = TextToSpeech(app) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val languageResult = textToSpeech?.setLanguage(Locale("ar"))
                speechReady = languageResult != TextToSpeech.LANG_MISSING_DATA &&
                    languageResult != TextToSpeech.LANG_NOT_SUPPORTED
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

    fun send(text: String) {
        val clean = text.trim()
        val hasFemale = clean.contains("أنثى") || clean.contains("أنثوية") || clean.contains("امرأة")
        val hasMale = clean.contains("ذكر") || clean.contains("رجولة") || clean.contains("رجل")
        if (hasFemale || hasMale || clean.contains("ثنائي")) {
            val profile = if (clean.contains("ثنائي") || (hasFemale && hasMale)) {
                "ثنائي"
            } else if (hasFemale) {
                "أنثى"
            } else {
                "ذكر"
            }
            setVoiceProfile(profile)
            val confirmation = if (profile == "ثنائي") {
                "فعّلت وضع الصوت الثنائي: أنثى وذكر بالتناوب."
            } else {
                "فعّلت صوت $profile دون تغيير أوامر الشخصية أو الأسلوب."
            }
            _state.value = _state.value.copy(
                messages = _state.value.messages + ChatMessage(
                    System.currentTimeMillis(),
                    confirmation,
                    false,
                    "local"
                )
            )
            if (clean.matches(Regex("^(أريد |اجعل |استعمل |اختر )?(صوت)?.*(أنثى|ذكر|ثنائي).*$"))) {
                return
            }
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
        submit(clean, null, null, "chat")
    }

    fun sendInMode(text: String, mode: String) {
        val clean = text.trim()
        submit(clean, null, null, mode)
    }

    fun analyzeImage(uri: Uri, question: String) {
        val prompt = question.trim().ifEmpty {
            "حلل الصورة المرفقة، وصف ما يظهر فيها، وميّز بوضوح بين ما تراه وما تستنتجه."
        }
        submit(prompt, uri, null, "analyze")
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
                onResult("تعذرت الترجمة. تحقق من إعدادات الخادم واتصال الإنترنت.")
                _state.value = _state.value.copy(busy = false)
            }
        }
    }

    fun saveConnectionSettings(serverUrl: String, appToken: String): Boolean {
        val normalizedUrl = serverUrl.trim().trimEnd('/') + "/"
        val uri = Uri.parse(normalizedUrl)
        if (uri.host.isNullOrBlank() ||
            uri.encodedAuthority?.contains('@') == true ||
            uri.scheme !in setOf("https", "http") ||
            (uri.scheme == "http" && !BuildConfig.ALLOW_CLEARTEXT_TRAFFIC) ||
            appToken.any { it == '\n' || it == '\r' }
        ) return false
        connectionPrefs.edit().putString("server_url", normalizedUrl).apply()
        if (appToken.isNotBlank()) {
            providerConnectionStore.saveApiKey("casper", appToken.trim())
        }
        repo = createRepository()
        return true
    }

    fun providerConnectionSummaries(): List<ProviderConnectionSummary> {
        val summaries = mutableListOf(
            ProviderConnectionSummary(
                id = "casper",
                label = "CASPER",
                endpoint = serverUrl,
                model = "",
                hasApiKey = appToken.isNotBlank()
            )
        )
        listOf("chatgpt", "openai", "claude").forEach { id ->
            val config = providerConnectionStore.load(id)
            summaries.add(
                ProviderConnectionSummary(
                    id = id,
                    label = providerLabel(id),
                    endpoint = config.endpoint,
                    model = config.model,
                    hasApiKey = config.apiKey.isNotBlank()
                )
            )
        }
        return summaries
    }

    fun saveProviderConnection(
        providerId: String,
        endpoint: String,
        model: String,
        apiKey: String
    ): Boolean {
        if (providerId == "casper") {
            return saveConnectionSettings(endpoint, apiKey)
        }
        if (providerId !in EXTERNAL_PROVIDER_IDS) return false

        val normalizedEndpoint = normalizeSecureEndpoint(endpoint) ?: return false
        val cleanModel = model.trim()
        val cleanApiKey = apiKey.trim()
        if (cleanModel.isBlank() || cleanApiKey.any { it == '\n' || it == '\r' }) return false
        val existingKey = providerConnectionStore.apiKey(providerId)
        providerConnectionStore.save(
            providerId,
            normalizedEndpoint,
            cleanModel,
            cleanApiKey.ifBlank { existingKey }
        )
        return true
    }

    fun clearProviderApiKey(providerId: String) {
        if (providerId == "casper") {
            providerConnectionStore.removeApiKey("casper")
            connectionPrefs.edit().remove("app_token").apply()
            repo = createRepository()
        } else if (providerId in EXTERNAL_PROVIDER_IDS) {
            providerConnectionStore.removeApiKey(providerId)
        }
    }

    fun setActiveProvider(providerId: String) {
        if (providerId !in PROVIDER_IDS) return
        connectionPrefs.edit().putString("active_provider", providerId).apply()
        _state.value = _state.value.copy(activeProvider = providerId)
    }

    fun scanInstalledApps() {
        viewModelScope.launch(Dispatchers.IO) {
            val packageManager = getApplication<Application>().packageManager
            val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val apps = packageManager.queryIntentActivities(launcherIntent, 0)
                .mapNotNull { resolve ->
                    val activity = resolve.activityInfo ?: return@mapNotNull null
                    InstalledAppSummary(
                        packageName = activity.packageName,
                        label = resolve.loadLabel(packageManager).toString()
                    )
                }
                .distinctBy(InstalledAppSummary::packageName)
                .sortedBy(InstalledAppSummary::label)
            _state.value = _state.value.copy(installedApps = apps)
        }
    }

    fun openInstalledApp(packageName: String): Boolean {
        val launchIntent = getApplication<Application>().packageManager
            .getLaunchIntentForPackage(packageName) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        getApplication<Application>().startActivity(launchIntent)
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
                val (releaseName, apkUri) = selfUpdater.downloadLatestUpdate()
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

    fun checkConnection(onResult: (String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val message = try {
                val health = repo.checkHealth()
                if (health.status != "ok") {
                    "استجاب الخادم بحالة غير متوقعة: ${health.status}."
                } else {
                    val cloud = if (health.cloudConfigured) {
                        "مزود الذكاء الاصطناعي مضبوط."
                    } else {
                        "الخادم متصل، لكن مزود الذكاء الاصطناعي غير مضبوط."
                    }
                    val binding = if (health.deviceBound) {
                        "ربط الجهاز مضبوط."
                    } else {
                        "ربط الجهاز غير مضبوط."
                    }
                    "الاتصال بالخادم ناجح. $cloud $binding"
                }
            } catch (exception: Exception) {
                Log.e("CasperViewModel", "Server health check failed", exception)
                "تعذر الاتصال بالخادم: ${exception.message ?: "تحقق من الإنترنت ورابط الخادم."}"
            }
            viewModelScope.launch(Dispatchers.Main) { onResult(message) }
        }
    }

    fun checkProviderConnection(providerId: String, onResult: (String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val message = try {
                if (providerId == "casper") {
                    val health = repo.checkHealth()
                    if (health.status != "ok") error("استجابة الخادم غير متوقعة.")
                    "اتصال CASPER ناجح؛ ${if (health.cloudConfigured) "مزود الخادم مضبوط" else "مزود الخادم غير مضبوط"}."
                } else {
                    require(providerId in EXTERNAL_PROVIDER_IDS) { "المزوّد غير معروف." }
                    repo.checkProviderConnection(providerConnectionStore.load(providerId))
                    "اتصال ${providerLabel(providerId)} ناجح."
                }
            } catch (exception: Exception) {
                Log.e("CasperViewModel", "Provider connectivity check failed for $providerId", exception)
                exception.message ?: "تعذر الاتصال بمزوّد ${providerLabel(providerId)}."
            }
            viewModelScope.launch(Dispatchers.Main) { onResult(message) }
        }
    }

    fun installUpdate(uri: Uri): String {
        val context = getApplication<Application>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            return try {
                context.startActivity(
                    Intent(
                        android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                "اسمح لكاسبر بتثبيت تطبيقات غير معروفة، ثم اضغط «تثبيت التحديث» مجدداً."
            } catch (exception: Exception) {
                Log.e("CasperViewModel", "Unable to open unknown-app settings", exception)
                "تعذر فتح إعدادات السماح بالتثبيت."
            }
        }
        return try {
            val intent = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "فُتح مثبّت Android؛ أكّد التثبيت من النظام."
        } catch (exception: Exception) {
            Log.e("CasperViewModel", "Unable to launch Android package installer", exception)
            "تعذر فتح مثبت Android لهذا الملف."
        }
    }

    private fun createRepository() = ChatRepository(
        baseUrl = serverUrl,
        appToken = appToken,
        deviceId = deviceBindingId
    )

    private fun submit(text: String, imageUri: Uri?, capturedBitmap: Bitmap?, taskMode: String) {
        if (text.isBlank() || _state.value.busy) return
        val selectedProvider = _state.value.activeProvider
        _state.value = _state.value.copy(busy = true)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                initialization.await()
                learnFromInstruction(text)
                val image = imageUri?.let(::prepareImage) ?: capturedBitmap?.let(::prepareBitmap)
                val history = dao.getRecentMessages(session, 20).asReversed().map {
                    ChatTurn(if (it.fromUser) "user" else "assistant", it.text)
                }
                dao.insertMessage(ChatMessageEntity(
                    conversationId = session,
                    text = text,
                    fromUser = true,
                    imagePath = image?.second
                ))
                val result = if (selectedProvider == "casper") {
                    repo.answer(
                        text,
                        session,
                        memory.toList(),
                        history,
                        image?.first,
                        taskMode,
                        personalityPrompt(initialPersonality)
                    )
                } else {
                    repo.answerWithProvider(
                        providerConnectionStore.load(selectedProvider),
                        text,
                        session,
                        memory.toList(),
                        history,
                        image?.first,
                        taskMode,
                        personalityPrompt(initialPersonality)
                    )
                }
                dao.insertMessage(ChatMessageEntity(
                    conversationId = session,
                    text = result.reply,
                    fromUser = false,
                    source = result.source
                ))
                _state.value = _state.value.copy(
                    busy = false,
                    mood = result.mood,
                    expression = when {
                        result.mood.contains("فرح") || result.mood.contains("متفاعل") -> "happy"
                        result.mood.contains("قلق") || result.mood.contains("متأمل") -> "thinking"
                        else -> "neutral"
                    },
                    mode = if (result.source == "cloud" || selectedProvider != "casper") "متصل" else "محلي"
                )
            } catch (exception: Exception) {
                Log.e("CasperViewModel", "Image analysis failed", exception)
                _state.value = _state.value.copy(
                    messages = _state.value.messages + ChatMessage(
                        System.currentTimeMillis(),
                        exception.message?.takeIf { it.isNotBlank() }?.take(240)
                            ?: if (imageUri != null || capturedBitmap != null) {
                                "تعذّر تحليل الصورة. تحقق من الاتصال وإعدادات المزوّد."
                            } else {
                                "تعذّر حفظ المحادثة على هذا الجهاز. تحقق من مساحة التخزين."
                            },
                        false,
                        "local"
                    ),
                    busy = false
                )
            }
        }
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
                dao.insertMemory(SavedMemoryEntity(fact))
                memory.add(fact)
                while (memory.size > 20) {
                    dao.deleteMemory(memory.removeAt(0))
                }
            }
        }

        if (normalized.startsWith("انسَ ") || normalized.startsWith("انسى ")) {
            val forgotten = normalized.removePrefix("انسَ ").removePrefix("انسى ").trim()
            val forgottenFacts = memory.filter { it.contains(forgotten) }
            forgottenFacts.forEach {
                dao.deleteMemory(it)
                memory.remove(it)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        database.close()
    }

    private fun normalizeSecureEndpoint(value: String): String? {
        val trimmed = value.trim().trimEnd('/')
        val uri = Uri.parse(trimmed)
        if (uri.scheme != "https" || uri.host.isNullOrBlank() ||
            uri.encodedAuthority?.contains('@') == true ||
            uri.query != null || uri.fragment != null
        ) return null
        return trimmed
    }

    private fun migrateLegacyAppToken() {
        val legacyToken = connectionPrefs.getString("app_token", null)
        if (!legacyToken.isNullOrBlank() && !providerConnectionStore.hasApiKey("casper")) {
            providerConnectionStore.saveApiKey("casper", legacyToken)
            connectionPrefs.edit().remove("app_token").apply()
        }
    }

    private fun providerLabel(id: String): String = when (id) {
        "chatgpt" -> "ChatGPT"
        "openai" -> "OpenAI"
        "claude" -> "Claude"
        else -> "CASPER"
    }

    companion object {
        private val EXTERNAL_PROVIDER_IDS = setOf("chatgpt", "openai", "claude")
        private val PROVIDER_IDS = EXTERNAL_PROVIDER_IDS + "casper"
    }
}
