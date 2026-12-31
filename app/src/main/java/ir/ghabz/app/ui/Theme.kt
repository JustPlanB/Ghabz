package ir.ghabz.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import ir.ghabz.app.R
import ir.ghabz.app.core.*

/** رنگ‌های نمای ساختمان: چراغ روشن یعنی قبضی منتظر است */
object Scene {
    val skyTop = Color(0xFF1F2D50)
    val skyMid = Color(0xFF55618C)
    val skyLow = Color(0xFFD9A28C)
    val stone = Color(0xFFE9E4DA)
    val slab = Color(0xFFC9C1B2)
    val plinth = Color(0xFFD3CABA)
    val stair = Color(0xFFDAD3C5)
    val ink = Color(0xFF23293A)
    val inkSoft = Color(0xFF5B5F6B)
    val ground = Color(0xFF39405A)
    val glass = Color(0xFF9DBBD1)
    val lit = Color(0xFFFFC24B)
    val alarm = Color(0xFFD93A2E)
    val shutter = Color(0xFFB9B2A5)
}

private val light = lightColorScheme(
    primary = Color(0xFF24365E), onPrimary = Color.White, primaryContainer = Color(0xFFDCE3F3), onPrimaryContainer = Color(0xFF16233F),
    secondary = Color(0xFF55618C), secondaryContainer = Color(0xFFE4E7F1), onSecondaryContainer = Color(0xFF23293A),
    background = Color(0xFFF3F4F8), onBackground = Color(0xFF1B2233), surface = Color(0xFFF3F4F8), onSurface = Color(0xFF1B2233),
    surfaceVariant = Color(0xFFE4E7F1), onSurfaceVariant = Color(0xFF565E70), surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
    surfaceContainer = Color.White, surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFE9ECF4),
    outline = Color(0xFF8A91A3), outlineVariant = Color(0xFFD5DAE5), error = Color(0xFFC22F24),
)
private val dark = darkColorScheme(
    primary = Color(0xFFB4C4EC), onPrimary = Color(0xFF16233F), primaryContainer = Color(0xFF33456F), onPrimaryContainer = Color(0xFFDCE3F3),
    secondary = Color(0xFFB9C0DA), secondaryContainer = Color(0xFF343C54), onSecondaryContainer = Color(0xFFE4E7F1),
    background = Color(0xFF131826), onBackground = Color(0xFFE6E9F2), surface = Color(0xFF131826), onSurface = Color(0xFFE6E9F2),
    surfaceVariant = Color(0xFF2A3147), onSurfaceVariant = Color(0xFFABB3C7), surfaceContainerLowest = Color(0xFF1C2234), surfaceContainerLow = Color(0xFF1C2234),
    surfaceContainer = Color(0xFF1C2234), surfaceContainerHigh = Color(0xFF232A3E), surfaceContainerHighest = Color(0xFF2A3147),
    outline = Color(0xFF7D869C), outlineVariant = Color(0xFF343C54), error = Color(0xFFFF8A7D),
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

val BillType.icon: ImageVector
    get() = when (this) {
        BillType.WATER -> Icons.Rounded.WaterDrop
        BillType.POWER -> Icons.Rounded.Bolt
        BillType.GAS -> Icons.Rounded.LocalFireDepartment
        BillType.PHONE -> Icons.Rounded.Call
    }

@Composable
fun statusColor(s: Status): Color {
    val isDark = MaterialTheme.colorScheme.background.red < .5f
    return when (s) {
        Status.PAID -> if (isDark) Color(0xFF7FD1A3) else Color(0xFF1E7A4B)
        Status.DUE -> if (isDark) Color(0xFFFFC24B) else Color(0xFF8A5B00)
        Status.OVERDUE -> MaterialTheme.colorScheme.error
        Status.CARRIED -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}
