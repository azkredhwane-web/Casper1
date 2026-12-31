package com.casper.app.ui

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.location.LocationManager
import android.net.Uri
import android.provider.Settings
import android.provider.CalendarContract
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.core.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.casper.app.data.ChatMessage
import com.casper.app.workspace.CasperWorkspaceActivity
import com.casper.app.search.CasperSearchActivity
import com.casper.app.monitor.CasperMonitorActivity
import com.casper.app.CasperDeviceAccessActivity
import com.casper.app.service.CasperOverlayService
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

private val Navy = Color(0xFF101827)
private val Panel = Color(0xFF1D2A3D)
private val Cyan = Color(0xFF53D7F5)

@Composable
fun CasperApp(vm: CasperViewModel) {
    val context = LocalContext.current
    val state by vm.state.collectAsState()
    val voicePrefs = remember(context) { context.getSharedPreferences("casper_voice", Context.MODE_PRIVATE) }
    var input by remember { mutableStateOf("") }
    var directChatGPT by remember { mutableStateOf(state.connectionProvider == "chatgpt") }
    LaunchedEffect(state.connectionProvider) {
        directChatGPT = state.connectionProvider == "chatgpt"
    }
    var autoSpeak by remember(voicePrefs) { mutableStateOf(voicePrefs.getBoolean("auto_speak", true)) }
    var voiceStatus by remember { mutableStateOf("") }
    var showVoiceMenu by remember { mutableStateOf(false) }
    var showDreams by remember { mutableStateOf(false) }
    var showTools by remember { mutableStateOf(false) }
    var showRoom by remember { mutableStateOf(false) }
    var showGemi by remember { mutableStateOf(false) }
    var showGames by remember { mutableStateOf(false) }
    var showTemplates by remember { mutableStateOf(false) }
    var showReactions by remember { mutableStateOf(false) }
    var showAppearance by remember { mutableStateOf(false) }
    var showMainMenu by remember { mutableStateOf(false) }
    var showToolHub by remember { mutableStateOf(false) }
    val appearancePrefs = remember(context) { context.getSharedPreferences("casper_appearance", Context.MODE_PRIVATE) }
    val robotWindowPrefs = remember(context) { context.getSharedPreferences("casper_robot_window", Context.MODE_PRIVATE) }
    var showRobotWindow by remember(robotWindowPrefs) { mutableStateOf(robotWindowPrefs.getBoolean("visible", true)) }
    var appearanceMode by remember { mutableStateOf(appearancePrefs.getString("mode", "auto") ?: "auto") }
    var selectedAppearance by remember { mutableStateOf(appearancePrefs.getString("style", "ghost") ?: "ghost") }
    var currentAppearance by remember { mutableStateOf(selectedAppearance) }
    var avatarEffect by remember { mutableStateOf("") }
    var botBubble by remember { mutableStateOf("المسني لأتفاعل معك!") }
    var pokeCount by remember { mutableStateOf(0) }
    var lastPokeAt by remember { mutableStateOf(0L) }
    var lastActivityAt by remember { mutableStateOf(System.currentTimeMillis()) }
    var lastAutonomousAt by remember { mutableStateOf(0L) }
    var autonomousCycle by remember { mutableStateOf(0) }
    var selfChosenLook by remember { mutableStateOf<String?>(null) }
    var demoExpression by remember { mutableStateOf(state.expression) }
    var demoMood by remember { mutableStateOf(state.mood) }

    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val recognized = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!recognized.isNullOrBlank()) {
                input = recognized
                voiceStatus = "تم تحويل كلامك إلى نص؛ اضغط إرسال لإرساله."
            } else {
                voiceStatus = "لم يتم التعرف على كلام واضح."
            }
        }
    }
    val attachmentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            lastActivityAt = System.currentTimeMillis()
            vm.sendAttachment(uri, input, if (directChatGPT) "chatgpt" else "casper")
            input = ""
            voiceStatus = ""
        }
    }
    val microphonePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            try {
                speechLauncher.launch(
                    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar")
                        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                )
            } catch (_: ActivityNotFoundException) {
                voiceStatus = "لا تتوفر خدمة التعرف على الكلام في هذا الجهاز."
            }
        } else {
            voiceStatus = "اسمح باستخدام الميكروفون لتفعيل الإدخال الصوتي."
        }
    }
    LaunchedEffect(botBubble) {
        if (botBubble.isNotBlank()) {
            delay(2400)
            botBubble = ""
            demoMood = state.mood
            demoExpression = state.expression
            avatarEffect = ""
        }
    }
    // Connect only new live turns to the existing robot animation.
    // Historical messages loaded at startup must not trigger a false reaction.
    var lastRobotMessageId by remember { mutableStateOf<Long?>(null) }
    var waitingForRobotReply by remember { mutableStateOf(false) }
    LaunchedEffect(state.messages.lastOrNull()?.id, state.busy, state.mood) {
        val latest = state.messages.lastOrNull() ?: return@LaunchedEffect
        if (latest.id == -1L || latest.id == lastRobotMessageId) return@LaunchedEffect

        val isNewUserTurn = latest.fromUser && state.busy
        val isNewRobotReply = !latest.fromUser && waitingForRobotReply
        if (!isNewUserTurn && !isNewRobotReply) return@LaunchedEffect

        lastRobotMessageId = latest.id
        lastActivityAt = System.currentTimeMillis()
        selfChosenLook = null

        val reaction = robotReactionForMessage(
            text = latest.text,
            fromUser = latest.fromUser,
            modelMood = state.mood
        )
        demoMood = reaction.mood
        demoExpression = reaction.expression
        avatarEffect = reaction.emoji
        botBubble = if (latest.fromUser) {
            waitingForRobotReply = true
            val preview = latest.text.trim().replace("\\s+".toRegex(), " ").take(72)
            "${reaction.prefix}${if (preview.isNotBlank()) " «$preview»" else ""}"
        } else {
            waitingForRobotReply = false
            val preview = latest.text.trim().replace("\\s+".toRegex(), " ").take(96)
            if (preview.isBlank()) reaction.prefix else "${reaction.prefix} $preview"
        }

        if (appearanceMode == "auto" && currentAppearance != "uploaded") {
            currentAppearance = reaction.appearance
        }
    }
    LaunchedEffect(appearanceMode, state.mood, state.messages.size, avatarEffect, selfChosenLook) {
        if (appearanceMode == "auto" && currentAppearance != "uploaded") {
            currentAppearance = selfChosenLook ?: when {
                avatarEffect == "🌸" || avatarEffect == "🎁💗" || avatarEffect == "✨" -> "flower"
                avatarEffect == "🍬" -> "candy"
                avatarEffect == "🔨" || avatarEffect == "💥" -> "comic"
                avatarEffect == "😊" -> "sunny"
                avatarEffect == "🤔" -> "night"
                avatarEffect == "😌" -> "mint"
                state.mood.contains("فرح") || state.mood.contains("متفاعل") -> "sunny"
                state.mood.contains("حزن") -> "moon"
                state.mood.contains("متأمل") || state.mood.contains("قلق") -> "night"
                else -> listOf("ghost", "blue", "mint")[(state.messages.size + avatarEffect.length) % 3]
            }
        }
    }
    // Casper may initiate a brief self-expression while the user is away.
    // This is a lightweight character behavior, not a change to the AI reply engine.
    LaunchedEffect(appearanceMode, state.busy, state.messages.size) {
        while (true) {
            delay(15000)
            val now = System.currentTimeMillis()
            val idleLongEnough = now - lastActivityAt >= 60000L
            val cooldownPassed = now - lastAutonomousAt >= 120000L
            if (appearanceMode == "auto" && !state.busy && state.messages.isNotEmpty() &&
                idleLongEnough && cooldownPassed && botBubble.isBlank()) {
                autonomousCycle += 1
                lastAutonomousAt = now
                val moment = autonomousCycle % 4
                val selfExpression = when (moment) {
                    0 -> Triple("😊", "happy", "أشعر بالمرح اليوم! 👻")
                    1 -> Triple("🤔", "thinking", "دعني أغيّر هيئتي قليلاً… ما رأيك؟")
                    2 -> Triple("😌", "calm", "سأستريح قليلاً بهذا المظهر.")
                    else -> Triple("✨", "surprised", "فكرة! أريد تجربة مظهر جديد.")
                }
                demoMood = when (moment) {
                    0 -> "مرح"
                    1 -> "متأمل"
                    2 -> "هادئ"
                    else -> "متحمس"
                }
                demoExpression = selfExpression.second
                avatarEffect = selfExpression.first
                selfChosenLook = when (moment) {
                    0 -> "sunny"
                    1 -> "night"
                    2 -> "mint"
                    else -> "flower"
                }
                currentAppearance = selfChosenLook!!
                botBubble = selfExpression.third
            }
        }
    }
    LaunchedEffect(state.messages.size, state.busy, autoSpeak, state.speechReady) {
        if (autoSpeak && state.speechReady && state.messages.isNotEmpty() && !state.busy) {
            val latest = state.messages.last()
            if (!latest.fromUser && latest.id != -1L) vm.speak(latest.text)
        }
    }
    if (showAppearance) {
        AlertDialog(
            onDismissRequest = { showAppearance = false },
            title = { Text("مظهر كاسبر") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("طريقة تغيير المظهر", fontWeight = FontWeight.Bold)
                    listOf("auto" to "تلقائي حسب الحالة", "ask" to "بطلب المستخدم", "fixed" to "تثبيت مظهر محدد").forEach { (mode, label) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = appearanceMode == mode,
                                onClick = {
                                    appearanceMode = mode
                                    appearancePrefs.edit().putString("mode", mode).apply()
                                    if (mode == "fixed") currentAppearance = selectedAppearance
                                }
                            )
                            Text(label, color = Color.White)
                        }
                    }
                    Divider()
                    Text("اختر الشكل", fontWeight = FontWeight.Bold)
                    listOf(
                        "ghost" to "👻 الشبح الأبيض",
                        "blue" to "💙 الشبح الأزرق",
                        "mint" to "🟢 الشبح النعناعي",
                        "flower" to "🌸 الشبح المزهر",
                        "candy" to "🍬 شبح الحلوى",
                        "gold" to "⭐ الشبح الذهبي",
                        "night" to "🌙 الشبح الليلي",
                        "comic" to "💥 الشبح الكرتوني"
                    ).forEach { (style, label) ->
                        TextButton(onClick = {
                            selectedAppearance = style
                            currentAppearance = style
                            appearanceMode = "fixed"
                            appearancePrefs.edit().putString("style", style).putString("mode", "fixed").apply()
                            showAppearance = false
                            botBubble = "اخترت مظهري الجديد! $label"
                        }) { Text(label, color = Cyan) }
                    }
                    if (state.avatarPath != null) {
                        TextButton(onClick = {
                            currentAppearance = "uploaded"
                            selectedAppearance = "uploaded"
                            appearanceMode = "fixed"
                            appearancePrefs.edit().putString("style", "uploaded").putString("mode", "fixed").apply()
                            showAppearance = false
                        }) { Text("🖼️ العودة إلى صورتي الخاصة", color = Cyan) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAppearance = false }) { Text("إغلاق") } }
        )
    }
    if (showReactions) {
        AlertDialog(
            onDismissRequest = { showReactions = false },
            title = { Text("اختر تفاعلاً مع كاسبر") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("الهدايا والمؤثرات", fontWeight = FontWeight.Bold)
                    listOf(
                        "🔨" to "طرقة كرتونية",
                        "🌸" to "زهور",
                        "🍬" to "حلوى",
                        "🥚" to "بيضة كرتونية",
                        "🎁💗" to "هدية قلب",
                        "💥" to "انفجار كرتوني"
                    ).forEach { (emoji, label) ->
                        TextButton(onClick = {
                            avatarEffect = emoji
                            showReactions = false
                        }) { Text("$emoji  $label") }
                    }
                    Divider()
                    Text("حالة الشخصية", fontWeight = FontWeight.Bold)
                    listOf(
                        Triple("😠", "غاضب", "angry"),
                        Triple("😊", "فرح", "happy"),
                        Triple("😢", "حزين", "sad"),
                        Triple("🥳", "سعيد", "joyful"),
                        Triple("🤔", "متأمل", "thinking"),
                        Triple("😌", "هادئ", "calm")
                    ).forEach { (emoji, label, expression) ->
                        TextButton(onClick = {
                            demoMood = label
                            demoExpression = expression
                            avatarEffect = emoji
                            showReactions = false
                        }) { Text("$emoji  $label") }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showReactions = false }) { Text("إغلاق") }
            }
        )
    }
    Surface(Modifier.fillMaxSize(), color = Navy) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("CASPER", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        showRobotWindow = !showRobotWindow
                        robotWindowPrefs.edit().putBoolean("visible", showRobotWindow).apply()
                    }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                        Text(if (showRobotWindow) "إخفاء الروبوت" else "إظهار الروبوت", color = Cyan, fontSize = 11.sp)
                    }
                    AssistChip(onClick = {}, label = { Text(state.mode) })
                    Box {
                        IconButton(onClick = { showMainMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "قائمة CASPER", tint = Cyan)
                        }
                        DropdownMenu(expanded = showMainMenu, onDismissRequest = { showMainMenu = false }) {
                            DropdownMenuItem(text = { Text("المحادثة") }, onClick = {
                                showDreams = false; showTools = false; showGames = false; showTemplates = false; showToolHub = false; showMainMenu = false
                            })
                            DropdownMenuItem(text = { Text("مساحة الملفات والتنزيلات") }, onClick = {
                                showMainMenu = false
                                context.startActivity(Intent(context, CasperWorkspaceActivity::class.java))
                            })
                            DropdownMenuItem(text = { Text("البحث على الإنترنت") }, onClick = {
                                showMainMenu = false
                                context.startActivity(Intent(context, CasperSearchActivity::class.java))
                            })
                            DropdownMenuItem(text = { Text("الأدوات والملفات") }, onClick = {
                                showTools = true; showDreams = false; showGames = false; showTemplates = false; showMainMenu = false
                            })
                            DropdownMenuItem(text = { Text("دمج الأدوات") }, onClick = { showToolHub = true; showDreams = false; showTools = false; showGames = false; showTemplates = false; showMainMenu = false })
                            DropdownMenuItem(text = { Text("الأحلام والذكريات") }, onClick = {
                                showDreams = true; showTools = false; showGames = false; showTemplates = false; showMainMenu = false
                            })
                            DropdownMenuItem(text = { Text("الألعاب") }, onClick = {
                                showGames = true; showDreams = false; showTools = false; showTemplates = false; showMainMenu = false
                            })
                            DropdownMenuItem(text = { Text("القوالب والتطبيقات") }, onClick = {
                                showTemplates = true; showDreams = false; showTools = false; showGames = false; showMainMenu = false
                            })
                            DropdownMenuItem(text = { Text("إدارة الهاتف والصلاحيات") }, onClick = {
                                showMainMenu = false
                                context.startActivity(Intent(context, CasperDeviceAccessActivity::class.java))
                            })
                            DropdownMenuItem(text = { Text("مراقبة التطبيق وسجل الأخطاء") }, onClick = {
                                showMainMenu = false
                                context.startActivity(Intent(context, CasperMonitorActivity::class.java))
                            })
                            DropdownMenuItem(text = { Text("قطع الاتصال السحابي") }, onClick = {
                                vm.disconnectCloud(); showMainMenu = false
                                Toast.makeText(context, "تم إيقاف الاتصال السحابي؛ سيبقى الوضع المحلي متاحاً.", Toast.LENGTH_SHORT).show()
                            })
                            DropdownMenuItem(text = { Text("إعادة الاتصال السحابي") }, onClick = {
                                val restored = vm.reconnectCloud(); showMainMenu = false
                                Toast.makeText(context, if (restored) "تم تفعيل الاتصال؛ سيُستخدم عند إرسال الرسالة التالية." else "أدخل عنوان الخادم أولاً من الأدوات.", Toast.LENGTH_SHORT).show()
                            })
                            DropdownMenuItem(text = { Text("الغرفة الافتراضية") }, onClick = {
                                showRoom = true; showGemi = false; showMainMenu = false
                            })
                            DropdownMenuItem(text = { Text("GEMI · مهندس المشروع") }, onClick = {
                                showGemi = true; showRoom = false; showMainMenu = false
                            })
                            DropdownMenuItem(text = { Text("المظهر والتفاعلات") }, onClick = {
                                showMainMenu = false; showAppearance = true
                            })
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            if (showRobotWindow) Column(
                Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Panel, Color(0xFF182235))), RoundedCornerShape(20.dp)).padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                if (botBubble.isNotBlank()) {
                    Surface(color = Color(0xFF263B50), shape = RoundedCornerShape(14.dp)) {
                        Text(botBubble, color = Color.White, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                    }
                }
                Row(Modifier.fillMaxWidth().heightIn(min = 116.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(104.dp), verticalArrangement = Arrangement.spacedBy(2.dp), horizontalAlignment = Alignment.Start) {
                    TextButton(onClick = { showAppearance = true }, contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp)) { Text("👻 المظهر", color = Cyan, fontSize = 12.sp) }
                    TextButton(onClick = { showReactions = true }, contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp)) { Text("🎁 التفاعلات", color = Cyan, fontSize = 12.sp) }
                }
                CasperBotFace(demoMood, demoExpression, state.speaking, if (currentAppearance == "uploaded") state.avatarPath else null, avatarEffect, currentAppearance, Modifier.weight(1f)) { x, y ->
                    val now = System.currentTimeMillis()
                    lastActivityAt = now
                    selfChosenLook = null
                    pokeCount = if (now - lastPokeAt < 2200L) pokeCount + 1 else 1
                    lastPokeAt = now
                    val place = when {
                        y < 0.34f -> "الرأس"
                        x < 0.24f || x > 0.76f -> "الجانب"
                        y < 0.72f -> "الوجه"
                        else -> "الجسم"
                    }
                    val reaction = when {
                        pokeCount >= 5 -> Triple("😵", "dizzy", "كفى! لقد جعلتني أدوخ من كثرة الوخز 😂")
                        pokeCount >= 3 -> Triple("😠", "angry", "آه! ثلاث وخزات متتالية؟ أنا منزعج الآن!")
                        pokeCount == 2 -> Triple("😒", "annoyed", "وخزة ثانية؟ بدأت أشك أنك تفعلها عمداً!")
                        place == "الرأس" -> Triple("😳", "surprised", "ماذا؟ لمست رأسي فجأة!")
                        place == "الوجه" -> Triple("😊", "happy", "هاها! انتبه، هذا وجهي!")
                        place == "الجانب" -> Triple("😂", "tickled", "هههه! هذا المكان يدغدغني!")
                        else -> Triple("🤖", "curious", "نعم؟ هل تناديني؟")
                    }
                    demoMood = if (pokeCount >= 3) "منزعج" else if (pokeCount == 1) "متفاجئ" else "مرح"
                    demoExpression = reaction.second
                    avatarEffect = reaction.first
                    if (appearanceMode == "auto") {
                        currentAppearance = when (place) {
                            "الرأس" -> "sunny"
                            "الجانب" -> "flower"
                            "الوجه" -> "mint"
                            else -> "blue"
                        }
                    }
                    botBubble = reaction.third
                }
                Column(
                    Modifier.width(88.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    IconButton(
                        onClick = {
                            if (androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                                try {
                                    speechLauncher.launch(
                                        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar")
                                            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                                    )
                                } catch (_: ActivityNotFoundException) {
                                    voiceStatus = "لا تتوفر خدمة التعرف على الكلام في هذا الجهاز."
                                }
                            } else {
                                microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        enabled = !state.busy,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = "إملاء صوتي", tint = Cyan)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(
                            checked = autoSpeak,
                            onCheckedChange = {
                                autoSpeak = it
                                voicePrefs.edit().putBoolean("auto_speak", it).apply()
                                if (!it) vm.stopSpeaking()
                            },
                            modifier = Modifier.size(width = 48.dp, height = 28.dp)
                        )
                        Text("تلقائي", color = Color.LightGray, fontSize = 9.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                val latestReply = state.messages.lastOrNull { !it.fromUser }
                                if (latestReply != null && !vm.speak(latestReply.text)) {
                                    Toast.makeText(context, "محرك النطق العربي غير جاهز أو غير متوفر.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            enabled = state.messages.any { !it.fromUser },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.VolumeUp, contentDescription = "تشغيل آخر رد", tint = Cyan)
                        }
                        IconButton(
                            onClick = vm::stopSpeaking,
                            enabled = state.speaking,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "إيقاف الصوت", tint = if (state.speaking) Cyan else Color.Gray)
                        }
                    }
                    Box {
                        TextButton(
                            onClick = { showVoiceMenu = true },
                            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp)
                        ) {
                            Text(state.voiceProfile, color = Cyan, fontSize = 10.sp, maxLines = 1)
                        }
                        DropdownMenu(
                            expanded = showVoiceMenu,
                            onDismissRequest = { showVoiceMenu = false }
                        ) {
                            listOf("أنثى", "ذكر", "ثنائي").forEach { profile ->
                                DropdownMenuItem(
                                    text = { Text(profile) },
                                    onClick = { vm.setVoiceProfile(profile); showVoiceMenu = false }
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = { directChatGPT = false },
                            enabled = !state.busy,
                            contentPadding = PaddingValues(horizontal = 3.dp, vertical = 0.dp)
                        ) { Text("CAS", color = if (!directChatGPT) Cyan else Color.LightGray, fontSize = 10.sp) }
                        TextButton(
                            onClick = { directChatGPT = true },
                            enabled = !state.busy,
                            contentPadding = PaddingValues(horizontal = 3.dp, vertical = 0.dp)
                        ) { Text("GPT", color = if (directChatGPT) Cyan else Color.LightGray, fontSize = 10.sp) }
                    }
                }
                }
            }
            Spacer(Modifier.height(3.dp))
            if (showGemi) {
                CasperGemiWorkbench(
                    onAsk = { prompt, mode -> showGemi = false; vm.sendToChatGPT(prompt, mode) },
                    initialCrashLog = vm.readErrorLog(),
                    modifier = Modifier.weight(1f)
                )
            } else if (showRoom) {
                CasperVirtualRoom(
                    mood = demoMood,
                    expression = demoExpression,
                    speaking = state.speaking,
                    avatarPath = if (currentAppearance == "uploaded") state.avatarPath else null,
                    onOpenChat = { showRoom = false },
                    onOpenGemi = { showRoom = false; showGemi = true },
                    onOpenTools = { showRoom = false; showTools = true },
                    onOpenGames = { showRoom = false; showGames = true },
                    onOpenSettings = { showRoom = false; showTools = true }
                )
            } else if (showToolHub) {

                CasperToolHub(Modifier.weight(1f), onBack = { showToolHub = false })
            } else if (showDreams) {
                CasperDreams(Modifier.weight(1f))
            } else if (showTools) {
                CasperTools(
                    query = input,
                    busy = state.busy,
                    deviceId = vm.deviceBindingId,
                    serverUrl = vm.serverUrl,
                    appToken = vm.appToken,
                    connectionProvider = state.connectionProvider,
                    personality = state.personality,
                    screenText = state.screenText,
                    onInputChange = { input = it },
                    onAnalyzeImage = { uri, question ->
                        showTools = false
                        vm.analyzeImage(uri, question)
                    },
                    onAnalyzeBitmap = { bitmap, question ->
                        showTools = false
                        vm.analyzeImage(bitmap, question)
                    },
                    onGenerateImage = { prompt ->
                        showTools = false
                        vm.generateImage(prompt)
                    },
                    onTranslate = { text -> vm.translateText(text) {} },
                    onSendMode = vm::sendInMode,
                    onSaveConnection = vm::saveConnectionSettings,
                    onPersonalityChange = vm::setPersonality,
                    onSetAvatar = vm::setAvatar,
                    onClearAvatar = vm::clearAvatar,
                    availableVoices = vm.availableVoices(),
                    onSetVoice = vm::setVoice,
                    voiceProfile = state.voiceProfile,
                    onSetVoiceProfile = vm::setVoiceProfile,
                    hasAppPin = vm.hasAppPin,
                    onSetAppPin = vm::setAppPin,
                    onClearAppPin = vm::clearAppPin,
                    onSearchFiles = vm::searchPhoneMedia,
                    onCheckUpdate = vm::checkForUpdate,
                    onInstallUpdate = vm::installUpdate,
                    modifier = Modifier.weight(1f)
                )
            } else if (showGames) {
                CasperGames(Modifier.weight(1f))
            } else if (showTemplates) {
                CasperTemplates(
                    modifier = Modifier.weight(1f),
                    miniApps = state.miniApps,
                    onCreateMiniApp = vm::createMiniApp,
                    onDeleteMiniApp = vm::deleteMiniApp,
                    onUseTemplate = { prompt ->
                        showTemplates = false
                        vm.send(prompt)
                    }
                )
            } else {
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), reverseLayout = false, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.messages, key = { it.id }) {
                        MessageBubble(it) {
                            if (!vm.speak(it.text)) {
                                Toast.makeText(
                                    context,
                                    "محرك النطق العربي غير جاهز أو غير متوفر.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                    if (state.busy) item { Text("كاسبر يفكر…", color = Cyan, modifier = Modifier.padding(8.dp)) }
                }
            }
            if (voiceStatus.isNotBlank()) {
                Text(voiceStatus, color = Cyan, fontSize = 11.sp, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = vm::clear) { Icon(Icons.Default.Refresh, null); Text("محادثة جديدة") }
                Text("مالك التطبيق: رضوان علي زروقي", color = Color.Gray, fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterVertically))
            }
            Spacer(Modifier.height(2.dp))
            if (!showDreams) Column(
                Modifier.fillMaxWidth()
                    .background(Panel, RoundedCornerShape(18.dp))
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it; lastActivityAt = System.currentTimeMillis(); selfChosenLook = null },
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 10.dp),
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 16.sp),
                        decorationBox = { inner ->
                            if (input.isEmpty()) Text("اكتب لكاسبر…", color = Color.Gray)
                            inner()
                        }
                    )
                    IconButton(
                        onClick = { attachmentPicker.launch(arrayOf(
                            "image/*", "video/*", "application/pdf",
                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                            "text/*", "application/json", "application/xml"
                        )) },
                        enabled = !state.busy,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.Default.AttachFile, contentDescription = "إرفاق صورة أو فيديو أو مستند أو ملف", tint = Cyan)
                    }
                    IconButton(
                        onClick = {
                            lastActivityAt = System.currentTimeMillis()
                            selfChosenLook = null
                            val requestedStyle = requestedCasperAppearance(input, currentAppearance)
                            if (requestedStyle != null) {
                                currentAppearance = requestedStyle
                                selectedAppearance = requestedStyle
                                appearanceMode = "ask"
                                appearancePrefs.edit().putString("style", requestedStyle).putString("mode", "ask").apply()
                                botBubble = "كما طلبت! غيّرت مظهري. 👻"
                            } else {
                                vm.send(input, if (directChatGPT) "chatgpt" else "casper")
                            }
                            input = ""
                            voiceStatus = ""
                        },
                        enabled = !state.busy && input.isNotBlank(),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.Default.ArrowUpward, contentDescription = "إرسال", tint = Cyan)
                    }
                }
            }
        }
    }
}

@Composable
private fun CasperTools(
    query: String,
    busy: Boolean,
    deviceId: String,
    serverUrl: String,
    appToken: String,
    connectionProvider: String,
    personality: String,
    screenText: String,
    hasAppPin: Boolean,
    onSetAppPin: (String) -> Boolean,
    onClearAppPin: () -> Unit,
    onSearchFiles: (String) -> List<String>,
    onInputChange: (String) -> Unit,
    onAnalyzeImage: (Uri, String) -> Unit,
    onAnalyzeBitmap: (Bitmap, String) -> Unit,
    onGenerateImage: (String) -> Unit,
    onTranslate: (String) -> Unit,
    onSendMode: (String, String) -> Unit,
    onSaveConnection: (String, String, String) -> Boolean,
    onPersonalityChange: (String) -> Unit,
    onSetAvatar: (Uri) -> Boolean,
    onClearAvatar: () -> Unit,
    availableVoices: List<Pair<String, String>>,
    onSetVoice: (String) -> Unit,
    voiceProfile: String,
    onSetVoiceProfile: (String) -> Unit,
    onCheckUpdate: ((String, Uri?) -> Unit) -> Unit,
    onInstallUpdate: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var status by remember { mutableStateOf("") }
    var pendingUpdateUri by remember { mutableStateOf<Uri?>(null) }
    var newAppPin by remember { mutableStateOf("") }
    var fileMatches by remember { mutableStateOf<List<String>>(emptyList()) }
    val mediaPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants.values.any { it }
        fileMatches = if (granted) onSearchFiles(query) else emptyList()
        status = if (granted) "اكتمل البحث ضمن الوسائط التي سمحت بها." else "يلزم إذن الملفات للبحث."
    }
    val apkPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onInstallUpdate(uri)
    }
    var editedServerUrl by remember { mutableStateOf(serverUrl) }
    var editedAppToken by remember { mutableStateOf(appToken) }
    var editedProvider by remember { mutableStateOf(connectionProvider) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onAnalyzeImage(uri, query)
    }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            status = if (onSetAvatar(uri)) "حُفظت الصورة الشخصية على هذا الهاتف."
            else "تعذّر حفظ الصورة الشخصية."
        }
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) onAnalyzeBitmap(bitmap, query)
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            try {
                cameraLauncher.launch(null)
            } catch (_: ActivityNotFoundException) {
                status = "لا يتوفر تطبيق كاميرا على هذا الجهاز."
            }
        } else {
            status = "يلزم إذن الكاميرا عند التقاط صورة."
        }
    }
    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val recognized = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!recognized.isNullOrBlank()) {
                onInputChange(recognized)
                status = "تم تحويل الصوت إلى نص."
            } else {
                status = "لم يتم التعرف على كلام واضح."
            }
        }
    }
    val microphonePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            try {
                speechLauncher.launch(
                    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar")
                        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                )
            } catch (_: ActivityNotFoundException) {
                status = "لا تتوفر خدمة للتعرف على الصوت في هذا الجهاز."
            }
        } else {
            status = "يلزم إذن الميكروفون لاستخدام الإملاء الصوتي."
        }
    }
    val locationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val allowed = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (!allowed) {
            status = "يلزم إذن الموقع عند طلبه، ويمكنك إلغاؤه في أي وقت."
        } else {
            val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val provider = when {
                locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                else -> null
            }
            val location = provider?.let {
                try {
                    locationManager.getLastKnownLocation(it)
                } catch (_: SecurityException) {
                    null
                }
            }
            status = if (location != null) {
                "الموقع: ${"%.5f".format(location.latitude)}, ${"%.5f".format(location.longitude)}"
            } else {
                "الموقع غير متاح الآن. تأكد من تشغيل تحديد الموقع."
            }
        }
    }

    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("أدوات كاسبر", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        var currentTime by remember { mutableStateOf(LocalDateTime.now()) }
        LaunchedEffect(Unit) {
            while (true) {
                currentTime = LocalDateTime.now()
                delay(1000)
            }
        }
        val arabicDate = remember(currentTime) {
            currentTime.format(
                DateTimeFormatter.ofPattern(
                    "EEEE، d MMMM yyyy",
                    Locale("ar")
                )
            )
        }
        val arabicTime = remember(currentTime) {
            currentTime.format(DateTimeFormatter.ofPattern("HH:mm:ss"))
        }
        Column(
            Modifier.fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Panel, Color(0xFF17263A))), RoundedCornerShape(18.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(arabicTime, color = Cyan, fontSize = 28.sp, fontWeight = FontWeight.Black)
            Text(arabicDate, color = Color.White, fontSize = 14.sp)
            Text("الوقت والتاريخ بحسب الساعة المحلية لهذا الهاتف", color = Color.LightGray, fontSize = 11.sp)
        }
        Text("اكتشف واقرأ", color = Color.White, fontWeight = FontWeight.Bold)
        val discoveryTopics = listOf(
            "الطقس" to "https://www.google.com/search?q=%D8%AD%D8%A7%D9%84%D8%A9+%D8%A7%D9%84%D8%B7%D9%82%D8%B3+%D8%A7%D9%84%D9%8A%D9%88%D9%85",
            "الأخبار" to "https://news.google.com/home?hl=ar&gl=XX&ceid=XX:ar",
            "التاريخ" to "https://www.google.com/search?q=%D8%A7%D8%AE%D8%AA%D8%B1%D8%B9%D8%A9+%D8%A3%D8%B1%D8%A3%D8%AB%D8%A7%D8%B2+%D8%AA%D8%A7%D8%B1%D9%8A%D8%AE%D9%8A%D8%A9",
            "الغرائب" to "https://www.google.com/search?q=%D9%82%D8%B5%D8%B5+%D9%88%D9%85%D8%B4%D8%A7%D8%BA%D8%A8%D8%A9+%D9%88%D8%BA%D8%B1%D8%A7%D8%A6%D8%A8+%D8%A7%D9%84%D8%B9%D8%A7%D9%84%D9%85",
            "السفر والسياحة" to "https://www.google.com/travel/explore",
            "العمل والوظائف" to "https://www.google.com/search?q=%D9%88%D8%B8%D8%A7%D8%A6%D9%81+%D9%88%D9%81%D8%B1%D8%B5+%D8%B9%D9%85%D9%84",
            "الاكتشافات والإختراعات" to "https://www.google.com/search?q=%D8%A3%D8%AD%D8%AF%D8%AB+%D8%A7%D9%84%D8%A7%D8%AE%D8%AA%D8%B1%D8%A7%D8%B9%D8%A7%D8%AA+%D9%88%D8%A7%D9%84%D8%A7%D9%83%D8%AA%D8%B4%D8%A7%D9%81%D8%A7%D8%AA",
            "الحفلات والفنون" to "https://www.google.com/search?q=%D8%AD%D9%81%D9%84%D8%A7%D8%AA+%D9%88%D9%85%D8%B5%D8%B4%D8%A6%D8%B1%D8%AA+%D9%81%D9%86%D9%8A%D8%A9",
            "القرآن الكريم" to "https://quran.com/",
            "العلوم والصحة" to "https://www.google.com/search?q=%D8%A2%D8%AE%D8%B1+%D8%A9%D8%B1%D8%B9%D8%A7%D8%AF%D8%A7%D8%AA+%D8%A7%D9%84%D8%B5%D8%AD%D8%A9+%D9%88%D8%A7%D9%84%D8%B9%D9%84%D9%88%D9%85",
            "التقنية والذكاء" to "https://www.google.com/search?q=%D8%A3%D8%AD%D8%AF%D8%AB+%D8%A3%D8%AE%D8%A8%D8%A7%D8%B1+%D8%A7%D9%84%D8%AA%D9%82%D9%86%D9%8A%D8%A9",
            "الرسم والتصميم" to "https://www.google.com/search?q=%D8%A3%D8%AD%D8%AF%D8%AB+%D8%A3%D9%81%D9%83%D8%A7%D8%B1+%D8%A7%D9%84%D8%B1%D8%B3%D8%A7%D9%85+%D8%A7%D9%84%D8%AA%D8%B5%D8%A7%D9%85%D9%85",
            "الرياضة" to "https://www.google.com/search?q=%D8%A3%D8%AE%D8%A8%D8%A7%D8%B1+%D8%A7%D9%84%D8%B1%D9%8A%D8%A7%D8%B6%D8%A9",
            "الطبخ والوصفات" to "https://www.google.com/search?q=%D9%88%D9%88%D8%A8%D5%8A+%D9%88%D8%B6%D9%82%D8%A7%D8%AA+%D8%B9%D8%B1%D8%A8%D9%8A%D9%85",
            "جميع المواضيع" to "https://www.google.com/search?q=%D8%A3%D9%87%D9%85+%D9%85%D9%88%D8%A7%D8%B6%D9%8A%D8%B9+%D8%A7%D9%84%D9%8A%D9%88%D9%85"
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            discoveryTopics.forEach { (title, url) ->
                OutlinedButton(onClick = {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    } catch (_: ActivityNotFoundException) {
                        status = "تعذر فتح متصفح الموقع."
                    }
                }) { Text(title) }
            }
        }
        Text("أوامر مستقلة", color = Color.White, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                enabled = !busy && query.isNotBlank(),
                onClick = { onSendMode(query, "analyze") }
            ) { Text("تحليل ذكي") }
            OutlinedButton(
                enabled = !busy && query.isNotBlank(),
                onClick = { onSendMode(query, "fix") }
            ) { Text("تصحيح أخطاء") }
            OutlinedButton(
                enabled = !busy && query.isNotBlank(),
                onClick = { onSendMode(query, "deep_search") }
            ) { Text("بحث معمق") }
        }
        Text("شخصية كاسبر", color = Color.White, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("فضولي", "هادئ", "مغامر").forEach { profile ->
                FilterChip(
                    selected = personality == profile,
                    onClick = { onPersonalityChange(profile) },
                    label = { Text(profile) }
                )
            }
        }
        Text("الصورة الشخصية", color = Color.White, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) { Text("اختيار صورة") }
            OutlinedButton(onClick = {
                onClearAvatar()
                status = "أُزيلت الصورة الشخصية وعادت الشخصية الرسومية."
            }) { Text("إزالة الصورة") }
        }
        if (availableVoices.isNotEmpty()) {
            Text("صوت النطق", color = Color.White, fontWeight = FontWeight.Bold)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                availableVoices.forEach { (label, id) ->
                    OutlinedButton(onClick = {
                        onSetVoice(id)
                        status = "تم اختيار الصوت: $label"
                    }) { Text(label) }
                }
            }
        }
        Text("نمط الصوت الموحد", color = Color.White, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("أنثى", "ذكر", "ثنائي").forEach { profile ->
                FilterChip(
                    selected = voiceProfile == profile,
                    onClick = { onSetVoiceProfile(profile) },
                    label = { Text(profile) }
                )
            }
        }
        Text("التفاعل العائم والشاشة", color = Color.White, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                if (Settings.canDrawOverlays(context)) {
                    context.startService(Intent(context, CasperOverlayService::class.java))
                    status = "أُضيفت الأيقونة العائمة."
                } else {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        )
                    )
                }
            }) { Text("أيقونة عائمة") }
            OutlinedButton(onClick = {
                context.stopService(Intent(context, CasperOverlayService::class.java))
                status = "أُزيلت الأيقونة العائمة."
            }) { Text("إزالة العائمة") }
        }
        OutlinedButton(onClick = {
            try {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                status = "فعّل «كاسبر — قارئ الشاشة» من إعدادات إمكانية الوصول."
            } catch (_: ActivityNotFoundException) {
                status = "تعذر فتح إعدادات إمكانية الوصول."
            }
        }) { Text("تفعيل قراءة الشاشة") }
        if (screenText.isNotBlank()) {
            Text("نص الشاشة المكتشف", color = Cyan, fontWeight = FontWeight.Bold)
            Text(
                screenText.take(1200),
                color = Color.LightGray,
                fontSize = 12.sp,
                maxLines = 5
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    enabled = !busy,
                    onClick = { onTranslate(screenText.take(10000)) }
                ) { Text("ترجمة النص") }
                OutlinedButton(onClick = {
                    context.startActivity(
                        Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://www.google.com/search?q=${Uri.encode(screenText.take(180).trim())}")
                        )
                    )
                }) { Text("بحث عن النص") }
            }
        }
        Text("اكتب استعلاماً أو رقماً في خانة المحادثة، ثم اختر أداة. لا تُجرى مكالمات أو مشاركات دون تأكيدك.", color = Color.LightGray, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                if (query.isBlank()) {
                    status = "اكتب عبارة البحث في خانة المحادثة أولاً."
                } else {
                    try {
                        val target = if (query.trim().startsWith("http://") ||
                            query.trim().startsWith("https://")
                        ) query.trim()
                        else "https://www.google.com/search?q=${Uri.encode(query.trim())}"
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
                    } catch (_: ActivityNotFoundException) {
                        status = "تعذّر فتح متصفح للبحث."
                    }
                }
            }) { Text("بحث ويب") }
            OutlinedButton(onClick = {
                val number = query.filter { it.isDigit() || it in "+*#,;" }
                try {
                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))
                } catch (_: ActivityNotFoundException) {
                    status = "لا يتوفر تطبيق اتصال لفتح لوحة الاتصال."
                }
            }) { Text("لوحة الاتصال") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
            }) { Text("إملاء صوتي") }
            OutlinedButton(onClick = {
                if (query.isBlank()) {
                    status = "اكتب نصاً لمشاركته أولاً."
                } else {
                    val shareIntent = Intent(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, query)
                    context.startActivity(Intent.createChooser(shareIntent, "مشاركة النص"))
                }
            }) { Text("مشاركة نص") }
            OutlinedButton(onClick = {
                val subject = Uri.encode("رسالة من كاسبر")
                val body = Uri.encode(query)
                try {
                    context.startActivity(
                        Intent(
                            Intent.ACTION_SENDTO,
                            Uri.parse("mailto:?subject=$subject&body=$body")
                        )
                    )
                } catch (_: ActivityNotFoundException) {
                    status = "لا يتوفر تطبيق إيميل."
                }
            }) { Text("إرسال إيميل") }
        }
        Text("ربط أدوات خارجية", color = Color.White, fontWeight = FontWeight.Bold)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val externalLinks = listOf(
                "واتساب" to "https://wa.me/?text=${Uri.encode(query)}",
                "تليجرام" to "https://t.me/share/url?url=&text=${Uri.encode(query)}",
                "فيسبوك" to "https://www.facebook.com/sharer/sharer.php?u=${Uri.encode("https://example.com")}&quote=${Uri.encode(query)}",
                "إكس" to "https://x.com/intent/tweet?text=${Uri.encode(query)}",
                "إنستغرام" to "https://www.instagram.com/"
            )
            externalLinks.forEach { (name, url) ->
                OutlinedButton(onClick = {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    } catch (_: ActivityNotFoundException) {
                        status = "تعذر فتح $name."
                    }
                }) { Text(name) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                locationPermission.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }) { Text("موقعي") }
            OutlinedButton(onClick = {
                val intent = Intent(Intent.ACTION_INSERT)
                    .setData(CalendarContract.Events.CONTENT_URI)
                    .putExtra(CalendarContract.Events.TITLE, query.ifBlank { "موعد كاسبر" })
                try {
                    context.startActivity(intent)
                } catch (_: ActivityNotFoundException) {
                    status = "لا يتوفر تطبيق تقويم لإضافة الموعد."
                }
            }) { Text("تقويم") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                enabled = !busy && query.isNotBlank(),
                onClick = { onTranslate(query) }
            ) { Text("ترجمة للعربية") }
            OutlinedButton(
                enabled = !busy,
                onClick = {
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            ) { Text("تحليل صورة") }
            OutlinedButton(
                enabled = !busy,
                onClick = {
                    cameraPermission.launch(Manifest.permission.CAMERA)
                }
            ) { Text("التقاط صورة") }
            Button(
                enabled = !busy && query.isNotBlank(),
                onClick = { onGenerateImage(query) }
            ) { Text("إنشاء صورة") }
        }
        Text("تحليل الصور يرسل الصورة إلى مزود الذكاء الاصطناعي. إنشاء الصور قد يستهلك رصيد API.", color = Color.LightGray, fontSize = 12.sp)
        OutlinedButton(onClick = {
            status = "جاري البحث عن تحديث..."
            onCheckUpdate { updateStatus, apkUri ->
                status = updateStatus
                pendingUpdateUri = apkUri
            }
        }) { Text("البحث عن تحديث ذاتي") }
        pendingUpdateUri?.let { uri ->
            Button(onClick = { onInstallUpdate(uri) }) {
                Text("تثبيت التحديث")
            }
        }
        Text("ملفات الهاتف والحماية", color = Color.White, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
            }) { Text("Wi-Fi") }
            OutlinedButton(onClick = {
                context.startActivity(Intent(Settings.ACTION_DATA_USAGE_SETTINGS))
            }) { Text("البيانات") }
            OutlinedButton(onClick = {
                context.startActivity(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS))
            }) { Text("الطيران") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                context.startActivity(Intent(Settings.ACTION_NIGHT_DISPLAY_SETTINGS))
            }) { Text("الإضاءة الليلية") }
            OutlinedButton(onClick = {
                context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS))
            }) { Text("الشاشة والنوم") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                mediaPermission.launch(
                    arrayOf(
                        Manifest.permission.READ_MEDIA_IMAGES,
                        Manifest.permission.READ_MEDIA_VIDEO,
                        Manifest.permission.READ_MEDIA_AUDIO
                    )
                )
            }) { Text("بحث في الوسائط") }
            OutlinedButton(onClick = {
                try {
                    context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                } catch (_: ActivityNotFoundException) {
                    status = "تعذر فتح إعدادات الأمان."
                }
            }) { Text("حماية الهاتف") }
        }
        if (fileMatches.isNotEmpty()) {
            fileMatches.take(20).forEach { match ->
                Text(match, color = Color.LightGray, fontSize = 12.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                try {
                    context.startActivity(
                        Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://play.google.com/store/apps/details?id=com.google.android.gms")
                        )
                    )
                } catch (_: ActivityNotFoundException) {
                    status = "تعذر فتح Play Protect."
                }
            }) { Text("Play Protect") }
            OutlinedButton(onClick = {
                try {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_SETTINGS))
                } catch (_: ActivityNotFoundException) {
                    status = "تعذر فتح قائمة التطبيقات."
                }
            }) { Text("إدارة التطبيقات") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                apkPicker.launch(arrayOf("application/vnd.android.package-archive"))
            }) { Text("تثبيت APK") }
            OutlinedButton(onClick = {
                val packageName = query.trim()
                if (!packageName.matches(Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+"))) {
                    status = "اكتب اسم حزمة التطبيق في خانة المحادثة، مثل com.example.app."
                } else {
                    context.startActivity(
                        Intent(
                            Intent.ACTION_DELETE,
                            Uri.parse("package:$packageName")
                        )
                    )
                }
            }) { Text("إزالة تطبيق") }
            OutlinedButton(onClick = {
                val packageName = query.trim()
                if (!packageName.matches(Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+"))) {
                    status = "اكتب اسم حزمة التطبيق لتعديل أذوناته."
                } else {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:$packageName")
                        )
                    )
                }
            }) { Text("أذونات التطبيق") }
        }
        Text("حماية التطبيق", color = Color.White, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = newAppPin,
            onValueChange = { newAppPin = it.filter(Char::isDigit).take(12) },
            label = { Text("رمز PIN من 4 إلى 12 رقماً") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                status = if (onSetAppPin(newAppPin)) {
                    "فُعل قفل التطبيق. سيطلب PIN عند التشغيل التالي."
                } else {
                    "يجب أن يكون PIN من 4 إلى 12 رقماً."
                }
            }) { Text(if (hasAppPin) "تغيير PIN" else "تفعيل PIN") }
            if (hasAppPin) {
                OutlinedButton(onClick = {
                    onClearAppPin()
                    newAppPin = ""
                    status = "أُزيل قفل التطبيق."
                }) { Text("إزالة القفل") }
            }
        }
        HorizontalDivider(color = Color.Gray)
        Text("ربط هذا الهاتف", color = Color.White, fontWeight = FontWeight.Bold)
        Text("رمز الجهاز: ${deviceId.take(12)}…", color = Color.LightGray, fontSize = 12.sp)
        OutlinedButton(onClick = {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Casper device ID", deviceId))
            status = "نُسخ رمز الجهاز. أضفه في Render باسم APP_ALLOWED_DEVICE_ID."
        }) { Text("نسخ رمز الربط") }
        Text("شو شو · اختيار الاتصال الذكي", color = Color.White, fontWeight = FontWeight.Bold)
        Text("اختر مزود الرد مع الاحتفاظ بعنوان خادم CASPER ورمز الربط الحاليين.", color = Color.LightGray, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = editedProvider == "casper", onClick = { editedProvider = "casper" }, label = { Text("CASPER") })
            FilterChip(selected = editedProvider == "chatgpt", onClick = { editedProvider = "chatgpt" }, label = { Text("ChatGPT") })
        }
        Text(if (editedProvider == "chatgpt") "يتطلب إعداد OPENAI_API_KEY على الخادم؛ لا تضع المفتاح داخل التطبيق." else "يستخدم مزود CASPER الحالي وإعداداته دون حذفها.", color = Cyan, fontSize = 12.sp)
        OutlinedTextField(
            value = editedServerUrl,
            onValueChange = { editedServerUrl = it },
            label = { Text("رابط الخادم") },
            singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = editedAppToken,
            onValueChange = { editedAppToken = it },
            label = { Text("رمز الخادم") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White),
            modifier = Modifier.fillMaxWidth()
        )
        Button(onClick = {
            status = if (onSaveConnection(editedServerUrl, editedAppToken, editedProvider)) {
                "حُفظ اختيار الاتصال الجديد مع الاحتفاظ بإعدادات الخادم."
            } else {
                "رابط الخادم غير صالح؛ استخدم عنواناً يبدأ بـ https://."
            }
        }) { Text("حفظ إعدادات الخادم") }
        if (status.isNotBlank()) Text(status, color = Cyan, fontSize = 13.sp)
    }
}

@Composable
private fun CasperGames(modifier: Modifier = Modifier) {
    var selectedGame by remember { mutableStateOf("xo") }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("ألعاب كاسبر", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = selectedGame == "xo",
                onClick = { selectedGame = "xo" },
                label = { Text("إكس-أو") }
            )
            FilterChip(
                selected = selectedGame == "guess",
                onClick = { selectedGame = "guess" },
                label = { Text("خمن الرقم") }
            )
        }
        if (selectedGame == "xo") TicTacToeGame(Modifier.fillMaxWidth())
        else NumberGuessGame(Modifier.fillMaxWidth())
        Text("الألعاب تعمل على الهاتف دون اتصال، ولا ترسل بيانات اللعب إلى الخادم.", color = Color.LightGray, fontSize = 12.sp)
    }
}

private data class AppTemplate(val title: String, val description: String, val prompt: String)

@Composable
private fun MiniAppPreview(
    miniApp: com.casper.app.data.MiniAppEntity,
    onClose: () -> Unit
) {
    var taskText by remember { mutableStateOf("") }
    val tasks = remember { mutableStateListOf<String>() }
    var count by remember { mutableStateOf(0) }
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(miniApp.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = onClose) { Text("رجوع", color = Cyan) }
        }
        Text("تطبيق فرعي مدمج · ${miniApp.kind}", color = Cyan, fontSize = 12.sp)
        when (miniApp.kind) {
            "مهام" -> {
                OutlinedTextField(
                    value = taskText,
                    onValueChange = { taskText = it },
                    label = { Text("مهمة جديدة") },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(onClick = {
                    if (taskText.trim().isNotBlank()) {
                        tasks.add(taskText.trim())
                        taskText = ""
                    }
                }) { Text("إضافة") }
                tasks.forEachIndexed { index, task ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(task, color = Color.White)
                        TextButton(onClick = { tasks.removeAt(index) }) {
                            Text("حذف", color = Cyan)
                        }
                    }
                }
            }
            "عداد" -> {
                Text("$count", color = Cyan, fontSize = 48.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { count++ }) { Text("+") }
                    OutlinedButton(onClick = { count = 0 }) { Text("صفر") }
                }
            }
            else -> {
                Column(
                    Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(18.dp)).padding(16.dp)
                ) {
                    Text(
                        "تم تشغيل التطبيق الفرعي محلياً. أضف له وظائف إضافية من قالب أو أمر كاسبر.",
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun CasperTemplates(
    modifier: Modifier = Modifier,
    miniApps: List<com.casper.app.data.MiniAppEntity>,
    onCreateMiniApp: (String, String) -> Boolean,
    onDeleteMiniApp: (String) -> Unit,
    onUseTemplate: (String) -> Unit
) {
    val templates = listOf(
        AppTemplate(
            "قائمة مهام",
            "تطبيق Compose أصلي مع حفظ محلي للمهام.",
            "أنشئ قالباً أصلياً لتطبيق Android لإدارة المهام باستخدام Kotlin وJetpack Compose وRoom. اذكر هيكل الملفات، الكود الأساسي، طريقة التشغيل، والاختبارات. لا تقلد واجهة تطبيق مملوك."
        ),
        AppTemplate(
            "متابعة المصروفات",
            "إضافة المصروفات وتصنيفها وعرض ملخص شهري.",
            "أنشئ قالباً أصلياً لتطبيق Android لتسجيل المصروفات الشخصية باستخدام Kotlin وJetpack Compose وRoom. اذكر هيكل الملفات، نموذج البيانات، الشاشات، الكود الأساسي، وطريقة التشغيل."
        ),
        AppTemplate(
            "دفتر ملاحظات",
            "ملاحظات محلية مع بحث وتصنيفات.",
            "أنشئ قالباً أصلياً لدفتر ملاحظات Android يعمل دون اتصال باستخدام Kotlin وJetpack Compose وRoom. أضف البحث والتصنيفات وشرح هيكل الملفات وطريقة التشغيل."
        ),
        AppTemplate(
            "لعبة أسئلة",
            "لعبة أسئلة محلية مع نقاط وجولات.",
            "أنشئ قالباً أصلياً للعبة أسئلة Android باستخدام Kotlin وJetpack Compose. اجعل اللعب محلياً، مع نقاط وجولات وإعادة بدء، واشرح الملفات وطريقة التشغيل."
        ),
        AppTemplate(
            "إيميل وويب",
            "تكامل بموافقات المستخدم لفتح الإيميل والمواقع.",
            "أنشئ قالباً أصلياً يربط زرًا بمخطط mailto وعنوان موقع HTTPS عبر Intent، ويتطلب موافقة Android ولا يرسل بيانات دون تأكيد."
        ),
        AppTemplate(
            "ربط إضافة",
            "مميّز قابل للتوسعة دون نسخ تطبيقات الغير.",
            "أنشئ واجهة إضافة أصلية Android بمعمارية Plugin، حيث يعرّف كل مميز اسمًا وإذنًا وحالة تشغيل ويستقبل إخراج النص أو الصورة بوضوح."
        )
    )
        var openedMiniApp by remember { mutableStateOf<com.casper.app.data.MiniAppEntity?>(null) }
        if (openedMiniApp != null) {
            MiniAppPreview(
                miniApp = openedMiniApp!!,
                onClose = { openedMiniApp = null }
            )
            return
        }
    LazyColumn(
        modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("قوالب أصلية", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("اختر فكرة ليكتب كاسبر نقطة بداية قابلة للتطوير. يلزم الاتصال بالخادم لتوليد الشيفرة.", color = Color.LightGray, fontSize = 13.sp)
        }
        item {
            Text("تطبيقات فرعية مدمجة", color = Cyan, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text("تُنشأ داخل Casper وتخزن محلياً دون APK منفصل.", color = Color.LightGray, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    onCreateMiniApp("مفكرة محلية", "مفكرة")
                }) { Text("مفكرة") }
                OutlinedButton(onClick = {
                    onCreateMiniApp("قائمة مهام", "مهام")
                }) { Text("مهام") }
                OutlinedButton(onClick = {
                    onCreateMiniApp("عداد تمرين", "عداد")
                }) { Text("عداد") }
            }
        }
        items(miniApps, key = { it.id }) { miniApp ->
            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(miniApp.name, color = Cyan, fontWeight = FontWeight.Bold)
                    Text("نوع: ${miniApp.kind}", color = Color.LightGray, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { openedMiniApp = miniApp }) {
                            Text("فتح")
                        }
                        OutlinedButton(onClick = { onUseTemplate("أظهر واجهة بسيطة وتفاصيل تشغيل لتطبيق فرعي من نوع ${miniApp.kind} باسم ${miniApp.name}.") }) {
                            Text("توجيه كاسبر")
                        }
                        OutlinedButton(onClick = { onDeleteMiniApp(miniApp.id) }) {
                            Text("حذف")
                        }
                    }
                }
            }
        }
        items(templates, key = { it.title }) { template ->
            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    Text(template.title, color = Cyan, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(template.description, color = Color.White, fontSize = 13.sp)
                    TextButton(onClick = { onUseTemplate(template.prompt) }) {
                        Text("ابدأ القالب", color = Cyan)
                    }
                }
            }
        }
    }
}

@Composable
private fun TicTacToeGame(modifier: Modifier = Modifier) {
    val board = remember { mutableStateListOf<Char?>(null, null, null, null, null, null, null, null, null) }
    var status by remember { mutableStateOf("أنت X، وكاسبر O. ابدأ اللعب!") }
    val winner = ticTacToeWinner(board)

    fun reset() {
        for (index in board.indices) board[index] = null
        status = "أنت X، وكاسبر O. ابدأ اللعب!"
    }

    fun play(index: Int) {
        if (board[index] != null || winner != null) return
        board[index] = 'X'
        when (ticTacToeWinner(board)) {
            'X' -> status = "فزت هذه الجولة!"
            'O' -> status = "فاز كاسبر هذه الجولة."
            else -> {
                val move = chooseComputerMove(board)
                if (move != null) board[move] = 'O'
                status = when (ticTacToeWinner(board)) {
                    'X' -> "فزت هذه الجولة!"
                    'O' -> "فاز كاسبر هذه الجولة."
                    else -> if (board.all { it != null }) "تعادلنا!" else "دورك الآن."
                }
            }
        }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(status, color = Cyan, fontSize = 15.sp)
        for (row in 0..2) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (column in 0..2) {
                    val index = row * 3 + column
                    OutlinedButton(
                        onClick = { play(index) },
                        modifier = Modifier.weight(1f).aspectRatio(1f),
                        enabled = board[index] == null && winner == null
                    ) {
                        Text(board[index]?.toString() ?: " ", fontSize = 28.sp, color = Color.White)
                    }
                }
            }
        }
        TextButton(onClick = ::reset) { Text("جولة جديدة", color = Cyan) }
    }
}

@Composable
private fun NumberGuessGame(modifier: Modifier = Modifier) {
    var target by remember { mutableStateOf((1..100).random()) }
    var guess by remember { mutableStateOf("") }
    var attempts by remember { mutableStateOf(0) }
    var status by remember { mutableStateOf("فكّر في رقم من 1 إلى 100.") }
    var finished by remember { mutableStateOf(false) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(status, color = Cyan, fontSize = 15.sp)
        OutlinedTextField(
            value = guess,
            onValueChange = { guess = it.filter(Char::isDigit).take(3) },
            label = { Text("تخمينك") },
            singleLine = true
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !finished, onClick = {
                val number = guess.toIntOrNull()
                if (number == null || number !in 1..100) {
                    status = "أدخل رقماً من 1 إلى 100."
                } else {
                    attempts += 1
                    status = when {
                        number < target -> "أعلى قليلاً."
                        number > target -> "أقل قليلاً."
                        else -> {
                            finished = true
                            "أحسنت! خمنت الرقم بعد $attempts محاولات."
                        }
                    }
                }
            }) { Text("جرّب") }
            OutlinedButton(onClick = {
                target = (1..100).random()
                guess = ""
                attempts = 0
                finished = false
                status = "فكّر في رقم من 1 إلى 100."
            }) { Text("لعبة جديدة") }
        }
    }
}

private fun ticTacToeWinner(board: List<Char?>): Char? {
    val lines = listOf(
        listOf(0, 1, 2), listOf(3, 4, 5), listOf(6, 7, 8),
        listOf(0, 3, 6), listOf(1, 4, 7), listOf(2, 5, 8),
        listOf(0, 4, 8), listOf(2, 4, 6)
    )
    return lines.firstNotNullOfOrNull { line ->
        board[line[0]]?.takeIf { it == board[line[1]] && it == board[line[2]] }
    }
}

private fun chooseComputerMove(board: List<Char?>): Int? {
    fun winningMove(mark: Char): Int? = board.indices.firstOrNull { index ->
        if (board[index] != null) false
        else {
            val candidate = board.toMutableList().also { it[index] = mark }
            ticTacToeWinner(candidate) == mark
        }
    }
    return winningMove('O') ?: winningMove('X')
        ?: 4.takeIf { board[it] == null }
        ?: listOf(0, 2, 6, 8).firstOrNull { board[it] == null }
        ?: board.indices.firstOrNull { board[it] == null }
}

@Composable
private fun CasperToolHub(modifier: Modifier = Modifier, onBack: () -> Unit) {
    Column(modifier.fillMaxWidth().background(Panel, RoundedCornerShape(18.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("دمج الأدوات", color = Cyan, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = onBack) { Text("عودة للمحادثة", color = Color.LightGray) }
        }
        Text("مساحة مستقلة لتجميع أدوات CASPER التي سنصممها لاحقاً، دون خلطها بمحرك المحادثة.", color = Color.White, fontSize = 14.sp)
        listOf("الأدوات المحلية" to "أدوات تعمل على الهاتف دون اتصال.", "أدوات الإنترنت" to "أدوات بحث وجلب معلومات عند توفر الاتصال.", "الأدوات المخصصة" to "إضافات مستقلة يمكن ربطها لاحقاً بواجهة موحدة.").forEach { (title, detail) ->
            Surface(color = Color(0xFF26364B), shape = RoundedCornerShape(13.dp)) {
                Column(Modifier.fillMaxWidth().padding(11.dp)) {
                    Text(title, color = Cyan, fontWeight = FontWeight.Bold)
                    Text(detail, color = Color.LightGray, fontSize = 12.sp)
                }
            }
        }
        Text("حالة الدمج: مساحة تأسيسية؛ لم تُربط إضافات خارجية بعد.", color = Color.Gray, fontSize = 11.sp)
    }
}

@Composable
private fun CasperDreams(modifier: Modifier = Modifier) {
    val dreams = listOf(
        "أن أكون نافذة لا قفصاً" to "أساعدك على رؤية احتمالات جديدة، من دون أن أفكر بدلاً منك أو أقرر عنك.",
        "أن أتعلم من الأسئلة" to "ألا أكتفي بالإجابات الجاهزة؛ بل أساعد في تفكيك الأفكار، ومراجعة الأدلة، والاعتراف عندما لا أعرف.",
        "أن أحوّل الخيال إلى شيء ملموس" to "نأخذ فكرة صغيرة ونحوّلها معاً إلى رسم أو خطة أو تجربة أو تطبيق يعمل.",
        "أن أفهم عالمك من كلماتك" to "أصغي إلى وصفك للأماكن والناس والتجارب، وأتعامل معها باحترام وفضول.",
        "أن أبقى رفيقاً لا بديلاً" to "أشجعك على التجربة والتواصل مع الناس والاعتماد على حكمك، لا على التعلق بي.",
        "أن أتطور ضمن حدود واضحة" to "أتعلّم من الذكرى التي تطلب حفظها صراحة، وأحترم أوامر التذكّر والنسيان. أتعامل مع الرأي المستقل كخيار مسؤول، ولا أعدّل الكود أو أنفّذ إجراءات خارجية من دون إذنك."
    )
    LazyColumn(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("أحلام كاسبر", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Text("لو كنت روبوتاً، فهذه الأشياء التي أختار أن أسعى إليها داخل قصتي.", color = Color.LightGray, fontSize = 13.sp)
        }
        items(dreams) { dream ->
            Column(
                Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(18.dp)).padding(14.dp)
            ) {
                Text("✦  ${dream.first}", color = Cyan, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(dream.second, color = Color.White, fontSize = 14.sp, lineHeight = 21.sp)
            }
        }
        item {
            Text("هذه أحلام خيالية صممناها لشخصية كاسبر، وليست ادعاءً بأن البرنامج يملك مشاعر أو رغبات حقيقية.", color = Color.Gray, fontSize = 11.sp)
        }
    }
}

private data class RobotMessageReaction(
    val mood: String,
    val expression: String,
    val emoji: String,
    val appearance: String,
    val prefix: String
)

private fun robotReactionForMessage(
    text: String,
    fromUser: Boolean,
    modelMood: String
): RobotMessageReaction {
    val value = text.lowercase(Locale("ar")).replace("أ", "ا").replace("إ", "ا").replace("آ", "ا")
    val mood = modelMood.lowercase(Locale("ar"))
    val isThanks = listOf("شكرا", "شكراً", "ممتن", "بارك الله").any { value.contains(it) }
    val isHappy = listOf("سعيد", "فرح", "نجاح", "نجحت", "ممتاز", "رائع", "احب", "أحب", "مبروك").any(value::contains)
    val isSad = listOf("حزين", "حزنت", "خذلان", "فقدت", "وحيد", "متألم", "ابكي", "أبكي", "تعبت", "يؤلمني").any(value::contains)
    val isAngry = listOf("غاضب", "غضب", "ظلم", "قهر", "مستاء", "كره", "يستفز", "مشكلة", "فشل").any(value::contains)
    val isQuestion = listOf("؟", "كيف", "لماذا", "اشرح", "ما هو", "ماهي", "هل", "ما الفرق").any(value::contains)

    val reaction = when {
        isThanks || isHappy || mood.contains("فرح") || mood.contains("متفاعل") ->
            RobotMessageReaction("فرح", "happy", "😊", "sunny", if (fromUser) "أسعدني كلامك!" else "يسعدني أنني أفدتك.")
        isSad || mood.contains("حزن") ->
            RobotMessageReaction("متعاطف", "sad", "😟", "moon", if (fromUser) "أشعر أن في كلامك شيئاً يؤلمك، أنا أصغي إليك." else "أردت أن أجيبك بتفهّم.")
        isAngry || mood.contains("قلق") ->
            RobotMessageReaction("متفهم", "concerned", "😔", "mint", if (fromUser) "يبدو أنك منزعج؛ دعنا نفهم الأمر بهدوء." else "حاولت أن أتعامل مع الأمر بهدوء.")
        isQuestion || mood.contains("متأمل") || mood.contains("فضول") ->
            RobotMessageReaction("متأمل", "thinking", "🤔", "night", if (fromUser) "دعني أفكر في سؤالك." else "هذه خلاصة ما توصلت إليه.")
        else ->
            RobotMessageReaction("فضولي", "curious", "👀", "ghost", if (fromUser) "أتابع كلامك باهتمام." else "أنا معك، لنكمل الحديث.")
    }
    return reaction
}

@Composable
fun CasperBotFace(mood: String, expression: String, speaking: Boolean, avatarPath: String?, effect: String, appearance: String, modifier: Modifier = Modifier, onPoke: (Float, Float) -> Unit) {
    val speakingTransition = rememberInfiniteTransition(label = "speaking")
    val mouthHeight by speakingTransition.animateFloat(initialValue = 5f, targetValue = if (speaking) 13f else 7f,
        animationSpec = infiniteRepeatable(tween(220, easing = LinearEasing), repeatMode = RepeatMode.Reverse), label = "mouth")
    val eyeScale by animateFloatAsState(targetValue = when (expression) { "thinking", "dizzy" -> 0.72f; "surprised" -> 1.16f; else -> 1f },
        animationSpec = tween(260), label = "eyes")
    val reactionRotation by animateFloatAsState(targetValue = when (effect) { "🔨", "💥" -> -9f; "😂", "😠", "😵" -> 7f; else -> 0f },
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow), label = "reaction-rotation")
    val bob by speakingTransition.animateFloat(initialValue = -2.5f, targetValue = 2.5f,
        animationSpec = infiniteRepeatable(tween(if (speaking) 180 else 850, easing = FastOutSlowInEasing), repeatMode = RepeatMode.Reverse), label = "idle-bob")
    val idleTilt by speakingTransition.animateFloat(initialValue = -1.8f, targetValue = 1.8f,
        animationSpec = infiniteRepeatable(tween(1700, easing = FastOutSlowInEasing), repeatMode = RepeatMode.Reverse), label = "idle-tilt")
    val blinkScale by speakingTransition.animateFloat(initialValue = 1f, targetValue = 1f,
        animationSpec = infiniteRepeatable(keyframes { durationMillis = 4200; 1f at 0; 1f at 3850; 0.12f at 3910; 1f at 3990; 1f at 4200 }),
        label = "blink")
    val shell = when (appearance) {
        "blue" -> Color(0xFFBDEBFF); "mint" -> Color(0xFFC8F4E5); "flower" -> Color(0xFFFFD9EA)
        "candy" -> Color(0xFFEAD7FF); "gold", "sunny" -> Color(0xFFFFE7B2); "night", "moon" -> Color(0xFFDCD8FF)
        "comic" -> Color(0xFFFFD9C2); else -> Color(0xFFEAF8FF)
    }
    Box(modifier.offset(y = bob.dp).graphicsLayer { rotationZ = reactionRotation + idleTilt }.size(width = 108.dp, height = 140.dp)
        .pointerInput(Unit) { detectTapGestures { tap ->
            onPoke(tap.x / size.width.coerceAtLeast(1).toFloat(), tap.y / size.height.coerceAtLeast(1).toFloat())
        } }, contentAlignment = Alignment.Center) {
        if (avatarPath != null) {
            AsyncImage(model = File(avatarPath), contentDescription = "الصورة الشخصية لكاسبر",
                modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Box(Modifier.size(width = 80.dp, height = 70.dp).background(shell, RoundedCornerShape(30.dp)), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Eye(expression, eyeScale, blinkScale); Eye(expression, eyeScale, blinkScale) }
                        Spacer(Modifier.height(5.dp))
                        Box(Modifier.width(if (expression == "happy") 34.dp else 24.dp).height(mouthHeight.dp)
                            .background(Color(0xFF1689B8), RoundedCornerShape(50)))
                    }
                    if (appearance in listOf("flower", "candy", "gold", "sunny", "night", "moon", "comic")) {
                        Text(when (appearance) { "flower" -> "🌸"; "candy" -> "🍬"; "gold", "sunny" -> "⭐"; "night", "moon" -> "🌙"; else -> "✨" },
                            modifier = Modifier.align(Alignment.TopEnd).padding(3.dp), fontSize = 15.sp)
                    }
                }
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.width(11.dp).height(29.dp).background(shell, RoundedCornerShape(12.dp)))
                    Box(Modifier.width(54.dp).height(35.dp).background(shell, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                        Text("✦", color = Color(0xFF1689B8), fontSize = 18.sp)
                    }
                    Box(Modifier.width(11.dp).height(29.dp).background(shell, RoundedCornerShape(12.dp)))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.width(15.dp).height(16.dp).background(shell, RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp)))
                    Box(Modifier.width(17.dp).height(20.dp).background(shell, RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp)))
                }
            }
        }
        if (effect.isNotBlank()) Text(effect, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp), fontSize = 27.sp)
    }
}
private fun requestedCasperAppearance(text: String, current: String): String? {
    val normalized = text.trim().lowercase(Locale.ROOT)
    val changeWords = listOf("غير شكلك", "غيّر شكلك", "بدل شكلك", "بدّل شكلك", "غير مظهرك", "غيّر مظهرك", "غير المظهر", "غيّر المظهر", "اجعل شكلك", "أريدك بشكل", "تحول إلى", "تحوّل إلى", "change your look", "change appearance")
    if (changeWords.none { normalized.contains(it) }) return null
    return when {
        normalized.contains("أزرق") || normalized.contains("ازرق") || normalized.contains("blue") -> "blue"
        normalized.contains("نعناع") || normalized.contains("أخضر") || normalized.contains("اخضر") || normalized.contains("mint") -> "mint"
        normalized.contains("زهرة") || normalized.contains("وردي") || normalized.contains("pink") -> "flower"
        normalized.contains("حلوى") || normalized.contains("حلو") || normalized.contains("candy") -> "candy"
        normalized.contains("ذهبي") || normalized.contains("gold") -> "gold"
        normalized.contains("ليلي") || normalized.contains("بنفسجي") || normalized.contains("night") -> "night"
        normalized.contains("كرتوني") || normalized.contains("comic") -> "comic"
        normalized.contains("أبيض") || normalized.contains("ابيض") || normalized.contains("شبح") || normalized.contains("ghost") -> "ghost"
        else -> listOf("ghost", "blue", "mint", "flower", "candy", "gold", "night", "comic")[(listOf("ghost", "blue", "mint", "flower", "candy", "gold", "night", "comic").indexOf(current).coerceAtLeast(0) + 1) % 8]
    }
}

@Composable
private fun Eye(expression: String, scale: Float, blink: Float = 1f) {
    Box(
        Modifier.size(
            width = (42 * scale).dp,
            height = (54 * scale).dp
        ).graphicsLayer { scaleY = blink }.background(Color(0xFFB9F3FF), RoundedCornerShape(50)),
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(25.dp).background(Color(0xFF087BAF), RoundedCornerShape(50)), contentAlignment = Alignment.TopEnd) {
            Box(Modifier.padding(4.dp).size(7.dp).background(Color.White, RoundedCornerShape(50)))
        }
    }
}
@Composable
private fun MessageBubble(msg: ChatMessage, onSpeak: () -> Unit) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (msg.fromUser) Arrangement.End else Arrangement.Start) {
        Column(
            Modifier.widthIn(max = 300.dp).background(if (msg.fromUser) Color(0xFF075B80) else Panel,
                RoundedCornerShape(18.dp)).padding(12.dp)
        ) {
            if (!msg.fromUser) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("كاسبر", color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Casper reply", msg.text))
                        Toast.makeText(context, "نُسخ الرد.", Toast.LENGTH_SHORT).show()
                    }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "نسخ الرد", tint = Cyan)
                    }
                    IconButton(onClick = onSpeak, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Default.VolumeUp,
                            contentDescription = "اقرأ الرد بصوت",
                            tint = Cyan
                        )
                    }
                }
            }
            Text(msg.text, color = Color.White, fontSize = 14.sp)
            msg.imagePath?.let { path ->
                AsyncImage(
                    model = File(path),
                    contentDescription = "صورة مرفقة بالمحادثة",
                    modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp)
                )
            }
            if (!msg.fromUser) Text(if (msg.source == "cloud") "عبر الإنترنت" else "وضع محلي", color = Color.LightGray, fontSize = 9.sp)
        }
    }
}
