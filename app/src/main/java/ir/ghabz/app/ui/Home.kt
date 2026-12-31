package ir.ghabz.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import ir.ghabz.app.BuildConfig
import ir.ghabz.app.core.*
import ir.ghabz.app.out.Report
import ir.ghabz.app.out.UpdateState
import kotlinx.coroutines.launch
import java.time.LocalDate

const val MAX_PER_FLOOR = 4
private val LINE = 3.dp
private val boxShape = RoundedCornerShape(18.dp)
private val dueColor = Color(0xFFEE9A4D)
private val lateColor = Color(0xFFDC635C)

@Composable
fun Home(s: AppState, nav: Nav, smsGranted: Boolean, today: LocalDate, up: UpdateState = UpdateState(), menuOpen: Boolean = false, updateOpen: Boolean = false) {
    val c = LocalContext.current
    val drawer = rememberDrawerState(if (menuOpen) DrawerValue.Open else DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var showUpdate by remember { mutableStateOf(updateOpen) }
    fun close() { scope.launch { drawer.close() } }
    BackHandler(drawer.isOpen) { close() }

    // صفحه راست‌چین است، پس منو از راست باز می‌شود؛ با دکمه یا کشیدن به چپ
    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            Menu(s, up, { r -> close(); nav.go(r) }, {
                close(); runCatching { Report.share(c, Report.write(c, s, null, today)) }.onFailure { nav.message("ساخت PDF انجام نشد") }
            }, { close(); if (up.release != null) showUpdate = true else nav.checkUpdate { showUpdate = true } })
        },
    ) {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState()).systemBarsPadding().padding(horizontal = 14.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                val dot = s.inbox.isNotEmpty() || up.release != null
                IconButton({ scope.launch { drawer.open() } }) {
                    Box {
                        Icon(Icons.Rounded.Menu, if (dot) "منو، مورد تازه دارد" else "منو", Modifier.size(28.dp))
                        if (dot) Box(Modifier.align(Alignment.TopEnd).offset(3.dp, (-1).dp).size(10.dp).background(lateColor, RoundedCornerShape(50)))
                    }
                }
                Text(s.settings.buildingName, Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!smsGranted) Notice {
                Text("برای ثبت خودکار قبض‌ها، اجازهٔ خواندن پیامک لازم است. پیامک‌ها از گوشی بیرون نمی‌روند.", style = MaterialTheme.typography.bodyMedium)
                Button(nav.askSms) { Text("اجازه می‌دهم") }
            }
            if (s.allUnits.all { it.ids.isEmpty() }) Notice {
                Text("ورود همهٔ شناسه‌ها با عکس", style = MaterialTheme.typography.titleSmall)
                Hint("از فهرست شناسه‌ها عکس بگیرید تا هر عدد سر جای خودش برود.")
                Button({ nav.go("scan:") }) { Text("اسکن شناسه‌ها") }
            }
            val line = gridColor()
            Column(Modifier.fillMaxWidth().clip(boxShape).background(MaterialTheme.colorScheme.surfaceContainerLow).border(LINE, line, boxShape).padding(LINE)) {
                s.floors.forEachIndexed { i, f ->
                    if (i > 0) Box(Modifier.fillMaxWidth().height(LINE).background(line))
                    Floor(s, f, today, line) { nav.go("unit:$it") }
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().clip(boxShape).background(MaterialTheme.colorScheme.surfaceContainerLow).border(LINE, line, boxShape).padding(LINE)) {
                Cell(s, s.common, 1, today, Modifier.fillMaxWidth()) { nav.go("unit:$COMMON_ID") }
            }
            Legend()
        }
    }
    if (showUpdate && up.release != null) UpdateBox(up, nav) { showUpdate = false }
}

@Composable
private fun Notice(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(boxShape).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp), content = content,
)

@Composable
private fun Menu(s: AppState, up: UpdateState, go: (String) -> Unit, pdf: () -> Unit, update: () -> Unit) = ModalDrawerSheet(
    Modifier.width(292.dp), drawerShape = RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp),
    drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow, drawerTonalElevation = 0.dp, windowInsets = WindowInsets(0),
) {
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Column(Modifier.padding(20.dp)) {
            Text(s.settings.buildingName, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Hint("${Fa.digits("${s.units.size}")} واحد و مشاع")
        }
        HorizontalDivider(Modifier.padding(bottom = 8.dp))
        Item(Icons.Outlined.DocumentScanner, "اسکن شناسه‌ها", { go("scan:") })
        Item(Icons.Outlined.Edit, "ویرایش واحدها", { go("units") })
        Item(Icons.Outlined.Sms, "پیامک‌های بررسی‌نشده", { go("inbox") }) {
            if (s.inbox.isNotEmpty()) { Spacer(Modifier.weight(1f)); Badge(containerColor = lateColor, contentColor = Color.White) { Text(Fa.digits("${s.inbox.size}"), Modifier.padding(horizontal = 3.dp)) } }
        }
        Item(Icons.Outlined.Payments, "شارژ ماهانه", { go("charges") })
        Item(Icons.Outlined.PictureAsPdf, "گزارش PDF", pdf)
        Item(Icons.Outlined.SaveAlt, "پشتیبان و بازگردانی", { go("backup") })
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Item(Icons.Outlined.Tune, "تنظیمات", { go("settings") })
        Item(Icons.Outlined.Sync, "بروزرسانی", update) {
            if (up.release != null) Box(Modifier.size(11.dp).background(lateColor, RoundedCornerShape(50)).semantics { contentDescription = "نسخهٔ تازه آماده است" })
            Spacer(Modifier.weight(1f))
            Hint("نسخهٔ ${up.release?.version ?: BuildConfig.VERSION_NAME}")
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun Item(icon: ImageVector, title: String, onClick: () -> Unit, extra: @Composable RowScope.() -> Unit = {}) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Icon(icon, null, tint = ButtonBlue)
    Text(title, style = MaterialTheme.typography.titleSmall)
    extra()
}

@Composable
private fun Floor(s: AppState, floor: Int, today: LocalDate, line: Color, open: (String) -> Unit) {
    val (right, left) = s.floorSides(floor)
    val units = right + left
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        units.forEachIndexed { i, u ->
            if (i > 0) Box(Modifier.width(LINE).fillMaxHeight().background(line))
            Cell(s, u, units.size, today, Modifier.weight(1f).fillMaxHeight()) { open(u.id) }
        }
        if (units.size == 1) { Box(Modifier.width(LINE).fillMaxHeight().background(line)); Spacer(Modifier.weight(1f)) }
    }
}

private fun paneStatus(s: AppState, u: AptUnit, t: BillType, today: LocalDate): Status? =
    Engine.current(s, u.id, t)?.let { Engine.status(s, it, today) }

/** یک واحد: نام و پنج نشان؛ مبلغ فقط در صفحهٔ خود واحد نوشته می‌شود */
@Composable
private fun Cell(s: AppState, u: AptUnit, perFloor: Int, today: LocalDate, modifier: Modifier, open: () -> Unit) {
    val tight = perFloor > 2
    val label = u.name + BillType.entries.joinToString("") { t -> paneStatus(s, u, t, today)?.takeIf { it != Status.PAID }?.let { "، ${t.fa} ${it.fa}" } ?: "" }
    Column(
        modifier.clickable(onClick = open).clearAndSetSemantics { contentDescription = label; role = Role.Button }
            .padding(horizontal = if (tight) 5.dp else 11.dp).padding(top = 9.dp, bottom = 13.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Text(u.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = if (tight) 2 else 1, overflow = TextOverflow.Ellipsis)
        IdKind.entries.chunked(if (tight) 2 else 5).forEach { r ->
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                r.forEach { Pane(it, u, it.bill?.let { t -> paneStatus(s, u, t, today) }, Modifier.weight(1f), if (tight) 28.dp else 35.dp) }
                if (tight && r.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** همان رنگ و نشان جدول شناسه‌ها؛ کم‌رنگ یعنی هنوز شناسه ندارد، دورخط و علامت یعنی پرداخت‌نشده */
@Composable
private fun Pane(kind: IdKind, unit: AptUnit, status: Status?, modifier: Modifier, height: Dp) {
    val dark = LocalDark.current
    val box = MaterialTheme.colorScheme.surfaceContainerLow
    val on = status != null || unit.code(kind) != null
    val shape = RoundedCornerShape(7.dp)
    val alert = when (status) { Status.OVERDUE -> lateColor; Status.DUE -> dueColor; else -> null }
    Box(modifier.height(height)) {
        Box(
            Modifier.fillMaxSize().background(if (on) kind.bg else kind.bg.copy(alpha = if (dark) .13f else .28f).compositeOver(box), shape)
                .then(if (alert != null) Modifier.border(2.5.dp, alert, shape) else Modifier), Alignment.Center,
        ) { Icon(kind.painter(), null, Modifier.fillMaxSize().padding(5.dp), tint = if (on) kind.ink else if (dark) kind.bg.copy(alpha = .55f) else kind.ink.copy(alpha = .33f)) }
        if (alert != null) Box(Modifier.align(Alignment.TopEnd).offset(4.dp, (-6).dp).size(16.dp).background(alert, RoundedCornerShape(50)).border(1.5.dp, box, RoundedCornerShape(50)), Alignment.Center) {
            Canvas(Modifier.size(8.dp)) { drawLine(Color.White, Offset(size.width / 2, size.height * .08f), Offset(size.width / 2, size.height * .58f), 1.7.dp.toPx()); drawCircle(Color.White, 1.dp.toPx(), Offset(size.width / 2, size.height * .9f)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend() = FlowRow(Modifier.padding(horizontal = 6.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    listOf(dueColor to "پرداخت‌نشده", lateColor to "گذشته از مهلت", null to "کم‌رنگ: شناسه ثبت نشده").forEach { (c, t) ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (c != null) Box(Modifier.size(10.dp).background(c, RoundedCornerShape(50)))
            Hint(t)
        }
    }
}

private fun mb(bytes: Long) = Fa.digits("%.1f".format(java.util.Locale.US, bytes / 1_000_000.0)).replace('.', '٫')

@Composable
private fun UpdateBox(up: UpdateState, nav: Nav, close: () -> Unit) = Dialog(close) {
    val r = up.release ?: return@Dialog
    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                Text("نسخهٔ ${r.version} آماده است", style = MaterialTheme.typography.titleLarge)
                Hint("نسخهٔ فعلی شما ${BuildConfig.VERSION_NAME} است. حجم: ${mb(r.size)} مگابایت")
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                r.notes.forEach { n ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.padding(top = 9.dp).size(7.dp).background(ButtonBlue, RoundedCornerShape(2.dp))); Text(n, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (up.done != null) {
                Pipe(up.percent)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("٪" + Fa.digits("${up.percent}"), style = MaterialTheme.typography.titleMedium)
                    Hint(if (up.ready) "دانلود کامل شد" else "${mb(up.done)} از ${mb(r.size)} مگابایت")
                }
            }
            if (up.failed) Text("دانلود کامل نشد. اینترنت را بررسی کنید و دوباره دانلود را بزنید.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (up.ready) Button(nav.installUpdate, Modifier.weight(1f)) { Text("نصب") }
                else if (up.done == null) Button(nav.downloadUpdate, Modifier.weight(1f)) { Text("دانلود") }
                OutlinedButton(close, Modifier.weight(1f)) { Text("بستن") }
            }
        }
    }
}

/** نوار لوله‌ای؛ همیشه از چپ به راست پر می‌شود */
@Composable
private fun Pipe(percent: Int) = CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    val round = RoundedCornerShape(50)
    val line = MaterialTheme.colorScheme.outlineVariant
    Box(
        Modifier.fillMaxWidth().height(30.dp).clip(round).background(Brush.verticalGradient(0f to line, .45f to MaterialTheme.colorScheme.background)).border(1.5.dp, line, round).padding(4.dp)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(percent.toFloat(), 0f..100f) },
    ) {
        if (percent > 0) Box(Modifier.fillMaxHeight().widthIn(min = 22.dp).fillMaxWidth(percent / 100f).clip(round).background(ProgressGreen)
            .background(Brush.verticalGradient(0f to Color.White.copy(alpha = .55f), .42f to Color.White.copy(alpha = .08f), 1f to Color.Black.copy(alpha = .08f))))
    }
}

/** کم و زیاد کردن واحدها و طبقه‌ها */
@Composable
fun UnitsScreen(s: AppState, nav: Nav) {
    var removing by remember { mutableStateOf<AptUnit?>(null) }
    Page("ویرایش واحدها", nav) {
        s.floors.forEach { f ->
            val units = s.floorSides(f).let { it.first + it.second }
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("طبقهٔ ${Fa.digits("$f")}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    if (units.size < MAX_PER_FLOOR) FilledIconButton({ nav.update { Engine.addUnit(it, f) } }, shape = RoundedCornerShape(12.dp), colors = IconButtonDefaults.filledIconButtonColors(ButtonBlue, Color.White)) {
                        Icon(Icons.Outlined.Add, "افزودن واحد به طبقهٔ $f")
                    }
                }
                units.forEach { u ->
                    Row(Modifier.fillMaxWidth().clickable { nav.go("edit:${u.id}") }, verticalAlignment = Alignment.CenterVertically) {
                        Text(u.name + if (u.resident.isNotBlank()) "، ${u.resident}" else "", Modifier.weight(1f))
                        IconButton({ removing = u }) { Icon(Icons.Rounded.Close, "حذف ${u.name}", tint = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
        Button({ nav.update(Engine::addFloor) }, Modifier.fillMaxWidth()) { Text("افزودن طبقه") }
    }
    removing?.let { u ->
        Confirm("حذف ${u.name}", "شناسه‌ها و همهٔ قبض‌های این واحد هم حذف می‌شوند.", "حذف واحد", { removing = null }) { nav.update { Engine.removeUnit(it, u.id) } }
    }
}
