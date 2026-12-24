package com.slowbuild.hyperoscustom

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HyperOsCustomTheme(mode: String = "system", content: @Composable () -> Unit) {
    val dark = when (mode) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    // Pure black / pure white, neutral greys only: no brand tint.
    val colors = if (dark) darkColorScheme(primary = Color.White, onPrimary = Color.Black,
        primaryContainer = Color(0xFF1F1F1F), onPrimaryContainer = Color.White,
        background = Color.Black, onBackground = Color(0xFFF2F2F2),
        inverseSurface = Color(0xFFF2F2F2), inverseOnSurface = Color(0xFF111111), inversePrimary = Color(0xFF111111),
        surface = Color(0xFF0E0E0E), surfaceVariant = Color(0xFF1A1A1A),
        onSurface = Color(0xFFF2F2F2), onSurfaceVariant = Color(0xFF9A9A9A), outlineVariant = Color(0xFF262626),
        surfaceContainerHigh = Color(0xFF161616), surfaceContainerHighest = Color(0xFF1F1F1F), surfaceContainer = Color(0xFF0E0E0E),
        outline = Color(0xFF4D4D4D))
        else lightColorScheme(primary = Color(0xFF111111), onPrimary = Color.White,
            primaryContainer = Color(0xFFEDEDED), onPrimaryContainer = Color(0xFF111111),
            background = Color.White, onBackground = Color(0xFF111111),
            inverseSurface = Color(0xFF111111), inverseOnSurface = Color.White, inversePrimary = Color.White,
            surface = Color(0xFFF6F6F6), surfaceVariant = Color(0xFFEDEDED),
            onSurface = Color(0xFF111111), onSurfaceVariant = Color(0xFF6B6B6B), outlineVariant = Color(0xFFE2E2E2),
            surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFEDEDED), surfaceContainer = Color(0xFFF6F6F6),
            outline = Color(0xFF9A9A9A))
    MaterialTheme(colorScheme = colors, shapes = Shapes(medium = RoundedCornerShape(18.dp),
        large = RoundedCornerShape(24.dp))) {
        // no pressed ripple: it gets clipped inside padded buttons
        CompositionLocalProvider(LocalRippleConfiguration provides null, LocalIsDark provides dark, content = content)
    }
}

internal val LocalIsDark = staticCompositionLocalOf { false }

private fun themeIcon(name: String, path: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
    .addPath(PathParser().parsePathString(path).toNodes(), fill = SolidColor(Color.Black)).build()
internal val MoonIcon = themeIcon("Moon", "M12,3c-4.97,0 -9,4.03 -9,9s4.03,9 9,9 9,-4.03 9,-9c0,-0.46 -0.04,-0.92 -0.1,-1.36 -0.98,1.37 -2.58,2.26 -4.4,2.26 -2.98,0 -5.4,-2.42 -5.4,-5.4 0,-1.81 0.89,-3.42 2.26,-4.4C12.92,3.04 12.46,3 12,3z")
internal val SunIcon = themeIcon("Sun", "M12,7c-2.76,0 -5,2.24 -5,5s2.24,5 5,5 5,-2.24 5,-5 -2.24,-5 -5,-5zM2,13h2c0.55,0 1,-0.45 1,-1s-0.45,-1 -1,-1H2c-0.55,0 -1,0.45 -1,1s0.45,1 1,1zM20,13h2c0.55,0 1,-0.45 1,-1s-0.45,-1 -1,-1h-2c-0.55,0 -1,0.45 -1,1s0.45,1 1,1zM11,2v2c0,0.55 0.45,1 1,1s1,-0.45 1,-1V2c0,-0.55 -0.45,-1 -1,-1s-1,0.45 -1,1zM11,20v2c0,0.55 0.45,1 1,1s1,-0.45 1,-1v-2c0,-0.55 -0.45,-1 -1,-1s-1,0.45 -1,1zM5.99,4.58c-0.39,-0.39 -1.03,-0.39 -1.41,0 -0.39,0.39 -0.39,1.03 0,1.41l1.06,1.06c0.39,0.39 1.03,0.39 1.41,0s0.39,-1.03 0,-1.41L5.99,4.58zM18.36,16.95c-0.39,-0.39 -1.03,-0.39 -1.41,0 -0.39,0.39 -0.39,1.03 0,1.41l1.06,1.06c0.39,0.39 1.03,0.39 1.41,0 0.39,-0.39 0.39,-1.03 0,-1.41l-1.06,-1.06zM19.42,5.99c0.39,-0.39 0.39,-1.03 0,-1.41 -0.39,-0.39 -1.03,-0.39 -1.41,0l-1.06,1.06c-0.39,0.39 -0.39,1.03 0,1.41s1.03,0.39 1.41,0l1.06,-1.06zM7.05,18.36c0.39,-0.39 0.39,-1.03 0,-1.41 -0.39,-0.39 -1.03,-0.39 -1.41,0l-1.06,1.06c-0.39,0.39 -0.39,1.03 0,1.41s1.03,0.39 1.41,0l1.06,-1.06z")
