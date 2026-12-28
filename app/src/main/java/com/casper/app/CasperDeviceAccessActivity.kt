package com.casper.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.casper.app.ui.theme.CasperTheme

class CasperDeviceAccessActivity : ComponentActivity() {
    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { refreshPermissions++ }

    private var refreshPermissions by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CasperTheme {
                val granted = remember(refreshPermissions) {
                    fun has(permission: String) =
                        checkSelfPermission(permission) == android.content.pm.PackageManager.PERMISSION_GRANTED
                    mapOf(
                        "الكاميرا" to has(Manifest.permission.CAMERA),
                        "الميكروفون" to has(Manifest.permission.RECORD_AUDIO),
                        "الموقع" to (has(Manifest.permission.ACCESS_FINE_LOCATION) ||
                            has(Manifest.permission.ACCESS_COARSE_LOCATION)),
                        "الإشعارات" to (Build.VERSION.SDK_INT < 33 ||
                            has(Manifest.permission.POST_NOTIFICATIONS)),
                        "الصور" to if (Build.VERSION.SDK_INT >= 33)
                            (has(Manifest.permission.READ_MEDIA_IMAGES) ||
                                (Build.VERSION.SDK_INT >= 34 && has(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)))
                            else true,
                        "الفيديو" to (Build.VERSION.SDK_INT < 33 || has(Manifest.permission.READ_MEDIA_VIDEO)),
                        "الصوت" to (Build.VERSION.SDK_INT < 33 || has(Manifest.permission.READ_MEDIA_AUDIO))
                    )
                }
                Surface(Modifier.fillMaxSize(), color = Color(0xFF101827)) {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("بيئة CASPER", color = Color.White, fontSize = 25.sp)
                        Text(
                            "إدارة وصول كاسبر إلى وظائف الهاتف. كل صلاحية تُطلب عند الحاجة وبموافقة Android.",
                            color = Color(0xFFB9C7D8), fontSize = 14.sp
                        )
                        AccessCard("الكاميرا", granted["الكاميرا"] == true,
                            "التقاط الصور وتحليلها.") {
                            if (granted["الكاميرا"] == true) openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS) else request(Manifest.permission.CAMERA)
                        }
                        AccessCard("الميكروفون", granted["الميكروفون"] == true,
                            "إدخال الأوامر بالصوت.") {
                            if (granted["الميكروفون"] == true) openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS) else request(Manifest.permission.RECORD_AUDIO)
                        }
                        AccessCard("الموقع", granted["الموقع"] == true,
                            "يُستخدم فقط عند طلب خدمة تعتمد على موقعك.") {
                            if (granted["الموقع"] == true) openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS) else request(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
                        }
                        AccessCard("الإشعارات", granted["الإشعارات"] == true,
                            "التنبيهات والتذكيرات. Android 13 وما بعده يتطلب الموافقة.") {
                            if (granted["الإشعارات"] == true) openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS) else if (Build.VERSION.SDK_INT >= 33) request(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        AccessCard("الصور والفيديو والصوت", listOf("الصور", "الفيديو", "الصوت").all { granted[it] == true },
                            "اختيار الوسائط التي تسمح بمشاركتها مع كاسبر.") {
                            if (listOf("الصور", "الفيديو", "الصوت").all { granted[it] == true }) {
                                openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                            } else {
                            val permissions = mutableListOf<String>()
                            if (Build.VERSION.SDK_INT >= 33) {
                                permissions += Manifest.permission.READ_MEDIA_IMAGES
                                permissions += Manifest.permission.READ_MEDIA_VIDEO
                                permissions += Manifest.permission.READ_MEDIA_AUDIO
                                if (Build.VERSION.SDK_INT >= 34) permissions += Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                            }
                            if (permissions.isNotEmpty()) permissionLauncher.launch(permissions.toTypedArray())
                            }
                        }
                        Divider(color = Color(0xFF34445C))
                        Text("إعدادات النظام", color = Color(0xFF53D7F5), fontSize = 18.sp)
                        SystemCard("النافذة العائمة", "السماح بأيقونة CASPER فوق التطبيقات.") {
                            openSettings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                        }
                        SystemCard("قراءة محتوى الشاشة", "تفعيل خدمة الوصول لقراءة النص الظاهر عند طلبك فقط.") {
                            openSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                        }
                        SystemCard("تثبيت تحديثات CASPER", "السماح بتثبيت تحديث التطبيق بعد موافقتك.") {
                            openSettings(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                        }
                        SystemCard("إعدادات التطبيق", "إدارة الأذونات أو إيقاف أي صلاحية في أي وقت.") {
                            openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        }
                        Text(
                            "لا يطلب CASPER صلاحية الوصول الشامل إلى كل الملفات أو جهات الاتصال أو الرسائل تلقائياً. اختيار الملفات يتم عبر نافذة Android الآمنة.",
                            color = Color(0xFF9EACC0), fontSize = 12.sp
                        )
                        OutlinedButton(onClick = { finish() }, modifier = Modifier.fillMaxWidth()) {
                            Text("العودة إلى CASPER")
                        }
                    }
                }
            }
        }
    }

    private fun request(vararg permissions: String) {
        val needed = permissions.filter {
            Build.VERSION.SDK_INT >= 23 &&
                checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        if (needed.isNotEmpty()) permissionLauncher.launch(needed.toTypedArray())
    }

    private fun openSettings(action: String) {
        val intent = when (action) {
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS ->
                Intent(action, Uri.parse("package:$packageName"))
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES ->
                Intent(action, Uri.parse("package:$packageName"))
            else -> Intent(action)
        }
        try { startActivity(intent) } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
    }
}

@Composable
private fun AccessCard(title: String, enabled: Boolean, description: String, onClick: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1D2A3D)),
        shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(title, color = Color.White, fontSize = 16.sp)
                Text(if (enabled) "مفعّل" else "غير مفعّل", color = if (enabled) Color(0xFF75D6A5) else Color(0xFFFFC36B))
            }
            Text(description, color = Color(0xFFB9C7D8), fontSize = 12.sp)
            TextButton(onClick = onClick) { Text(if (enabled) "إدارة الصلاحية" else "طلب الصلاحية", color = Color(0xFF53D7F5)) }
        }
    }
}

@Composable
private fun SystemCard(title: String, description: String, onClick: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1D2A3D)),
        shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(),
        onClick = onClick) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, color = Color.White, fontSize = 16.sp)
            Text(description, color = Color(0xFFB9C7D8), fontSize = 12.sp)
        }
    }
}
