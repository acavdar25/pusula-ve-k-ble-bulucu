package com.acavdar.mikat.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class MikatExtraColors(
    val brass: Color,
    val brassSoft: Color,
    val aligned: Color,
    val alignedSoft: Color,
    val warn: Color,
    val warnSoft: Color,
    val dialFace: Color,
    val dialBezel: Color,
    val dialNorth: Color,
    val subtleSurface: Color,
    val border: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val heroAccent: Color
)

private val LightExtras = MikatExtraColors(
    brass = Color(0xFFB58025),
    brassSoft = Color(0x1FB58025),
    aligned = Color(0xFF237552),
    alignedSoft = Color(0x1F237552),
    warn = Color(0xFFC25E1D),
    warnSoft = Color(0x1EC25E1D),
    dialFace = Color(0xFFFAF7F0),
    dialBezel = Color(0xFFDAD1BF),
    dialNorth = Color(0xFFC43B2B),
    subtleSurface = Color(0xFFEEEAE0),
    border = Color(0xFFDAD3C5),
    heroStart = Color(0xFF1D5447),
    heroEnd = Color(0xFF153D34),
    heroAccent = Color(0xFFF3D078)
)

private val DarkExtras = MikatExtraColors(
    brass = Color(0xFFE3B64B),
    brassSoft = Color(0x28E3B64B),
    aligned = Color(0xFF3CB881),
    alignedSoft = Color(0x283CB881),
    warn = Color(0xFFEB9542),
    warnSoft = Color(0x24EB9542),
    dialFace = Color(0xFF16211F),
    dialBezel = Color(0xFF2A3835),
    dialNorth = Color(0xFFE55B4B),
    subtleSurface = Color(0xFF1F2D2A),
    border = Color(0xFF2D3E3A),
    heroStart = Color(0xFF1E3E37),
    heroEnd = Color(0xFF142824),
    heroAccent = Color(0xFFF3D078)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF1D5447),
    onPrimary = Color(0xFFFAF8F3),
    secondary = Color(0xFFB58025),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFF4F1EA),
    onBackground = Color(0xFF1A2A27),
    surface = Color(0xFFFCFBF7),
    onSurface = Color(0xFF1A2A27),
    surfaceVariant = Color(0xFFEEEAE0),
    onSurfaceVariant = Color(0xFF556561),
    outline = Color(0xFFDAD3C5)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF3FA688),
    onPrimary = Color(0xFF0E1816),
    secondary = Color(0xFFE3B64B),
    onSecondary = Color(0xFF141B19),
    background = Color(0xFF111B19),
    onBackground = Color(0xFFF1ECE1),
    surface = Color(0xFF192623),
    onSurface = Color(0xFFF1ECE1),
    surfaceVariant = Color(0xFF22312E),
    onSurfaceVariant = Color(0xFFA7B3AF),
    outline = Color(0xFF2D3E3A)
)

val LocalMikatColors = staticCompositionLocalOf { LightExtras }

@Composable
fun MikatTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    val extras = if (darkTheme) DarkExtras else LightExtras

    CompositionLocalProvider(LocalMikatColors provides extras) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
