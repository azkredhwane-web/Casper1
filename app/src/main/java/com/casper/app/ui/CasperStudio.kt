package com.casper.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import android.os.Build
import com.casper.app.BuildConfig
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val StudioBg = Color(0xFF101827)
private val StudioPanel = Color(0xFF1D2A3D)
private val StudioCyan = Color(0xFF53D7F5)

@Composable
fun CasperVirtualRoom(
    mood: String,
    expression: String,
    speaking: Boolean,
    avatarPath: String?,
    onOpenChat: () -> Unit,
    onOpenGemi: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenGames: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "room_idle")
    val bob by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bob"
    )
    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF14263C), StudioBg))),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("CASPER • غرفتي", color = StudioCyan, fontWeight = FontWeight.Black, fontSize = 19.sp)
            Text("● متصل محلياً", color = Color(0xFF8EE7B2), fontSize = 11.sp)
        }
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(10.dp)
                .background(Brush.verticalGradient(listOf(Color(0xFF263D58), Color(0xFF17283D), Color(0xFF101827))), RoundedCornerShape(30.dp))
        ) {
            Box(Modifier.fillMaxWidth().height(70.dp).align(Alignment.BottomCenter).background(Color(0xFF24364A), RoundedCornerShape(bottomStart = 30.dp, bottomEnd = 30.dp)))
            Text("✦", Modifier.align(Alignment.TopStart).padding(24.dp), color = StudioCyan, fontSize = 24.sp)
            Text("☾", Modifier.align(Alignment.TopEnd).padding(26.dp), color = Color(0xFFFFD98A), fontSize = 25.sp)
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.scale(1f + bob * 0.025f).size(196.dp), contentAlignment = Alignment.Center) {
                    CasperBotFace(mood, expression, speaking, avatarPath, "", "default", Modifier) { _, _ -> }
                }
                Spacer(Modifier.height(14.dp))
                Text("أنا كاسبر", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                Text("مزاجي: $mood", color = StudioCyan, fontSize = 13.sp)
                Text(if (speaking) "أتحدث معك الآن…" else "المسني أو افتح الدردشة لنتحدث", color = Color.LightGray, fontSize = 12.sp)
            }
            Row(Modifier.align(Alignment.BottomCenter).padding(14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RoomAction("💬", "دردشة", onOpenChat)
                RoomAction("🧠", "GEMI", onOpenGemi)
                RoomAction("🧰", "أدوات", onOpenTools)
            }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            RoomAction("🎮", "ألعاب", onOpenGames)
            RoomAction("⚙", "إعدادات", onOpenSettings)
            RoomAction("✨", "استكشف", onOpenTools)
        }
    }
}

@Composable
private fun RoomAction(symbol: String, label: String, onClick: () -> Unit) {
    Column(
        Modifier.background(StudioPanel, RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 15.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(symbol, fontSize = 20.sp)
        Text(label, color = Color.White, fontSize = 11.sp)
    }
}

@Composable
fun CasperGemiWorkbench(
    onAsk: (String, String) -> Unit,
    initialCrashLog: String = "",
    modifier: Modifier = Modifier
) {
    var request by remember { mutableStateOf("") }
    var projectNotes by remember { mutableStateOf("") }
    var plan by remember { mutableStateOf(false) }
    var crashLog by remember(initialCrashLog) { mutableStateOf(initialCrashLog) }
    var diagnosticSent by remember { mutableStateOf(false) }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("GEMI • مهندس المشروع", color = StudioCyan, fontSize = 23.sp, fontWeight = FontWeight.Black)
        Text("مساحة عمل مستقلة لمراجعة CASPER وتخطيط التطويرات. لن تُعدّل الملفات أو تُحذف دون موافقة صريحة.", color = Color.LightGray, fontSize = 13.sp)
        Card(colors = CardDefaults.cardColors(containerColor = StudioPanel)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("مهمة المهندس", color = Color.White, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = request, onValueChange = { request = it }, modifier = Modifier.fillMaxWidth(),
                    label = { Text("ما الذي تريد من GEMI فحصه؟") },
                    minLines = 3, colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                        focusedBorderColor = StudioCyan, unfocusedBorderColor = Color.Gray,
                        focusedLabelColor = StudioCyan, unfocusedLabelColor = Color.LightGray
                    )
                )
                OutlinedTextField(
                    value = projectNotes, onValueChange = { projectNotes = it }, modifier = Modifier.fillMaxWidth(),
                    label = { Text("ملاحظات أو سجل أخطاء / ملفات ذات صلة (اختياري)") },
                    minLines = 2, colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                        focusedBorderColor = StudioCyan, unfocusedBorderColor = Color.Gray,
                        focusedLabelColor = StudioCyan, unfocusedLabelColor = Color.LightGray
                    )
                )
                Button(onClick = {
                    val prompt = "أنت GEMI مهندس مشروع CASPER. حلّل الطلب والملاحظات، وقدّم خطة تنفيذ مقسمة إلى مراحل، وحدد الملفات المتأثرة والمخاطر والاختبارات. لا تدّع أنك عدّلت ملفات. لا تنفذ أي تعديل أو حذف دون موافقة صريحة.\nالمهمة: $request\nالملاحظات: $projectNotes"
                    onAsk(prompt, "fix")
                    plan = true
                }, enabled = request.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("تحليل وإنشاء خطة") }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = StudioPanel)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("تشخيص CASPER من داخل التطبيق", color = StudioCyan, fontWeight = FontWeight.Bold)
                Text("يُحمّل سجل الأعطال المحلي تلقائياً عند فتح GEMI. راجعه قبل إرساله إلى ChatGPT؛ لن يُرفع تلقائياً.", color = Color.LightGray, fontSize = 12.sp)
                OutlinedTextField(
                    value = crashLog, onValueChange = { crashLog = it },
                    modifier = Modifier.fillMaxWidth(), minLines = 3,
                    label = { Text("سجل الأعطال المحلي أو أضف تفاصيل أخرى") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                        focusedBorderColor = StudioCyan, unfocusedBorderColor = Color.Gray,
                        focusedLabelColor = StudioCyan, unfocusedLabelColor = Color.LightGray
                    )
                )
                val deviceReport = "CASPER diagnostic report\nApp version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\nAndroid: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})\nDevice: ${Build.MANUFACTURER} ${Build.MODEL}\n"
                Button(
                    onClick = {
                        val prompt = "أنت مهندس تشخيص لتطبيق CASPER Android. حلّل التقرير التالي، صنّف الأعطال حسب الخطورة، اربط السبب المحتمل بالملفات/المكونات، واقترح خطوات إعادة الإنتاج والإصلاح واختبارات التحقق. ميّز بين الحقائق والاحتمالات. لا تدّع الوصول إلى ملفات الجهاز أو تنفيذ إصلاح لم يحدث. لا تطلب أسراراً أو مفاتيح API.\n$deviceReport\nسجل العطل:\n${crashLog.ifBlank { "لم يرفق سجل؛ ابدأ بفحص بيئة التطبيق واقترح طريقة جمع سجل مناسب." }}\nطلب المستخدم: ${request.ifBlank { "افحص حالة التطبيق وحدد الأعطال المحتملة وخطوات التحقق." }}"
                        onAsk(prompt, "fix")
                        diagnosticSent = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("إرسال تقرير التشخيص إلى ChatGPT") }
                Text(
                    if (diagnosticSent) "أُرسل التقرير إلى المحادثة. تأكد أن مزوّد شو شو المحدد هو ChatGPT." else "يُرسل التقرير عند الضغط فقط؛ لا يتم رفع السجل تلقائياً في الخلفية.",
                    color = StudioCyan, fontSize = 11.sp
                )
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = StudioPanel)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("حماية مساحة العمل", color = Color.White, fontWeight = FontWeight.Bold)
                Text("• عزل ملفات المشروع عن النسخة المثبتة.\n• إنشاء نسخة احتياطية قبل التعديل.\n• عرض الفرق (Diff) قبل اعتماد أي تغيير.\n• موافقة منفصلة قبل الكتابة أو الحذف.\n• تشغيل البناء والاختبارات وتسجيل النتائج.", color = Color.LightGray, fontSize = 13.sp)
                Text(if (plan) "أُرسل طلب التحليل إلى محادثة CASPER؛ راجع الخطة هناك قبل أي تنفيذ." else "لم تُعتمد أي تغييرات على الملفات.", color = StudioCyan, fontSize = 12.sp)
            }
        }
        Text("ملاحظة: ربط GEMI بمحرّك Gemini وإدارة ملفات المستودع مباشرة يحتاج إعداداً آمناً لمفتاح Gemini وواجهة تنفيذ معزولة؛ هذه الشاشة لا تخزّن مفاتيح ولا تدّعي تنفيذ تغييرات.", color = Color(0xFFFFD98A), fontSize = 12.sp)
    }
}
