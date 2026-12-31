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

/** تم شب روشن است؟ (انتخاب کاربر، نه فقط حالت گوشی) */
val LocalDark = staticCompositionLocalOf { false }

/** خط‌کشی بین واحدها: روز نزدیک به مشکی، شب طوسی */
@Composable
fun gridColor() = if (LocalDark.current) Color(0xFF8B8E96) else Color(0xFF33363D)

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
    primary = Color(0xFF1B76B3), onPrimary = Color.White, primaryContainer = Color(0xFFD8EEFB), onPrimaryContainer = Color(0xFF26304D),
    secondary = Color(0xFF5D6781), secondaryContainer = Color(0xFFD8EEFB), onSecondaryContainer = Color(0xFF26304D),
    background = Color(0xFFEEF1F8), onBackground = Color(0xFF26304D), surface = Color(0xFFEEF1F8), onSurface = Color(0xFF26304D),
    surfaceVariant = Color(0xFFE2E7F2), onSurfaceVariant = Color(0xFF5D6781), surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
    surfaceContainer = Color.White, surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFE2E7F2),
    outline = Color(0xFF8A93A9), outlineVariant = Color(0xFFD3D9E8), error = Color(0xFFA8332D),
)
private val dark = darkColorScheme(
    primary = Color(0xFF52B2EF), onPrimary = Color(0xFF0E1A28), primaryContainer = Color(0xFF23415A), onPrimaryContainer = Color(0xFFE9ECF6),
    secondary = Color(0xFFA3ACC4), secondaryContainer = Color(0xFF23415A), onSecondaryContainer = Color(0xFFE9ECF6),
    background = Color(0xFF141926), onBackground = Color(0xFFE9ECF6), surface = Color(0xFF141926), onSurface = Color(0xFFE9ECF6),
    surfaceVariant = Color(0xFF2A3247), onSurfaceVariant = Color(0xFFA3ACC4), surfaceContainerLowest = Color(0xFF1D2435), surfaceContainerLow = Color(0xFF1D2435),
    surfaceContainer = Color(0xFF1D2435), surfaceContainerHigh = Color(0xFF232B3F), surfaceContainerHighest = Color(0xFF2A3247),
    outline = Color(0xFF77819A), outlineVariant = Color(0xFF38415A), error = Color(0xFFF7A59B),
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
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalDark provides darkTheme) {
        MaterialTheme(if (darkTheme) dark else light, typography = remember { type() }, content = content)
    }
}

@Composable
fun statusColor(s: Status): Color {
    val isDark = LocalDark.current
    return when (s) {
        Status.PAID -> if (isDark) Color(0xFFB5E3BF) else Color(0xFF3A7A53)
        Status.DUE -> if (isDark) Color(0xFFFBE59C) else Color(0xFF8D611A)
        Status.OVERDUE -> MaterialTheme.colorScheme.error
        Status.CARRIED -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}
