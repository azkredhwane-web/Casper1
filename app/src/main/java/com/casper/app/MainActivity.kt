package com.casper.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.viewmodel.compose.viewModel
import com.casper.app.ui.CasperApp
import com.casper.app.ui.CasperViewModel
import com.casper.app.ui.theme.CasperTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CasperTheme {
                val vm: CasperViewModel = viewModel()
                CasperApp(vm)
            }
        }
    }
}
