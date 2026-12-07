@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package ir.gpos.waiter.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import ir.gpos.waiter.R

val Vazir = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_regular, FontWeight.Medium),
    Font(R.font.vazirmatn_bold, FontWeight.SemiBold),
    Font(R.font.vazirmatn_bold, FontWeight.Bold),
)

/** رنگ‌های معنایی وضعیت میز/سفارش (فراتر از رنگ‌های Material). */
class StatusColors(
    val free: Color, val busy: Color, val ready: Color, val reserved: Color, val success: Color, val warn: Color,
)
val LocalStatus = staticCompositionLocalOf {
    StatusColors(Color(0xFF2E9E4F), Color(0xFFE5484D), Color(0xFF3E8EF7), Color(0xFF8E6BD8), Color(0xFF2E9E4F), Color(0xFFE6A23C))
}

private val Dark = darkColorScheme(
    primary = Color(0xFFE3B23C), onPrimary = Color(0xFF1B1400),
    primaryContainer = Color(0xFF3A2E0B), onPrimaryContainer = Color(0xFFFFE08F),
    secondary = Color(0xFF8DB0FF), onSecondary = Color(0xFF0B1B3D),
    secondaryContainer = Color(0xFF1E2C4F), onSecondaryContainer = Color(0xFFD6E3FF),
    tertiary = Color(0xFF52D69A), onTertiary = Color(0xFF00391F),
    background = Color(0xFF0B0F1A), onBackground = Color(0xFFE8EAF0),
    surface = Color(0xFF121828), onSurface = Color(0xFFE8EAF0),
    surfaceVariant = Color(0xFF1B2338), onSurfaceVariant = Color(0xFFA9B1C6),
    surfaceContainerLowest = Color(0xFF0B0F1A), surfaceContainerLow = Color(0xFF0F1524),
    surfaceContainer = Color(0xFF141B2C), surfaceContainerHigh = Color(0xFF192137), surfaceContainerHighest = Color(0xFF1F2842),
    outline = Color(0xFF3A4562), outlineVariant = Color(0xFF283250),
    error = Color(0xFFFF6B6B), onError = Color(0xFF3B0000), errorContainer = Color(0xFF4A1414), onErrorContainer = Color(0xFFFFD4D4),
)
private val Light = lightColorScheme(
    primary = Color(0xFF8A6200), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE9B0), onPrimaryContainer = Color(0xFF2B1D00),
    secondary = Color(0xFF2F5BD0), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE6FF), onSecondaryContainer = Color(0xFF0A1F5C),
    tertiary = Color(0xFF117A4B), onTertiary = Color.White,
    background = Color(0xFFF7F5EF), onBackground = Color(0xFF1A1C22),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF1A1C22),
    surfaceVariant = Color(0xFFEDEAE0), onSurfaceVariant = Color(0xFF5A5F6E),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFAF8F2),
    surfaceContainer = Color(0xFFF3F0E7), surfaceContainerHigh = Color(0xFFEDE9DD), surfaceContainerHighest = Color(0xFFE7E2D4),
    outline = Color(0xFFB5B0A0), outlineVariant = Color(0xFFD9D4C4),
    error = Color(0xFFC62828), onError = Color.White, errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
)

private fun typo(): Typography {
    val d = Typography()
    fun TextStyle.v() = copy(fontFamily = Vazir)
    return Typography(
        displayLarge = d.displayLarge.v(), displayMedium = d.displayMedium.v(), displaySmall = d.displaySmall.v(),
        headlineLarge = d.headlineLarge.v(), headlineMedium = d.headlineMedium.v(), headlineSmall = d.headlineSmall.v(),
        titleLarge = d.titleLarge.v().copy(fontWeight = FontWeight.Bold), titleMedium = d.titleMedium.v().copy(fontWeight = FontWeight.Bold), titleSmall = d.titleSmall.v().copy(fontWeight = FontWeight.Bold),
        bodyLarge = d.bodyLarge.v(), bodyMedium = d.bodyMedium.v(), bodySmall = d.bodySmall.v(),
        labelLarge = d.labelLarge.v().copy(fontWeight = FontWeight.Bold), labelMedium = d.labelMedium.v(), labelSmall = d.labelSmall.v(),
    )
}

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp), extraLarge = RoundedCornerShape(30.dp),
)

/** mode: 0 = مطابق سیستم، 1 = روشن، 2 = تیره. */
@Composable
fun GposTheme(mode: Int, content: @Composable () -> Unit) {
    val dark = when (mode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val st = if (dark) StatusColors(Color(0xFF3DD68C), Color(0xFFFF6B6B), Color(0xFF6AA8FF), Color(0xFFB79CFF), Color(0xFF3DD68C), Color(0xFFFFB84D))
    else StatusColors(Color(0xFF1E8E4E), Color(0xFFD32F2F), Color(0xFF1F6FE0), Color(0xFF6E45C9), Color(0xFF1E8E4E), Color(0xFFB36B00))
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalStatus provides st) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = typo(), shapes = shapes, content = content)
    }
}
