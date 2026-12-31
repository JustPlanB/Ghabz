package ir.ghabz.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import ir.ghabz.app.core.*

private val R = 14.dp

/** edit خالی یعنی ساختمان تازه */
class BuildingForm(val edit: BuildingInfo?)

@Composable
fun BuildingBar(name: String, open: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = if (open) RoundedCornerShape(topStart = R, topEnd = R) else RoundedCornerShape(R)
    Row(
        modifier.height(46.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerLow).border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(onClickLabel = if (open) "بستن" else "انتخاب ساختمان", role = Role.DropdownList, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Icon(if (open) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, null)
    }
}

/** منو هم‌عرض باکس نام و چسبیده به زیر آن؛ خود باکس هم رویش دوباره واضح کشیده می‌شود */
@Composable
fun BuildingMenu(list: List<BuildingInfo>, name: String, at: Rect, origin: Offset, close: () -> Unit, pick: (String) -> Unit, add: () -> Unit, edit: (BuildingInfo) -> Unit) {
    BackHandler(onBack = close)
    val quiet = remember { MutableInteractionSource() }
    val d = LocalDensity.current
    Box(Modifier.fillMaxSize().background(Color(0xFF0A0E1A).copy(alpha = .22f)).clickable(quiet, null, onClick = close))
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            with(d) {
                val top = (at.top - origin.y).toDp()
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Column(Modifier.absoluteOffset((at.left - origin.x).toDp(), top).align(AbsoluteAlignment.TopLeft).width(at.width.toDp()).heightIn(max = this@BoxWithConstraints.maxHeight - top - 12.dp)) {
                        BuildingBar(name, true, Modifier.fillMaxWidth(), close)
                        val shape = RoundedCornerShape(bottomStart = R, bottomEnd = R)
                        Column(Modifier.fillMaxWidth().shadow(12.dp, shape).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerLow).border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, shape)) {
                            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) { list.forEach { Entry(it, { pick(it.id) }) { edit(it) } } }
                            HorizontalDivider()
                            Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = add).padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(Icons.Rounded.Add, null, Modifier.size(26.dp).background(ButtonBlue, RoundedCornerShape(8.dp)).padding(3.dp), tint = Color.White)
                                Text("ساختمان تازه", style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Entry(b: BuildingInfo, pick: () -> Unit, edit: () -> Unit) = Row(
    Modifier.fillMaxWidth().background(if (b.current) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent).clickable(role = Role.RadioButton, onClick = pick)
        .semantics { selected = b.current }.padding(start = 14.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Box(Modifier.size(26.dp), Alignment.Center) { if (b.current) Icon(Icons.Rounded.Check, null, tint = ButtonBlue) }
    Column(Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(b.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (b.overdue) Box(Modifier.size(9.dp).background(Color(0xFFDC635C), RoundedCornerShape(50)).semantics { contentDescription = "قبض گذشته از مهلت دارد" })
        }
        Hint("${Fa.digits("${b.floors}")} طبقه، ${Fa.digits("${b.units}")} واحد")
    }
    IconButton(edit) { Icon(Icons.Outlined.Edit, "ویرایش ${b.name}", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
fun BuildingDialog(edit: BuildingInfo?, canRemove: Boolean, nav: Nav, close: () -> Unit) = Dialog(close) { BuildingBox(edit, canRemove, nav, close) }

@Composable
fun BuildingBox(edit: BuildingInfo?, canRemove: Boolean, nav: Nav, close: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(edit?.name ?: "") }
    var floors by rememberSaveable { mutableIntStateOf(3) }
    var per by rememberSaveable { mutableIntStateOf(2) }
    var removing by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(if (edit == null) "ساختمان تازه" else "ویرایش ساختمان", style = MaterialTheme.typography.titleLarge)
            Field(name, { name = it.take(40) }, "نام ساختمان")
            if (edit == null) {
                Stepper("تعداد طبقه", floors, 1..30) { floors = it }
                Stepper("واحد در هر طبقه", per, 1..MAX_PER_FLOOR) { per = it }
                Hint("بعداً هم می‌توانید طبقه و واحد را کم و زیاد کنید.")
            } else {
                Hint("برای کم و زیاد کردن طبقه‌ها، این ساختمان را باز کنید و از منو «ویرایش واحدها» را بزنید.")
                if (canRemove) TextButton({ removing = true }) { Text("حذف این ساختمان", color = MaterialTheme.colorScheme.error) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button({
                    if (edit == null) nav.world { it.add(name, floors, per) }
                    else if (name.isNotBlank()) nav.world { w -> w.edit(edit.id) { it.copy(settings = it.settings.copy(buildingName = name.trim())) } }
                    close()
                }, Modifier.weight(1f)) { Text(if (edit == null) "ساختن" else "ذخیره") }
                OutlinedButton(close, Modifier.weight(1f)) { Text("بستن") }
            }
        }
    }
    if (removing && edit != null) Confirm("حذف ${edit.name}", "همهٔ واحدها، شناسه‌ها و قبض‌های این ساختمان پاک می‌شوند و برگشت ندارد.", "حذف", { removing = false }) { close(); nav.world { it.remove(edit.id) } }
}

@Composable
private fun Stepper(title: String, value: Int, range: IntRange, set: (Int) -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    val colors = IconButtonDefaults.filledIconButtonColors(ButtonBlue, Color.White)
    Text(title, Modifier.weight(1f))
    FilledIconButton({ set(value + 1) }, enabled = value < range.last, shape = RoundedCornerShape(12.dp), colors = colors) { Icon(Icons.Rounded.Add, "زیاد کردن $title") }
    Text(Fa.digits("$value"), Modifier.width(44.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
    FilledIconButton({ set(value - 1) }, enabled = value > range.first, shape = RoundedCornerShape(12.dp), colors = colors) { Icon(Icons.Rounded.Remove, "کم کردن $title") }
}
