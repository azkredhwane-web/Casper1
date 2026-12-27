package com.casper.app.search

import android.os.Bundle
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.launch

private val SearchNavy = Color(0xFF101827)
private val SearchPanel = Color(0xFF1D2A3D)
private val SearchCyan = Color(0xFF53D7F5)

class CasperSearchActivity : ComponentActivity() {
    companion object {
        const val EXTRA_QUERY = "com.casper.app.search.QUERY"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialQuery = intent.getStringExtra(EXTRA_QUERY).orEmpty()
        setContent { MaterialTheme { CasperSearchScreen(initialQuery, onBack = ::finish) } }
    }
}

@Composable
private fun CasperSearchScreen(initialQuery: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val repository = remember { CasperSearchRepository(context) }
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf(initialQuery) }
    var results by remember { mutableStateOf(emptyList<CasperSearchResult>()) }
    var selectedUrl by remember { mutableStateOf<String?>(null) }
    var selectedTitle by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var history by remember { mutableStateOf(repository.savedSearches()) }

    fun runSearch() {
        if (query.isBlank() || busy) return
        busy = true
        error = ""
        selectedUrl = null
        scope.launch {
            try {
                results = repository.search(query)
                history = repository.savedSearches()
                if (results.isEmpty()) error = "لم يعثر محرك البحث على نتائج ظاهرة لهذه العبارة."
            } catch (e: Exception) {
                error = e.message ?: "تعذر إكمال البحث. تحقق من الاتصال بالإنترنت."
            } finally { busy = false }
        }
    }

    Surface(Modifier.fillMaxSize(), color = SearchNavy) {
    Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "رجوع", tint = SearchCyan) }
            Column(Modifier.weight(1f)) {
                Text("CASPER SEARCH", color = Color.White, fontWeight = FontWeight.Black, fontSize = 20.sp)
                Text("بحث Google داخل كاسبر · سجل محفوظ على الهاتف", color = Color.LightGray, fontSize = 11.sp)
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text("ابحث في المواقع والصفحات…") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = SearchCyan,
                    unfocusedBorderColor = Color.Gray
                )
            )
            IconButton(onClick = { runSearch() }, enabled = !busy) {
                Icon(Icons.Default.Search, contentDescription = "بحث", tint = SearchCyan)
            }
        }

        if (selectedUrl != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { selectedUrl = null }) { Text("العودة للنتائج", color = SearchCyan) }
                Text(selectedTitle, color = Color.LightGray, maxLines = 1, modifier = Modifier.weight(1f))
            }
            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = false
                        settings.domStorageEnabled = false
                        webViewClient = WebViewClient()
                        webChromeClient = WebChromeClient()
                        loadUrl(selectedUrl!!)
                    }
                },
                update = { webView ->
                    if (webView.url != selectedUrl) webView.loadUrl(selectedUrl!!)
                }
            )
        } else {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = SearchCyan)
            if (error.isNotBlank()) Text(error, color = Color(0xFFFFB4B4), fontSize = 13.sp)
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (results.isNotEmpty()) {
                    item { Text("نتائج البحث", color = SearchCyan, fontWeight = FontWeight.Bold) }
                    items(results, key = { it.url }) { result ->
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable {
                                selectedTitle = result.title
                                selectedUrl = result.url
                            },
                            colors = CardDefaults.cardColors(containerColor = SearchPanel),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(result.title, color = SearchCyan, fontWeight = FontWeight.Bold)
                                if (result.snippet.isNotBlank()) Text(result.snippet, color = Color.White, fontSize = 13.sp)
                                Text(result.url, color = Color.LightGray, fontSize = 10.sp, maxLines = 1)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.OpenInBrowser, null, tint = SearchCyan, modifier = Modifier.size(15.dp))
                                    Text("فتح داخل كاسبر", color = SearchCyan, fontSize = 11.sp)
                                    Spacer(Modifier.weight(1f))
                                    if (isDirectFileUrl(result.url)) {
                                        TextButton(onClick = {
                                            runCatching {
                                                val uri = Uri.parse(result.url)
                                                val fileName = uri.lastPathSegment?.substringAfterLast('/')?.take(100)
                                                    ?.ifBlank { "download.bin" } ?: "download.bin"
                                                val request = DownloadManager.Request(uri)
                                                    .setTitle(fileName)
                                                    .setDescription("تنزيل عبر CASPER")
                                                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                                    .setAllowedOverMetered(true)
                                                    .setAllowedOverRoaming(false)
                                                    .setDestinationInExternalPublicDir(
                                                        Environment.DIRECTORY_DOWNLOADS,
                                                        "CASPER/$fileName"
                                                    )
                                                val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                                                manager.enqueue(request)
                                            }.onSuccess {
                                                Toast.makeText(context, "بدأ تنزيل الملف إلى مجلد Downloads/CASPER.", Toast.LENGTH_LONG).show()
                                            }.onFailure {
                                                Toast.makeText(context, "تعذر بدء التنزيل: ${it.message}", Toast.LENGTH_LONG).show()
                                            }
                                        }) {
                                            Icon(Icons.Default.Download, null, tint = SearchCyan)
                                            Text("تنزيل", color = SearchCyan, fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (history.isNotEmpty()) {
                    item { Text("عمليات البحث المحفوظة على الهاتف", color = SearchCyan, fontWeight = FontWeight.Bold) }
                    items(history, key = { it.first }) { saved ->
                        TextButton(onClick = {
                            query = saved.first
                            results = saved.second
                            error = ""
                        }) {
                            Text(saved.first, color = Color.White)
                        }
                    }
                } else {
                    item {
                        Text(
                            "ابحث عن أي موضوع. تُجلب النتائج من الإنترنت عند الطلب، ويُحفظ سجل البحث محلياً على هذا الهاتف.",
                            color = Color.LightGray,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }
}
    }


private fun isDirectFileUrl(value: String): Boolean {
    val path = Uri.parse(value).lastPathSegment?.lowercase().orEmpty()
    return listOf(
        ".apk", ".zip", ".7z", ".rar", ".pdf", ".gguf", ".bin", ".json",
        ".txt", ".csv", ".docx", ".xlsx", ".pptx", ".png", ".jpg", ".jpeg",
        ".webp", ".mp3", ".mp4", ".jar"
    ).any(path::endsWith)
}
