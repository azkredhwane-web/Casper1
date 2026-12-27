package com.casper.app

import android.os.Bundle
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.lifecycle.ViewModelProvider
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
        registerReceiver(
            screenTextReceiver,
            IntentFilter(CasperScreenReaderService.ACTION_SCREEN_TEXT),
            Context.RECEIVER_NOT_EXPORTED
        )
        setContent {
            CasperTheme {
                CasperApp(vm)
            }
        }
    }

    override fun onDestroy() {
        unregisterReceiver(screenTextReceiver)
        super.onDestroy()
    }
}
