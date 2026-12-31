package ir.ghabz.app.ui

import android.content.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import ir.ghabz.app.core.*

/** کارهایی که صفحه‌ها از برنامه می‌خواهند */
class Nav(
    val go: (String) -> Unit,
    val back: () -> Unit,
    val update: ((AppState) -> AppState) -> Unit,
    val message: (String) -> Unit,
    val askSms: () -> Unit = {},
    val rescan: (Boolean) -> Unit = {},
    /** بررسی نسخهٔ تازه؛ اگر بود تابع داده‌شده صدا زده می‌شود */
    val checkUpdate: (() -> Unit) -> Unit = {},
    val downloadUpdate: () -> Unit = {},
    val installUpdate: () -> Unit = {},
    /** تغییری که به یک ساختمان محدود نیست: جابه‌جایی، ساختن، حذف، بازگردانی */
    val world: ((World) -> World) -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(title: String, nav: Nav, actions: @Composable RowScope.() -> Unit = {}, bottom: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1) },
                navigationIcon = { IconButton(nav.back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "بازگشت") } },
                actions = actions,
            )
        },
        bottomBar = bottom,
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
        )
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val border = androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant)
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    val inner: @Composable ColumnScope.() -> Unit = { Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content) }
    if (onClick != null) Card(onClick, modifier.fillMaxWidth(), shape = shape, colors = colors, border = border, content = inner)
    else Card(modifier.fillMaxWidth(), shape = shape, colors = colors, border = border, content = inner)
}

@Composable
fun Section(t: String) = Text(t, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))

@Composable
fun Hint(t: String) = Text(t, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun StatusText(s: Status) = Text(s.fa, style = MaterialTheme.typography.labelMedium, color = statusColor(s))

@Composable
fun KeyValue(k: String, v: String) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(k, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(v, style = MaterialTheme.typography.bodyMedium)
}

fun copy(c: Context, label: String, text: String) =
    c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, text))

@Composable
fun CopyRow(label: String, value: String, nav: Nav, modifier: Modifier = Modifier) {
    val c = LocalContext.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Hint(label)
            Text(value, style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Ltr))
        }
        IconButton({ copy(c, label, value); nav.message("$label کپی شد") }) { Icon(Icons.Rounded.ContentCopy, "کپی $label") }
    }
}

@Composable
fun Field(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, number: Boolean = false,
    suffix: String? = null, error: String? = null, help: String? = null, icon: (@Composable () -> Unit)? = null,
) = OutlinedTextField(
    value, onChange, modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true, isError = error != null,
    leadingIcon = icon, suffix = suffix?.let { { Text(it) } }, supportingText = (error ?: help)?.let { { Text(it) } },
    keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else KeyboardType.Text),
    shape = RoundedCornerShape(12.dp),
)

/** ورودی مبلغ؛ مقدار به ریال رد و بدل می‌شود و نمایش با واحد انتخابی کاربر است */
@Composable
fun MoneyField(rial: Long?, onChange: (Long?) -> Unit, label: String, toman: Boolean, error: String? = null, help: String? = null) {
    val k = if (toman) 10 else 1
    Field(
        rial?.let { Fa.num(it / k) } ?: "",
        { t -> onChange(Fa.normalize(t).filter(Char::isDigit).take(12).toLongOrNull()?.times(k)) },
        label, number = true, suffix = if (toman) "تومان" else "ریال", error = error, help = help,
    )
}

@Composable
fun Confirm(title: String, text: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) = AlertDialog(
    onDismiss, title = { Text(title) }, text = { Text(text) },
    confirmButton = { TextButton({ onDismiss(); onConfirm() }) { Text(action, color = MaterialTheme.colorScheme.error) } },
    dismissButton = { TextButton(onDismiss) { Text("انصراف") } },
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Choice(items: List<T>, selected: T?, label: (T) -> String, onSelect: (T) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { FilterChip(it == selected, { onSelect(it) }, { Text(label(it)) }) }
    }

@Composable
fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
) { Text(title, Modifier.weight(1f)); Switch(checked, onChange) }
