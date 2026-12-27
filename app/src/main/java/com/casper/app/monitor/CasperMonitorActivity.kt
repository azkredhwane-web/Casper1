package com.casper.app.monitor

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.casper.app.workspace.CasperWorkspace
import com.casper.app.workspace.WorkspaceArea
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private val Bg = Color(0xFF101827)
private val Accent = Color(0xFF53D7F5)
private val CardBg = Color(0xFF1D2A3D)

class CasperMonitorActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { MonitorScreen(
            onOpenBuild = { url -> startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        ) } }
    }
}

private data class BuildInfo(
    val status: String = "لم يتم الفحص بعد",
    val conclusion: String = "—",
    val branch: String = "local-first-v1",
    val sha: String = "—",
    val url: String = "https://github.com/azkredhwane-web/Casper1/actions",
    val updated: String = "—",
    val error: String = ""
)

@Composable
private fun MonitorScreen(onOpenBuild: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var build by remember { mutableStateOf(BuildInfo()) }
    var loading by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var lastCheck by remember { mutableStateOf("لم يبدأ الفحص") }
    var crashLog by remember { mutableStateOf(CasperErrorLogger.read(context)) }
    val workspace = remember { CasperWorkspace(context) }
    val modelFiles = remember(refreshKey) { workspace.list(WorkspaceArea.MODELS).filter { it.extension.equals("gguf", true) } }
    val used = remember(refreshKey) { workspace.usedBytes() }
    val free = remember(refreshKey) { workspace.availableBytes() }

    LaunchedEffect(refreshKey) {
        loading = true
        build = withContext(Dispatchers.IO) { fetchLatestBuild() }
        crashLog = withContext(Dispatchers.IO) { CasperErrorLogger.read(context) }
        lastCheck = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())
        loading = false
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            refreshKey++
        }
    }

    Surface(Modifier.fillMaxSize(), color = Bg) {
        LazyColumn(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text("مركز متابعة CASPER", color = Color.White, fontSize = 23.sp)
                Text("حالة التطبيق والبناء والنموذج على الهاتف", color = Color.LightGray, fontSize = 12.sp)
            }
            item {
                MonitorCard("بناء نسخة Android", build.statusLabel(), "النتيجة: ${build.conclusionLabel()}\nالفرع: ${build.branch}\nCommit: ${build.sha.take(12)}\nآخر فحص: $lastCheck", if (build.error.isNotBlank()) build.error else "")
            }
            item {
                Button(onClick = { refreshKey++ }, enabled = !loading, colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
                    Text(if (loading) "جارٍ التحديث..." else "تحديث الحالة الآن", color = Bg)
                }
                TextButton(onClick = { onOpenBuild(build.url) }) { Text("فتح تفاصيل البناء على GitHub", color = Accent) }
            }
            item {
                MonitorCard("النموذج المحلي", if (modelFiles.isEmpty()) "لم يُثبت نموذج بعد" else "يوجد نموذج محلي", modelFiles.joinToString("\n") { "${it.name} — ${formatSize(it.length())}" }.ifBlank { "يمكن استيراد GGUF من قسم «مساحتي»." })
            }
            item { MonitorCard("مساحة التخزين", "المستخدم: ${formatSize(used)}", "المتاح: ${formatSize(free)}\nملفات النموذج: ${modelFiles.size}") }
            item { MonitorCard("طريقة العمل", "المحادثة محلية", "الإنترنت يُستخدم للبحث والتحديثات وتنزيل النماذج. لا تُرسل المحادثات إلى خادم الدردشة.") }
            item {
                MonitorCard(
                    "أخطاء التطبيق على هذا الهاتف",
                    if (crashLog.contains("لا توجد أخطاء")) "لا توجد أعطال مسجلة" else "يوجد سجل تشخيص محلي",
                    crashLog.takeLast(6500)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { crashLog = CasperErrorLogger.read(context) }) { Text("تحديث سجل الأخطاء", color = Accent) }
                    TextButton(onClick = { CasperErrorLogger.clear(context); crashLog = "لا توجد أخطاء مسجلة." }) { Text("مسح السجل", color = Color(0xFFFFB4B4)) }
                }
            }
            item { MonitorCard("ملاحظات", "متابعة تلقائية", "يُحدّث CASPER حالة البناء كل دقيقة عند فتح هذه الشاشة. إذا لم يتوفر الإنترنت، ستظهر رسالة خطأ بدلاً من حالة قديمة.") }
        }
    }
}

@Composable
private fun MonitorCard(title: String, status: String, details: String, error: String = "") {
    Card(colors = CardDefaults.cardColors(containerColor = CardBg)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, color = Accent, fontSize = 13.sp)
            Text(status, color = Color.White, fontSize = 18.sp)
            Text(details, color = Color.LightGray, fontSize = 12.sp)
            if (error.isNotBlank()) Text(error, color = Color(0xFFFFB4B4), fontSize = 11.sp)
        }
    }
}

private fun fetchLatestBuild(): BuildInfo {
    return try {
        val connection = (URL("https://api.github.com/repos/azkredhwane-web/Casper1/actions/runs?branch=local-first-v1&per_page=1").openConnection() as HttpURLConnection)
        connection.requestMethod = "GET"
        connection.connectTimeout = 12_000
        connection.readTimeout = 12_000
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", "CASPER-Android-Monitor")
        val code = connection.responseCode
        if (code !in 200..299) error("HTTP $code")
        val root = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        val runs = root.optJSONArray("workflow_runs")
        if (runs == null || runs.length() == 0) return BuildInfo(error = "لا توجد عمليات بناء مسجلة.")
        val run = runs.getJSONObject(0)
        BuildInfo(
            status = run.optString("status", "unknown"),
            conclusion = run.optString("conclusion", "—").takeUnless { it == "null" } ?: "قيد التنفيذ",
            branch = run.optString("head_branch", "local-first-v1"),
            sha = run.optString("head_sha", "—"),
            url = run.optString("html_url", "https://github.com/azkredhwane-web/Casper1/actions"),
            updated = run.optString("updated_at", "—")
        )
    } catch (e: Exception) {
        BuildInfo(error = "تعذر جلب الحالة: ${e.message ?: "اتصال غير متاح"}")
    }
}

private fun BuildInfo.statusLabel(): String = when (status) {
    "queued" -> "في قائمة الانتظار"
    "in_progress" -> "قيد البناء"
    "completed" -> "اكتمل البناء"
    else -> status
}
private fun BuildInfo.conclusionLabel(): String = when (conclusion) {
    "success" -> "نجاح"
    "failure" -> "فشل"
    "cancelled" -> "أُلغي"
    "—", "null" -> "قيد التنفيذ"
    else -> conclusion
}
private fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> String.format("%.2f GB", bytes / 1024.0 / 1024.0 / 1024.0)
    bytes >= 1024L * 1024L -> String.format("%.1f MB", bytes / 1024.0 / 1024.0)
    else -> String.format("%.1f KB", bytes / 1024.0)
}
