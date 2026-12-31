package ir.ghabz.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val ButtonBlue = Color(0xFF52B2EF)
val ProgressGreen = Color(0xFFC1E448)
private val shape = RoundedCornerShape(12.dp)

/** دکمهٔ اصلی و فرعی کل برنامه؛ در این بسته جای دکمه‌های Material را می‌گیرند */
@Composable
fun Button(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) =
    androidx.compose.material3.Button(onClick, modifier, enabled, shape, ButtonDefaults.buttonColors(ButtonBlue, Color.White), content = content)

@Composable
fun OutlinedButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) =
    androidx.compose.material3.OutlinedButton(
        onClick, modifier, enabled, shape, ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        border = BorderStroke(2.dp, if (enabled) ButtonBlue else MaterialTheme.colorScheme.outlineVariant), content = content,
    )
