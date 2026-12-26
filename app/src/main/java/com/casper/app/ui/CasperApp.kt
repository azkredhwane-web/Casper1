package com.casper.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.casper.app.data.ChatMessage

private val Navy = Color(0xFF101827)
private val Panel = Color(0xFF1D2A3D)
private val Cyan = Color(0xFF53D7F5)

@Composable
fun CasperApp(vm: CasperViewModel) {
    val state by vm.state.collectAsState()
    var input by remember { mutableStateOf("") }
    var showDreams by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize(), color = Navy) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("CASPER", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { showDreams = !showDreams }) {
                        Text(if (showDreams) "المحادثة" else "أحلامي", color = Cyan)
                    }
                    AssistChip(onClick = {}, label = { Text(state.mode) })
                }
            }
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Panel, Color(0xFF182235))), RoundedCornerShape(24.dp)).padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CasperBotFace(state.mood)
                Text("أنا كاسبر", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("لدي رأيي الخاص… ولن أوافقك دائماً", color = Color.LightGray, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                Text("الحالة: ${state.mood}", color = Cyan, fontSize = 12.sp)
            }
            Spacer(Modifier.height(12.dp))
            if (showDreams) {
                CasperDreams(Modifier.weight(1f))
            } else {
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), reverseLayout = false, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.messages, key = { it.id }) { msg -> MessageBubble(msg) }
                    if (state.busy) item { Text("كاسبر يفكر…", color = Cyan, modifier = Modifier.padding(8.dp)) }
                }
            }
            if (!showDreams) Row(
                Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(18.dp)).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = input, onValueChange = { input = it },
                    modifier = Modifier.weight(1f).padding(10.dp),
                    textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 16.sp),
                    decorationBox = { inner -> if (input.isEmpty()) Text("اكتب لكاسبر…", color = Color.Gray); inner() }
                )
                IconButton(onClick = { vm.send(input); input = "" }, enabled = !state.busy) {
                    Icon(Icons.Default.Send, contentDescription = "إرسال", tint = Cyan)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = vm::clear) { Icon(Icons.Default.Refresh, null); Text("محادثة جديدة") }
                Text("مالك التطبيق: رضوان علي زروقي", color = Color.Gray, fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterVertically))
            }
        }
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

@Composable
private fun CasperBotFace(mood: String) {
    Box(Modifier.size(174.dp).background(Color(0xFF101722), RoundedCornerShape(42.dp)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Eye()
                Eye()
            }
            Spacer(Modifier.height(18.dp))
            Box(Modifier.width(34.dp).height(8.dp).background(Cyan, RoundedCornerShape(50)))
            Spacer(Modifier.height(14.dp))
            Text("✦", color = Cyan, fontSize = 16.sp)
        }
    }
}
@Composable private fun Eye() {
    Box(Modifier.size(width = 42.dp, height = 54.dp).background(Color(0xFFB9F3FF), RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
        Box(Modifier.size(25.dp).background(Color(0xFF087BAF), RoundedCornerShape(50)), contentAlignment = Alignment.TopEnd) {
            Box(Modifier.padding(4.dp).size(7.dp).background(Color.White, RoundedCornerShape(50)))
        }
    }
}
@Composable
private fun MessageBubble(msg: ChatMessage) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (msg.fromUser) Arrangement.End else Arrangement.Start) {
        Column(
            Modifier.widthIn(max = 300.dp).background(if (msg.fromUser) Color(0xFF075B80) else Panel,
                RoundedCornerShape(18.dp)).padding(12.dp)
        ) {
            if (!msg.fromUser) Text("كاسبر", color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(msg.text, color = Color.White, fontSize = 14.sp)
            if (!msg.fromUser) Text(if (msg.source == "cloud") "عبر الإنترنت" else "وضع محلي", color = Color.LightGray, fontSize = 9.sp)
        }
    }
}
