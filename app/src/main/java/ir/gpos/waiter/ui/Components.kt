@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package ir.gpos.waiter.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage

private val avatarColors = listOf(0xFF8A6D1D, 0xFF3B5A8C, 0xFF2F6B4F, 0xFF7A3F4D, 0xFF5A4A8C, 0xFF2F6F7A, 0xFF8C5A2F, 0xFF4A5568)
fun colorFor(name: String): Color {
    var h = 0L
    for (ch in name) h = (h * 31 + ch.code) and 0xFFFFFFFFL
    return Color(avatarColors[(h % avatarColors.size).toInt()])
}

/** تصویر کالا؛ اگر عکس نبود/نیامد، نشان رنگی با حرف اول. */
@Composable
fun ProductImage(url: String?, name: String, modifier: Modifier = Modifier, emoji: String? = null) {
    val fallback: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize().background(colorFor(name).copy(alpha = 0.85f)), contentAlignment = Alignment.Center) {
            Text(emoji ?: name.trim().take(1), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        }
    }
    if (url == null) { Box(modifier) { fallback() }; return }
    SubcomposeAsyncImage(
        model = url, contentDescription = name, modifier = modifier, contentScale = ContentScale.Crop,
        loading = { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant)) },
        error = { fallback() },
    )
}

@Composable
fun StatusPill(text: String, color: Color, modifier: Modifier = Modifier) {
    Surface(modifier, shape = RoundedCornerShape(50), color = color.copy(alpha = 0.16f), contentColor = color) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 3.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
fun QtyStepper(qty: Int, onMinus: () -> Unit, onPlus: () -> Unit, modifier: Modifier = Modifier, compact: Boolean = false) {
    val sz = if (compact) 34.dp else 42.dp
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        FilledTonalIconButton(onClick = onPlus, Modifier.size(sz)) { Icon(Icons.Rounded.Add, "افزودن") }
        Text(fa(qty), Modifier.widthIn(min = 30.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = if (compact) 15.sp else 17.sp)
        FilledTonalIconButton(onClick = onMinus, Modifier.size(sz)) { Icon(if (qty <= 1) Icons.Rounded.DeleteOutline else Icons.Rounded.Remove, "کم کردن") }
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, hint: String = "", modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(84.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (hint.isNotEmpty()) { Spacer(Modifier.height(6.dp)); Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, fontSize = 13.sp) }
    }
}

@Composable
fun OfflineBanner(visible: Boolean) {
    if (!visible) return
    Surface(color = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.WifiOff, null, Modifier.size(18.dp))
            Text("ارتباط با سرور قطع است — در حال تلاش مجدد…", fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(horizontal = 4.dp, vertical = 6.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun InfoRow(icon: ImageVector, text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, Modifier.size(18.dp), tint = color)
        Text(text, color = color, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** کارت پایه‌ی یکدست برنامه. */
@Composable
fun AppCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, border: Color? = null, container: Color = MaterialTheme.colorScheme.surfaceContainer, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val bs = if (border != null) BorderStroke(1.5.dp, border) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    if (onClick != null) Card(onClick = onClick, modifier = modifier, shape = shape, colors = CardDefaults.cardColors(containerColor = container), border = bs) { Column(Modifier.padding(14.dp), content = content) }
    else Card(modifier = modifier, shape = shape, colors = CardDefaults.cardColors(containerColor = container), border = bs) { Column(Modifier.padding(14.dp), content = content) }
}

@Composable
fun PinDots(length: Int, max: Int = 6, error: Boolean = false) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        val n = maxOf(max, length)
        for (i in 0 until n) {
            val filled = i < length
            val c by animateColorAsState(
                if (error) MaterialTheme.colorScheme.error else if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                label = "pin",
            )
            Box(Modifier.size(if (filled) 16.dp else 14.dp).clip(CircleShape).then(
                if (filled || error) Modifier.background(c) else Modifier.border(2.dp, c, CircleShape)))
        }
    }
}

@Composable
fun PinPad(onDigit: (Char) -> Unit, onBackspace: () -> Unit, onSubmit: () -> Unit, enabled: Boolean, keySize: Dp = 78.dp) {
    val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "⌫", "0", "✓")
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        for (r in 0 until 4) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            for (c in 0 until 3) {
                val k = keys[r * 3 + c]
                val container = when (k) { "✓" -> MaterialTheme.colorScheme.primary; "⌫" -> MaterialTheme.colorScheme.surfaceContainerHigh; else -> MaterialTheme.colorScheme.surfaceContainerHighest }
                val content = if (k == "✓") MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                Surface(
                    modifier = Modifier.size(keySize).clip(CircleShape).clickable(enabled = enabled) {
                        when (k) { "⌫" -> onBackspace(); "✓" -> onSubmit(); else -> onDigit(k[0]) }
                    },
                    shape = CircleShape, color = container, contentColor = content,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        when (k) {
                            "⌫" -> Icon(Icons.Rounded.Backspace, "حذف", Modifier.size(26.dp))
                            "✓" -> Icon(Icons.Rounded.Check, "ورود", Modifier.size(30.dp))
                            else -> Text(faDigits(k), fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
