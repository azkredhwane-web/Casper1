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
import android.os.Build
import android.provider.Settings
import android.provider.CalendarContract
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.core.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.rememberDrawerState
import coil.compose.AsyncImage
import com.casper.app.data.ChatMessage
import com.casper.app.data.ProviderConnectionSummary
import com.casper.app.service.CasperOverlayService
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Navy = Color(0xFF101827)
private val Panel = Color(0xFF1D2A3D)
private val Cyan = Color(0xFF53D7F5)
private val ChatBlue = Color(0xFF0878D1)
private val AssistantBubble = Color(0xFF101F3B)

private fun mediaReadPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_AUDIO,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
    )
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_AUDIO
    )
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

@Composable
fun CasperApp(vm: CasperViewModel) {
    val context = LocalContext.current
    val state by vm.state.collectAsState()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var showDreams by remember { mutableStateOf(false) }
    var showTools by remember { mutableStateOf(false) }
    var showGames by remember { mutableStateOf(false) }
    var showTemplates by remember { mutableStateOf(false) }
    var showRobotWindow by rememberSaveable { mutableStateOf(true) }

    fun selectScreen(screen: String) {
        val selectedScreen = when {
            screen == "dreams" && showDreams -> "chat"
            screen == "tools" && showTools -> "chat"
            screen == "games" && showGames -> "chat"
            screen == "templates" && showTemplates -> "chat"
            else -> screen
        }
        showDreams = selectedScreen == "dreams"
        showTools = selectedScreen == "tools"
        showGames = selectedScreen == "games"
        showTemplates = selectedScreen == "templates"
    }

    fun openDrawerScreen(screen: String) {
        selectScreen(screen)
        scope.launch { drawerState.close() }
    }

    Surface(Modifier.fillMaxSize(), color = Navy) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            ModalNavigationDrawer(
                drawerState = drawerState,
                scrimColor = Color.Black.copy(alpha = 0.62f),
                drawerContent = {
                    ModalDrawerSheet(
                        modifier = Modifier.widthIn(max = 300.dp).fillMaxHeight(),
                        drawerContainerColor = Color(0xFF071A3C),
                        drawerContentColor = Color.White
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "المحادثة",
                                modifier = Modifier.weight(1f),
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(onClick = { scope.launch { drawerState.close() } }) {
                                Icon(Icons.Default.Close, contentDescription = "إغلاق القائمة", tint = Color(0xFF8CA6D1))
                            }
                        }
                        HorizontalDivider(color = Color(0xFF23436F))
                        NavigationDrawerItem(
                            label = { Text("المحادثة") },
                            selected = !showDreams && !showTools && !showGames && !showTemplates,
                            onClick = { openDrawerScreen("chat") },
                            icon = { Icon(Icons.Default.ChatBubbleOutline, contentDescription = null) },
                            colors = NavigationDrawerItemDefaults.colors(
                                selectedContainerColor = Color(0xFF123C73),
                                selectedIconColor = Cyan,
                                selectedTextColor = Color.White,
                                unselectedIconColor = Color(0xFF8CA6D1),
                                unselectedTextColor = Color.White
                            )
                        )
                        NavigationDrawerItem(
                            label = { Text("مساحة الملفات والتنزيلات") },
                            selected = false,
                            onClick = { openDrawerScreen("tools") },
                            icon = { Icon(Icons.Default.FolderOpen, contentDescription = null) }
                        )
                        NavigationDrawerItem(
                            label = { Text("إدارة الهاتف والصلاحيات") },
                            selected = false,
                            onClick = { openDrawerScreen("tools") },
                            icon = { Icon(Icons.Default.Shield, contentDescription = null) }
                        )
                        NavigationDrawerItem(
                            label = { Text("مراقبة التطبيق وسجل الأخطاء") },
                            selected = false,
                            onClick = { openDrawerScreen("tools") },
                            icon = { Icon(Icons.Default.BugReport, contentDescription = null) }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 10.dp),
                            color = Color(0xFF23436F)
                        )
                        NavigationDrawerItem(
                            label = { Text("مزوّدات الذكاء الاصطناعي") },
                            selected = false,
                            onClick = { openDrawerScreen("tools") },
                            icon = { Icon(Icons.Default.AutoAwesome, contentDescription = null) }
                        )
                        NavigationDrawerItem(
                            label = { Text("المظهر والتفاعلات") },
                            selected = false,
                            onClick = { openDrawerScreen("tools") },
                            icon = { Icon(Icons.Default.Palette, contentDescription = null) }
                        )
                    }
                }
            ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(Color(0xFF071A3C), Color(0xFF10264A))))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CasperMiniAvatar(state.avatarPath, Modifier.size(44.dp))
                Column(Modifier.weight(1f)) {
                    Text("CASPER", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("●", color = if (state.busy) Color(0xFFFFC857) else Color(0xFF35E28B), fontSize = 10.sp)
                        Spacer(Modifier.width(5.dp))
                        Text(
                            if (state.busy) "يفكر الآن" else "متصل · ${state.mode}",
                            color = Cyan,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = { scope.launch { drawerState.open() } },
                    modifier = Modifier.size(42.dp)
                ) {
                    Icon(Icons.Default.MoreVert, contentDescription = "فتح القائمة", tint = Cyan)
                }
                IconButton(
                    onClick = { showRobotWindow = !showRobotWindow },
                    modifier = Modifier.size(42.dp)
                ) {
                    Icon(
                        if (showRobotWindow) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = if (showRobotWindow) "إخفاء نافذة الروبوت" else "إظهار نافذة الروبوت",
                        tint = Cyan
                    )
                }
                IconButton(
                    onClick = vm::clear,
                    modifier = Modifier.size(42.dp)
                ) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = "بدء محادثة جديدة",
                        tint = Color(0xFF9CB9E8)
                    )
                }
            }
            AnimatedVisibility(
                visible = showRobotWindow,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Row(
                    Modifier.fillMaxWidth()
                        .animateContentSize()
                        .background(Brush.horizontalGradient(listOf(Color(0xFF10264A), Color(0xFF101827))))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CasperBotFace(state.mood, state.expression, state.speaking, state.avatarPath, size = 76.dp)
                    Column {
                        Text("أنا كاسبر", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("لدي رأيي الخاص… ولن أوافقك دائماً", color = Color.LightGray, fontSize = 12.sp)
                        Text("الحالة: ${state.mood}", color = Cyan, fontSize = 11.sp)
                    }
                }
            }
            if (showDreams) {
                CasperDreams(Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 10.dp))
            } else if (showTools) {
                CasperTools(
                    query = input,
                    busy = state.busy,
                    deviceId = vm.deviceBindingId,
                    serverUrl = vm.serverUrl,
                    appToken = vm.appToken,
                    providerConnections = vm.providerConnectionSummaries(),
                    installedApps = state.installedApps,
                    activeProvider = state.activeProvider,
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
                    onSaveProviderConnection = vm::saveProviderConnection,
                    onClearProviderApiKey = vm::clearProviderApiKey,
                    onCheckProviderConnection = vm::checkProviderConnection,
                    onSelectProvider = vm::setActiveProvider,
                    onScanInstalledApps = vm::scanInstalledApps,
                    onOpenInstalledApp = vm::openInstalledApp,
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
                    onCheckConnection = vm::checkConnection,
                    onCheckUpdate = vm::checkForUpdate,
                    onInstallUpdate = vm::installUpdate,
                    modifier = Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 10.dp)
                )
            } else if (showGames) {
                CasperGames(Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 10.dp))
            } else if (showTemplates) {
                CasperTemplates(
                    modifier = Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 10.dp),
                    miniApps = state.miniApps,
                    onCreateMiniApp = vm::createMiniApp,
                    onDeleteMiniApp = vm::deleteMiniApp,
                    onUseTemplate = { prompt ->
                        showTemplates = false
                        vm.send(prompt)
                    }
                )
            } else {
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    reverseLayout = false,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(state.messages, key = { it.id }) {
                        MessageBubble(it, state.avatarPath) {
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
            if (!showTools && !showDreams && !showGames && !showTemplates) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(
                        "casper" to "CASPER",
                        "chatgpt" to "ChatGPT",
                        "openai" to "OpenAI",
                        "claude" to "Claude"
                    ).forEach { (providerId, label) ->
                        FilterChip(
                            selected = state.activeProvider == providerId,
                            onClick = { vm.setActiveProvider(providerId) },
                            enabled = !state.busy,
                            label = { Text(label) }
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        Triple("شجعني", Icons.Default.FavoriteBorder, "شجعني بكلمات إيجابية وعملية تناسب يومي."),
                        Triple("جدولة يومي", Icons.Default.CalendarMonth, "ساعدني في إعداد جدول يومي متوازن."),
                        Triple("كتابة أفكار", Icons.Default.Lightbulb, "ساعدني على توليد أفكار جديدة حول ما يشغلني."),
                        Triple("تنظيم المهام", Icons.Default.AutoAwesome, "ساعدني على ترتيب مهامي حسب الأولوية.")
                    ).forEach { (label, icon, prompt) ->
                        SuggestionChip(
                            onClick = { vm.send(prompt) },
                            label = { Text(label, maxLines = 1) },
                            icon = { Icon(icon, contentDescription = null, tint = Cyan) },
                            enabled = !state.busy
                        )
                    }
                }
            }
            if (!showDreams) Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
                    .background(Brush.horizontalGradient(listOf(Color(0xFF10264A), Panel)), RoundedCornerShape(28.dp))
                    .border(1.dp, Color(0xFF31588A), RoundedCornerShape(28.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = input, onValueChange = { input = it },
                    modifier = Modifier.weight(1f).padding(10.dp),
                    textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 16.sp),
                    decorationBox = { inner -> if (input.isEmpty()) Text("اكتب لكاسبر…", color = Color.Gray); inner() }
                )
                IconButton(
                    onClick = {
                        vm.send(input)
                        input = ""
                    },
                    enabled = !state.busy && input.isNotBlank()
                ) {
                    Icon(Icons.Default.Send, contentDescription = "إرسال", tint = Color.White)
                }
            }
            NavigationBar(
                containerColor = Color(0xFF07142F),
                contentColor = Color(0xFF8CA6D1),
                tonalElevation = 0.dp
            ) {
                NavigationBarItem(
                    selected = !showDreams && !showTools && !showGames && !showTemplates,
                    onClick = { selectScreen("chat") },
                    icon = { Icon(Icons.Default.ChatBubbleOutline, contentDescription = null) },
                    label = { Text("المحادثة", maxLines = 1) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Cyan,
                        selectedTextColor = Cyan,
                        indicatorColor = Color(0xFF10264A),
                        unselectedIconColor = Color(0xFF8CA6D1),
                        unselectedTextColor = Color(0xFF8CA6D1)
                    )
                )
                NavigationBarItem(
                    selected = showTools,
                    onClick = { selectScreen("tools") },
                    icon = { Icon(Icons.Default.Build, contentDescription = null) },
                    label = { Text("الأدوات", maxLines = 1) },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = Cyan, selectedTextColor = Cyan, indicatorColor = Color(0xFF10264A))
                )
                NavigationBarItem(
                    selected = showDreams,
                    onClick = { selectScreen("dreams") },
                    icon = { Icon(Icons.Default.AutoStories, contentDescription = null) },
                    label = { Text("أحلامي", maxLines = 1) },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = Cyan, selectedTextColor = Cyan, indicatorColor = Color(0xFF10264A))
                )
                NavigationBarItem(
                    selected = showGames,
                    onClick = { selectScreen("games") },
                    icon = { Icon(Icons.Default.SportsEsports, contentDescription = null) },
                    label = { Text("الألعاب", maxLines = 1) },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = Cyan, selectedTextColor = Cyan, indicatorColor = Color(0xFF10264A))
                )
                NavigationBarItem(
                    selected = showTemplates,
                    onClick = { selectScreen("templates") },
                    icon = { Icon(Icons.Default.AutoAwesome, contentDescription = null) },
                    label = { Text("القوالب", maxLines = 1) },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = Cyan, selectedTextColor = Cyan, indicatorColor = Color(0xFF10264A))
                )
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
    providerConnections: List<ProviderConnectionSummary>,
    installedApps: List<com.casper.app.data.InstalledAppSummary>,
    activeProvider: String,
    personality: String,
    screenText: String,
    hasAppPin: Boolean,
    onSetAppPin: (String) -> Boolean,
    onClearAppPin: () -> Unit,
    onSearchFiles: (String) -> List<String>,
    onCheckConnection: ((String) -> Unit) -> Unit,
    onInputChange: (String) -> Unit,
    onAnalyzeImage: (Uri, String) -> Unit,
    onAnalyzeBitmap: (Bitmap, String) -> Unit,
    onGenerateImage: (String) -> Unit,
    onTranslate: (String) -> Unit,
    onSendMode: (String, String) -> Unit,
    onSaveConnection: (String, String) -> Boolean,
    onSaveProviderConnection: (String, String, String, String) -> Boolean,
    onClearProviderApiKey: (String) -> Unit,
    onCheckProviderConnection: (String, (String) -> Unit) -> Unit,
    onSelectProvider: (String) -> Unit,
    onScanInstalledApps: () -> Unit,
    onOpenInstalledApp: (String) -> Boolean,
    onPersonalityChange: (String) -> Unit,
    onSetAvatar: (Uri) -> Boolean,
    onClearAvatar: () -> Unit,
    availableVoices: List<Pair<String, String>>,
    onSetVoice: (String) -> Unit,
    voiceProfile: String,
    onSetVoiceProfile: (String) -> Unit,
    onCheckUpdate: ((String, Uri?) -> Unit) -> Unit,
    onInstallUpdate: (Uri) -> String,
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
        if (uri != null) status = onInstallUpdate(uri)
    }
    var editedServerUrl by remember { mutableStateOf(serverUrl) }
    var editedAppToken by remember { mutableStateOf(appToken) }
    var editingProviderId by remember { mutableStateOf("chatgpt") }
    var providerEndpoint by remember { mutableStateOf("") }
    var providerModel by remember { mutableStateOf("") }
    var providerApiKey by remember { mutableStateOf("") }
    var installedAppFilter by remember { mutableStateOf("") }
    LaunchedEffect(editingProviderId) {
        providerConnections.firstOrNull { it.id == editingProviderId }?.let { config ->
            providerEndpoint = config.endpoint
            providerModel = config.model
            providerApiKey = ""
        }
    }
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
            Button(onClick = { status = onInstallUpdate(uri) }) {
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
                mediaPermission.launch(mediaReadPermissions())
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
            status = if (onSaveConnection(editedServerUrl, editedAppToken)) {
                "حُفظت إعدادات الخادم على هذا الهاتف."
            } else {
                "رابط الخادم غير صالح أو يحتاج هذا البناء إلى عنوان HTTPS."
            }
        }) { Text("حفظ إعدادات الخادم") }
        OutlinedButton(onClick = {
            status = "جارٍ فحص اتصال الخادم..."
            onCheckConnection { result -> status = result }
        }) { Text("فحص اتصال الخادم") }
        Text("المزوّد المستخدم في المحادثة", color = Color.White, fontWeight = FontWeight.Bold)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            providerConnections.forEach { connection ->
                FilterChip(
                    selected = activeProvider == connection.id,
                    onClick = { onSelectProvider(connection.id) },
                    label = { Text(connection.label) }
                )
            }
        }
        if (providerConnections.firstOrNull { it.id == "casper" }?.hasApiKey == true) {
            OutlinedButton(onClick = {
                onClearProviderApiKey("casper")
                editedAppToken = ""
                status = "أُزيل رمز خادم CASPER."
            }) { Text("مسح رمز CASPER") }
        }
        HorizontalDivider(color = Color.Gray)
        Text("اتصالات المزوّدات المستقلة", color = Color.White, fontWeight = FontWeight.Bold)
        Text(
            "اختيار المزوّد من أسفل المحادثة يوجّه الطلب إليه. تُحفظ مفاتيح API مشفّرة على هذا الجهاز ولا تُضمّن في التطبيق.",
            color = Color.LightGray,
            fontSize = 12.sp
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            providerConnections.filter { it.id != "casper" }.forEach { connection ->
                FilterChip(
                    selected = editingProviderId == connection.id,
                    onClick = { editingProviderId = connection.id },
                    label = { Text(connection.label) }
                )
            }
        }
        val selectedConnection = providerConnections.firstOrNull { it.id == editingProviderId }
        OutlinedTextField(
            value = providerEndpoint,
            onValueChange = { providerEndpoint = it },
            label = { Text("عنوان API الآمن (HTTPS)") },
            singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = providerModel,
            onValueChange = { providerModel = it },
            label = { Text("اسم النموذج") },
            singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = providerApiKey,
            onValueChange = { providerApiKey = it },
            label = { Text("مفتاح API") },
            placeholder = {
                Text(if (selectedConnection?.hasApiKey == true) "محفوظ مشفّراً؛ فارغ للإبقاء عليه" else "أدخل المفتاح لهذا المزوّد")
            },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White),
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                status = if (onSaveProviderConnection(
                        editingProviderId,
                        providerEndpoint,
                        providerModel,
                        providerApiKey
                    )
                ) {
                    providerApiKey = ""
                    "حُفظ إعداد ${selectedConnection?.label} بشكل مستقل."
                } else {
                    "تعذّر الحفظ: استخدم عنوان HTTPS صالحاً واسم نموذج."
                }
            }) { Text("حفظ اتصال ${selectedConnection?.label ?: ""}") }
            if (selectedConnection?.hasApiKey == true) {
                OutlinedButton(onClick = {
                    onClearProviderApiKey(editingProviderId)
                    providerApiKey = ""
                    status = "أُزيل مفتاح ${selectedConnection.label} من التخزين المشفّر."
                }) { Text("مسح المفتاح") }
            }
        }
        OutlinedButton(onClick = {
            status = "جارٍ اختبار اتصال ${selectedConnection?.label}..."
            onCheckProviderConnection(editingProviderId) { result -> status = result }
        }) { Text("اختبار اتصال ${selectedConnection?.label ?: ""}") }
        Text(
            "ChatGPT وOpenAI يستخدمان واجهة OpenAI لكن لكل منهما عنواناً ومفتاحاً ونموذجاً مستقلًا. Claude يستخدم واجهته الرسمية. مفاتيح المزوّد تُرسل مباشرة إلى عنوان HTTPS الذي اخترته.",
            color = Color.LightGray,
            fontSize = 11.sp
        )
        HorizontalDivider(color = Color.Gray)
        Text("تطبيقات الجهاز", color = Color.White, fontWeight = FontWeight.Bold)
        Text(
            "يعرض CASPER التطبيقات التي تظهر في مشغّل Android فقط. الفتح والمشاركة يتمان عبر النظام وباختيارك.",
            color = Color.LightGray,
            fontSize = 12.sp
        )
        OutlinedButton(onClick = onScanInstalledApps) { Text("فحص التطبيقات المثبّتة") }
        if (installedApps.isNotEmpty()) {
            OutlinedTextField(
                value = installedAppFilter,
                onValueChange = { installedAppFilter = it },
                label = { Text("تصفية التطبيقات") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            installedApps.filter {
                installedAppFilter.isBlank() ||
                    it.label.contains(installedAppFilter, ignoreCase = true) ||
                    it.packageName.contains(installedAppFilter, ignoreCase = true)
            }.forEach { installedApp ->
                Row(
                    Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(12.dp)).padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(installedApp.label, color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text(installedApp.packageName, color = Color.LightGray, fontSize = 10.sp)
                    }
                    TextButton(onClick = {
                        status = if (onOpenInstalledApp(installedApp.packageName)) {
                            "فُتح ${installedApp.label}."
                        } else {
                            "تعذّر فتح ${installedApp.label}."
                        }
                    }) { Text("فتح") }
                    TextButton(onClick = {
                        try {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.parse("package:${installedApp.packageName}")
                                )
                            )
                        } catch (_: ActivityNotFoundException) {
                            status = "تعذّر فتح إعدادات ${installedApp.label}."
                        }
                    }) { Text("إعدادات") }
                    TextButton(onClick = {
                        if (query.isBlank()) {
                            status = "اكتب نصاً في خانة المحادثة لمشاركته مع التطبيق."
                        } else {
                            try {
                                val shareIntent = Intent(Intent.ACTION_SEND)
                                    .setType("text/plain")
                                    .setPackage(installedApp.packageName)
                                    .putExtra(Intent.EXTRA_TEXT, query)
                                context.startActivity(Intent.createChooser(shareIntent, "مشاركة مع ${installedApp.label}"))
                            } catch (_: ActivityNotFoundException) {
                                status = "لا يقبل ${installedApp.label} مشاركة النص."
                            }
                        }
                    }) { Text("مشاركة") }
                }
            }
        }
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

@Composable
private fun CasperMiniAvatar(avatarPath: String?, modifier: Modifier = Modifier) {
    Box(
        modifier
            .shadow(8.dp, CircleShape)
            .background(Brush.radialGradient(listOf(Color(0xFF1779B5), Color(0xFF081A39))), CircleShape)
            .border(1.dp, Cyan, CircleShape)
            .clip(CircleShape),
        contentAlignment = Alignment.Center
    ) {
        avatarPath?.let { path ->
            AsyncImage(
                model = File(path),
                contentDescription = "صورة كاسبر",
                modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop
            )
        } ?: Text("✦", color = Color(0xFFB6F3FF), fontSize = 24.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CasperBotFace(
    mood: String,
    expression: String,
    speaking: Boolean,
    avatarPath: String?,
    size: androidx.compose.ui.unit.Dp = 174.dp
) {
    val sizeScale = size.value / 174f
    val speakingTransition = rememberInfiniteTransition(label = "speaking")
    val mouthHeight by speakingTransition.animateFloat(
        initialValue = 6f,
        targetValue = if (speaking) 14f else 8f,
        animationSpec = infiniteRepeatable(
            animation = tween(220, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mouth"
    )
    val eyeScale by animateFloatAsState(
        targetValue = if (expression == "thinking") 0.72f else 1f,
        animationSpec = tween(260),
        label = "eyes"
    )
    val faceScale by animateFloatAsState(
        targetValue = if (speaking) 1.035f else 1f,
        animationSpec = tween(320),
        label = "face"
    )
    val faceShape = RoundedCornerShape((42 * sizeScale).dp)
    Box(
        Modifier
            .size(size)
            .graphicsLayer(scaleX = faceScale, scaleY = faceScale)
            .shadow((16 * sizeScale).dp, faceShape)
            .background(
                Brush.radialGradient(listOf(Color(0xFF234B66), Color(0xFF101722))),
                faceShape
            )
            .border(1.dp, Cyan.copy(alpha = 0.55f), faceShape),
        contentAlignment = Alignment.Center
    ) {
        avatarPath?.let { path ->
            AsyncImage(
                model = File(path),
                contentDescription = "الصورة الشخصية المتحركة لكاسبر",
                modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop
            )
        } ?: Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy((24 * sizeScale).dp)) {
                Eye(expression, eyeScale * sizeScale)
                Eye(expression, eyeScale * sizeScale)
            }
            Spacer(Modifier.height((18 * sizeScale).dp))
            Text("✦", color = Cyan, fontSize = (16 * sizeScale).sp)
        }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = (if (avatarPath == null) 32 else 18).let { (it * sizeScale).dp })
                .width((if (expression == "happy") 46 else 34).let { (it * sizeScale).dp })
                .height((mouthHeight * sizeScale).dp)
                .shadow((8 * sizeScale).dp, RoundedCornerShape(50))
                .background(Cyan.copy(alpha = 0.82f), RoundedCornerShape(50))
        )
    }
}
@Composable
private fun Eye(expression: String, scale: Float) {
    Box(
        Modifier.size(
            width = (42 * scale).dp,
            height = (54 * scale).dp
        )
            .shadow(8.dp, RoundedCornerShape(50))
            .background(
                Brush.verticalGradient(listOf(Color.White, Color(0xFF83E7FF))),
                RoundedCornerShape(50)
            )
            .border(1.dp, Color.White.copy(alpha = 0.75f), RoundedCornerShape(50)),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(25.dp).background(
                Brush.radialGradient(listOf(Color(0xFF35C8F2), Color(0xFF075B80))),
                RoundedCornerShape(50)
            ),
            contentAlignment = Alignment.TopEnd
        ) {
            Box(Modifier.padding(4.dp).size(7.dp).background(Color.White, RoundedCornerShape(50)))
            Box(
                Modifier.align(Alignment.BottomStart).padding(5.dp).size(4.dp)
                    .background(Color(0xFFB9F3FF), RoundedCornerShape(50))
            )
        }
    }
}
@Composable
private fun MessageBubble(msg: ChatMessage, avatarPath: String?, onSpeak: () -> Unit) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (msg.fromUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom
    ) {
        if (!msg.fromUser) CasperMiniAvatar(avatarPath, Modifier.size(34.dp))
        Column(
            Modifier.padding(horizontal = 6.dp)
                .widthIn(max = 320.dp)
                .background(
                    if (msg.fromUser) {
                        Brush.linearGradient(listOf(Color(0xFF168CE8), ChatBlue, Color(0xFF0753B5)))
                    } else {
                        Brush.linearGradient(listOf(AssistantBubble, Color(0xFF142A4E)))
                    },
                    RoundedCornerShape(
                        topStart = 22.dp,
                        topEnd = 22.dp,
                        bottomEnd = if (msg.fromUser) 5.dp else 22.dp,
                        bottomStart = if (msg.fromUser) 22.dp else 5.dp
                    )
                )
                .border(
                    1.dp,
                    if (msg.fromUser) Color(0xFF4A9FFF).copy(alpha = 0.55f) else Color(0xFF31588A),
                    RoundedCornerShape(22.dp)
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            if (!msg.fromUser) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("CASPER", color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Casper reply", msg.text))
                        Toast.makeText(context, "نُسخ الرد.", Toast.LENGTH_SHORT).show()
                    }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "نسخ الرد", tint = Cyan, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onSpeak, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Default.VolumeUp,
                            contentDescription = "اقرأ الرد بصوت",
                            tint = Cyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            Text(msg.text, color = Color.White, fontSize = 16.sp, lineHeight = 24.sp)
            msg.imagePath?.let { path ->
                AsyncImage(
                    model = File(path),
                    contentDescription = "صورة مرفقة بالمحادثة",
                    modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp)
                )
            }
            if (!msg.fromUser) {
                val sourceLabel = when (msg.source) {
                    "claude" -> "Claude"
                    "chatgpt" -> "ChatGPT"
                    "openai" -> "OpenAI"
                    "cloud" -> "CASPER · متصل"
                    else -> "وضع محلي"
                }
                Text(sourceLabel, color = Color(0xFF9AB4DC), fontSize = 10.sp)
            }
        }
    }
}
