package com.casper.app

import android.os.Bundle
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.lifecycle.ViewModelProvider
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.casper.app.ui.CasperApp
import com.casper.app.ui.CasperViewModel
import com.casper.app.ui.theme.CasperTheme
import com.casper.app.accessibility.CasperScreenReaderService

class MainActivity : ComponentActivity() {
    private lateinit var vm: CasperViewModel
    private val screenTextReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            intent?.getStringExtra(CasperScreenReaderService.EXTRA_SCREEN_TEXT)?.let(vm::setScreenText)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        vm = ViewModelProvider(this)[CasperViewModel::class.java]
        val screenTextFilter = IntentFilter(CasperScreenReaderService.ACTION_SCREEN_TEXT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenTextReceiver, screenTextFilter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(screenTextReceiver, screenTextFilter)
        }
        setContent {
            CasperTheme {
                var unlocked by remember { mutableStateOf(!vm.hasAppPin) }
                var pin by remember { mutableStateOf("") }
                var error by remember { mutableStateOf("") }
                if (unlocked) {
                    CasperApp(vm)
                } else {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = Color(0xFF101827)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("كاسبر مقفل", color = Color.White, fontSize = 24.sp)
                            Spacer(Modifier.height(16.dp))
                            OutlinedTextField(
                                value = pin,
                                onValueChange = { pin = it.filter(Char::isDigit).take(12) },
                                label = { Text("رمز PIN") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                            )
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = {
                                if (vm.verifyAppPin(pin)) {
                                    unlocked = true
                                    pin = ""
                                    error = ""
                                } else {
                                    error = "رمز PIN غير صحيح."
                                }
                            }) { Text("فتح") }
                            if (error.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Text(error, color = Color(0xFFFFB4B4), fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        unregisterReceiver(screenTextReceiver)
        super.onDestroy()
    }
}
