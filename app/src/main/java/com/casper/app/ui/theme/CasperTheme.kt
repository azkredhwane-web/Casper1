package com.casper.app.ui.theme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Scheme = darkColorScheme(
    primary = Color(0xFF53D7F5),
    secondary = Color(0xFF9DB7D8),
    background = Color(0xFF101827),
    surface = Color(0xFF1D2A3D)
)
@Composable fun CasperTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}
