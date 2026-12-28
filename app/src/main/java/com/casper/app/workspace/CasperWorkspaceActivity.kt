package com.casper.app.workspace

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.unit.sp
import com.casper.app.data.LocalModelCatalog
import com.casper.app.data.LocalModelManager
import kotlinx.coroutines.launch
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

private val WorkspaceBg = Color(0xFF101827)
private val WorkspaceAccent = Color(0xFF53D7F5)

class CasperWorkspaceActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Surface(color = WorkspaceBg) { WorkspaceScreen(onBack = ::finish) } } }
    }
}

@Composable
private fun WorkspaceScreen(onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val workspace = remember { CasperWorkspace(context) }
    var selected by remember { mutableStateOf<WorkspaceArea?>(null) }
    var files by remember { mutableStateOf(emptyList<File>()) }
    var refresh by remember { mutableIntStateOf(0) }
    var importStatus by remember { mutableStateOf("") }
    var downloading by remember { mutableStateOf(false) }\n    var selectedModelName by remember { mutableStateOf(modelManager.selectedModel()?.name.orEmpty()) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var downloadLabel by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val modelManager = remember { LocalModelManager(context) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val modelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                } ?: "model.gguf"
                val input = context.contentResolver.openInputStream(uri) ?: error("تعذر قراءة الملف.")
                val saved = workspace.importModel(name, input)
                modelManager.selectModel(saved.name)
                selectedModelName = saved.name
                importStatus = "تم استيراد النموذج والتحقق منه: ${saved.name} (${formatBytes(saved.length())})"
                if (selected == WorkspaceArea.MODELS) files = workspace.list(WorkspaceArea.MODELS)
                refresh++
            } catch (e: Exception) {
                importStatus = e.message ?: "فشل استيراد النموذج."
            }
        }
    }

    val labels = mapOf(
        WorkspaceArea.MODELS to "نماذج الذكاء الاصطناعي",
        WorkspaceArea.COMMANDS to "الأوامر والإضافات",
        WorkspaceArea.MODIFICATIONS to "تعديلات كاسبر وإصداراتها",
        WorkspaceArea.BACKUPS to "النسخ الاحتياطية",
        WorkspaceArea.UPDATES to "تحديثات التطبيق",
        WorkspaceArea.KNOWLEDGE to "المعرفة المحفوظة",
        WorkspaceArea.EXPORTS to "الملفات والتصدير"
    )

    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (selected != null) selected = null else onBack() }) {
                Icon(Icons.Default.ArrowBack, contentDescription = "رجوع", tint = WorkspaceAccent)
            }
            Column(Modifier.weight(1f)) {
                Text("CASPER WORKSPACE", color = Color.White, fontWeight = FontWeight.Black, fontSize = 19.sp)
                Text("مساحة العمل والتخزين المحلي", color = Color.LightGray, fontSize = 11.sp)
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1D2A3D))) {
            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                Text("مساحة الهاتف المتاحة", color = Color.LightGray, fontSize = 12.sp)
                Text(formatBytes(workspace.availableBytes()), color = WorkspaceAccent, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("حجم ملفات مساحة كاسبر: ${formatBytes(workspace.usedBytes())}", color = Color.White, fontSize = 12.sp)
                Text(workspace.rootDirectory().absolutePath, color = Color.Gray, fontSize = 9.sp)
            }
        }
        if (importStatus.isNotBlank()) {
            Text(importStatus, color = WorkspaceAccent, fontSize = 12.sp)
        }
        if (selected == null) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(WorkspaceArea.values().toList()) { area ->
                    Card(
                        Modifier.fillMaxWidth().clickable {
                            selected = area
                            files = workspace.list(area)
                            refresh++
                        },
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1D2A3D))
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Folder, null, tint = WorkspaceAccent)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(labels[area].orEmpty(), color = Color.White, fontWeight = FontWeight.Bold)
                                Text("${workspace.list(area).size} ملف", color = Color.LightGray, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        } else {
            Text(labels[selected].orEmpty(), color = WorkspaceAccent, fontWeight = FontWeight.Bold)
            if (selected == WorkspaceArea.MODELS) {
                val model = LocalModelCatalog.models.first()
                val installed = modelManager.installedModels().any { it.name == model.fileName }
                Text(if (installed) "النموذج مثبت على الهاتف" else "النموذج غير مثبت",
                    color = if (installed) WorkspaceAccent else Color.LightGray, fontSize = 12.sp)
                Text(model.displayName, color = Color.White, fontWeight = FontWeight.Bold)
                Text("الحجم التقريبي: ${formatBytes(model.approximateBytes)} • يحتاج اتصال إنترنت ومساحة فارغة كافية.",
                    color = Color.LightGray, fontSize = 11.sp)
                Text(model.notes, color = Color.LightGray, fontSize = 11.sp)
                Button(
                    enabled = !downloading && !installed,
                    onClick = {
                        downloading = true
                        downloadProgress = 0f
                        downloadLabel = "جارٍ الاتصال بمصدر النموذج..."
                        scope.launch {
                            try {
                                val file = modelManager.download(model) { bytesDone, totalBytes ->
                                    mainHandler.post {
                                        downloadProgress = if (totalBytes > 0) (bytesDone.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
                                        downloadLabel = "تم تنزيل " + (bytesDone / 1024 / 1024) + " من " + (totalBytes / 1024 / 1024) + " MB"
                                    }
                                }
                                files = workspace.list(WorkspaceArea.MODELS)
                                refresh++
                                importStatus = "اكتمل تنزيل النموذج والتحقق من ملفه: " + file.name
                            } catch (e: Exception) {
                                importStatus = e.message ?: "تعذر تنزيل النموذج."
                            } finally {
                                downloading = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6C4AB6))
                ) {
                    Text(if (installed) "النموذج مثبت" else if (downloading) "جارٍ التنزيل..." else "تنزيل النموذج مباشرة")
                }
                if (downloading) {
                    LinearProgressIndicator(progress = { downloadProgress }, modifier = Modifier.fillMaxWidth())
                    Text(downloadLabel, color = WorkspaceAccent, fontSize = 11.sp)
                    Text("اترك التطبيق مفتوحاً واتصال الإنترنت مستقراً حتى يكتمل التنزيل.",
                        color = Color.LightGray, fontSize = 10.sp)
                }
                OutlinedButton(onClick = { modelPicker.launch(arrayOf("*/*")) }, enabled = !downloading) {
                    Text("أو استيراد ملف GGUF من الهاتف")
                }
                Spacer(Modifier.height(8.dp))
                Text("النماذج المثبتة على الهاتف", color = WorkspaceAccent, fontWeight = FontWeight.Bold)
                val installedModels = modelManager.installedModels()
                if (installedModels.isEmpty()) {
                    Text("لم يتم العثور على ملفات GGUF صالحة في مجلد النماذج.", color = Color.LightGray, fontSize = 11.sp)
                } else {
                    installedModels.forEach { installedModel ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                selectedModelName = installedModel.name
                                modelManager.selectModel(installedModel.name)
                                importStatus = "النموذج النشط لكاسبر: ${installedModel.name}"
                            }.padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedModelName == installedModel.name,
                                onClick = {
                                    selectedModelName = installedModel.name
                                    modelManager.selectModel(installedModel.name)
                                    importStatus = "النموذج النشط لكاسبر: ${installedModel.name}"
                                }
                            )
                            Column(Modifier.weight(1f)) {
                                Text(installedModel.name, color = Color.White, fontSize = 12.sp)
                                Text(formatBytes(installedModel.length()), color = Color.LightGray, fontSize = 10.sp)
                            }
                        }
                    }
                    Text("يستخدم كاسبر النموذج المحدد في المحادثات المحلية التالية.", color = Color.LightGray, fontSize = 10.sp)
                }
            }
            key(refresh) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    items(files, key = { it.absolutePath }) { file ->
                        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1D2A3D))) {
                            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                Text(file.name, color = Color.White, fontWeight = FontWeight.Medium)
                                Text(formatBytes(file.length()), color = Color.LightGray, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
            TextButton(onClick = { files = workspace.list(selected!!); refresh++ }) {
                Text("تحديث القائمة", color = WorkspaceAccent)
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "${bytes} B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format("%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format("%.1f MB", mb)
    return String.format("%.2f GB", mb / 1024.0)
}
