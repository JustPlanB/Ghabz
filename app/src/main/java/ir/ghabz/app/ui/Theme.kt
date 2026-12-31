package ir.ghabz.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.*
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.*
import ir.ghabz.app.R
import ir.ghabz.app.core.*

/** رنگ‌های نمای ساختمان */
object Scene {
    val skyTop = Color(0xFFC6DDF7)
    val skyMid = Color(0xFFDDD6F3)
    val skyLow = Color(0xFFFBDDD0)
    val slab = Color(0xFFFFFFFF)
    val slabEdge = Color(0xFFD9DDEA)
    val wall = Color(0xFFF1EEF8)
    val wallAlt = Color(0xFFE6E9F6)
    val glassHi = Color(0xFFFBFAFE)
    val wood = Color(0xFFEBCFAF)
    val woodDark = Color(0xFFD9B790)
    val led = Color(0xFFFFF0C9)
    val leaf = Color(0xFFA9D6B4)
    val ground = Color(0xFFD3DDEF)
    val ink = Color(0xFF2E3550)
    val soft = Color(0xFF6A7189)
}

/** رنگ هر ردیف، مثل جدول شناسه‌ها: زمینه و نشان */
val IdKind.bg: Color
    get() = when (this) {
        IdKind.WATER -> Color(0xFFA6DCF4)
        IdKind.POWER -> Color(0xFFFBE59C)
        IdKind.GAS -> Color(0xFFF7B5A8)
        IdKind.POSTAL -> Color(0xFFBAC4F2)
        IdKind.PHONE -> Color(0xFFB5E3BF)
    }
val IdKind.ink: Color get() = if (this == IdKind.POSTAL) Color(0xFF6B4A0E) else Color(0xFF2E3550)

@Composable
fun IdKind.painter(): Painter = when (this) {
    IdKind.WATER -> painterResource(R.drawable.ic_water)
    IdKind.POWER -> painterResource(R.drawable.ic_power)
    IdKind.GAS -> painterResource(R.drawable.ic_gas)
    IdKind.POSTAL -> painterResource(R.drawable.ic_post)
    IdKind.PHONE -> rememberVectorPainter(Icons.Rounded.Call)
}

@Composable
fun KindTile(k: IdKind, size: Dp = 40.dp) = Box(Modifier.size(size).background(k.bg, RoundedCornerShape(size / 4)), Alignment.Center) {
    Icon(k.painter(), null, Modifier.size(size * .72f), tint = k.ink)
}

private val light = lightColorScheme(
    primary = Color(0xFF5766AC), onPrimary = Color.White, primaryContainer = Color(0xFFE1E5F8), onPrimaryContainer = Color(0xFF2E3550),
    secondary = Color(0xFF55618C), secondaryContainer = Color(0xFFDDE2F7), onSecondaryContainer = Color(0xFF23293A),
    background = Color(0xFFF7F6FB), onBackground = Color(0xFF2E3550), surface = Color(0xFFF7F6FB), onSurface = Color(0xFF2E3550),
    surfaceVariant = Color(0xFFE4E7F1), onSurfaceVariant = Color(0xFF565E70), surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
    surfaceContainer = Color.White, surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFE9ECF4),
    outline = Color(0xFF8A91A3), outlineVariant = Color(0xFFD5DAE5), error = Color(0xFFB84A44),
)
private val dark = darkColorScheme(
    primary = Color(0xFFBAC4F2), onPrimary = Color(0xFF262D4A), primaryContainer = Color(0xFF33456F), onPrimaryContainer = Color(0xFFDCE3F3),
    secondary = Color(0xFFB9C0DA), secondaryContainer = Color(0xFF343C54), onSecondaryContainer = Color(0xFFE4E7F1),
    background = Color(0xFF131826), onBackground = Color(0xFFE6E9F2), surface = Color(0xFF131826), onSurface = Color(0xFFE6E9F2),
    surfaceVariant = Color(0xFF2A3147), onSurfaceVariant = Color(0xFFABB3C7), surfaceContainerLowest = Color(0xFF1C2234), surfaceContainerLow = Color(0xFF1C2234),
    surfaceContainer = Color(0xFF1C2234), surfaceContainerHigh = Color(0xFF232A3E), surfaceContainerHighest = Color(0xFF2A3147),
    outline = Color(0xFF7D869C), outlineVariant = Color(0xFF343C54), error = Color(0xFFF7B5A8),
)

val Vazir = FontFamily(
    Font(R.font.vazir_regular, FontWeight.Normal), Font(R.font.vazir_medium, FontWeight.Medium), Font(R.font.vazir_bold, FontWeight.Bold),
)

private fun type(): Typography {
    fun TextStyle.v(w: FontWeight? = null) = copy(fontFamily = Vazir, fontWeight = w ?: fontWeight, letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified, textDirection = TextDirection.ContentOrRtl)
    val b = Typography()
    return Typography(
        headlineSmall = b.headlineSmall.v(FontWeight.Bold), titleLarge = b.titleLarge.v(FontWeight.Bold), titleMedium = b.titleMedium.v(FontWeight.Bold),
        titleSmall = b.titleSmall.v(FontWeight.Medium), bodyLarge = b.bodyLarge.v(), bodyMedium = b.bodyMedium.v(), bodySmall = b.bodySmall.v(),
        labelLarge = b.labelLarge.v(FontWeight.Medium), labelMedium = b.labelMedium.v(FontWeight.Medium), labelSmall = b.labelSmall.v(FontWeight.Medium),
        headlineMedium = b.headlineMedium.v(FontWeight.Bold), headlineLarge = b.headlineLarge.v(FontWeight.Bold),
    )
}

@Composable
fun GhabzTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(if (darkTheme) dark else light, typography = remember { type() }, content = content)
    }
}

@Composable
fun statusColor(s: Status): Color {
    val isDark = MaterialTheme.colorScheme.background.red < .5f
    return when (s) {
        Status.PAID -> if (isDark) Color(0xFFB5E3BF) else Color(0xFF3A7A53)
        Status.DUE -> if (isDark) Color(0xFFFBE59C) else Color(0xFF8D611A)
        Status.OVERDUE -> MaterialTheme.colorScheme.error
        Status.CARRIED -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}
