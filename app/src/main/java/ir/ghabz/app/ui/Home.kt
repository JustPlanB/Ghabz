package ir.ghabz.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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
private val PAD = 8.dp
private val GAP = 5.dp
private val boxShape = RoundedCornerShape(18.dp)
private val dueColor = Color(0xFFEE9A4D)
private val lateColor = Color(0xFFDC635C)

@Composable
fun Home(s: AppState, nav: Nav, smsGranted: Boolean, today: LocalDate, up: UpdateState = UpdateState(), buildings: List<BuildingInfo> = emptyList(), menuOpen: Boolean = false, updateOpen: Boolean = false) {
    val c = LocalContext.current
    val drawer = rememberDrawerState(if (menuOpen) DrawerValue.Open else DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var showUpdate by remember { mutableStateOf(updateOpen) }
    fun close() { scope.launch { drawer.close() } }
    val line = gridColor()
    val haptic = LocalHapticFeedback.current
    var held by remember { mutableStateOf<Held?>(null) }
    var removing by remember { mutableStateOf<AptUnit?>(null) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    fun hold(u: AptUnit, at: Rect, tile: Dp, perRow: Int) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); held = Held(u, at, tile, perRow) }
    BackHandler(drawer.isOpen) { close() }
    val list = buildings.ifEmpty { listOf(BuildingInfo(World.FIRST, s.settings.buildingName, s.floors.size, s.units.size, true, false)) }
    var bar by remember { mutableStateOf(Rect.Zero) }
    var choosing by remember { mutableStateOf(false) }
    var form by remember { mutableStateOf<BuildingForm?>(null) }
    // پشت منوی ساختمان‌ها و باکس ساختن، صفحه محو می‌شود (اندروید ۱۲ به بالا)
    val blur by animateDpAsState(if (choosing || form != null) 7.dp else 0.dp, label = "blur")

    // صفحه راست‌چین است، پس منو از راست باز می‌شود؛ با دکمه یا کشیدن به چپ
    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            Menu(s, up, { r -> close(); nav.go(r) }, {
                close(); runCatching { Report.share(c, Report.write(c, s, null, today)) }.onFailure { nav.message("ساخت PDF انجام نشد") }
            }, { close(); if (up.release != null) showUpdate = true else nav.checkUpdate { showUpdate = true } })
        },
    ) {
        Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        Column(Modifier.fillMaxSize().blur(blur).background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState()).systemBarsPadding().padding(horizontal = 10.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                val dot = s.inbox.isNotEmpty() || up.release != null
                IconButton({ scope.launch { drawer.open() } }) {
                    Box {
                        Icon(Icons.Rounded.Menu, if (dot) "منو، مورد تازه دارد" else "منو", Modifier.size(28.dp))
                        if (dot) Box(Modifier.align(Alignment.TopEnd).offset(3.dp, (-1).dp).size(10.dp).background(lateColor, RoundedCornerShape(50)))
                    }
                }
                BuildingBar(s.settings.buildingName, false, Modifier.weight(1f).onGloballyPositioned { bar = Rect(it.positionInRoot(), it.size.toSize()) }) { choosing = true }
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
            BoxWithConstraints {
                // اندازهٔ نشان از خانهٔ نیم‌عرض گرفته می‌شود و همه‌جا، مشاع هم، همان است
                val tile = (((maxWidth - LINE * 3) / 2 - PAD * 2 - GAP * 4) / 5).coerceIn(20.dp, 40.dp)
                Column {
                    Column(Modifier.fillMaxWidth().clip(boxShape).background(MaterialTheme.colorScheme.surfaceContainerLow).border(LINE, line, boxShape).padding(LINE)) {
                        s.floors.forEachIndexed { i, f ->
                            if (i > 0) Box(Modifier.fillMaxWidth().height(LINE).background(line))
                            Floor(s, f, today, line, tile, this@BoxWithConstraints.maxWidth - LINE * 2, { nav.go("unit:$it") }, ::hold, { nav.update { st -> Engine.fillHole(st, it) } }, { nav.update { st -> Engine.addUnit(st, f) } })
                        }
                    }
                    if (!s.commonHidden) {
                        Spacer(Modifier.height(12.dp))
                        Box(Modifier.fillMaxWidth().clip(boxShape).background(MaterialTheme.colorScheme.surfaceContainerLow).border(LINE, line, boxShape).padding(LINE)) {
                            Cell(s, s.common, tile, 5, today, Modifier.fillMaxWidth(), { nav.go("unit:$COMMON_ID") }) { hold(s.common, it, tile, 5) }
                        }
                    }
                }
            }
            Legend()
        }
        if (choosing) BuildingMenu(list, s.settings.buildingName, bar, origin, { choosing = false }, { id -> choosing = false; nav.world { it.switch(id) } }, { choosing = false; form = BuildingForm(null) }) { choosing = false; form = BuildingForm(it) }
        held?.let { h -> HoldLayer(s, h, origin, today, { held = null }, { held = null; nav.go("edit:${h.unit.id}") }) { held = null; removing = h.unit } }
        }
    }
    form?.let { BuildingDialog(it.edit, list.size > 1, nav) { form = null } }
    removing?.let { ConfirmRemove(it, nav) { removing = null } }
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
            Hint("${Fa.digits("${s.units.size}")} واحد" + if (s.commonHidden) "" else " و مشاع")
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
private fun Floor(
    s: AppState, floor: Int, today: LocalDate, line: Color, tile: Dp, width: Dp, open: (String) -> Unit, hold: (AptUnit, Rect, Dp, Int) -> Unit, fill: (Hole) -> Unit, add: () -> Unit,
) {
    val cells = s.floorCells(floor)
    // ساختمانی که هر طبقه‌اش یک واحد دارد، خانهٔ خالی اضافه نمی‌خواهد
    val n = cells.size.coerceAtLeast(if (s.floors.any { s.floorCells(it).size > 1 }) 2 else 1)
    val perRow = (((width - LINE * (n - 1)) / n - PAD * 2 + GAP + .5.dp) / (tile + GAP)).toInt().coerceIn(1, 5)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        repeat(n) { i ->
            if (i > 0) Box(Modifier.width(LINE).fillMaxHeight().background(line))
            val c = cells.getOrNull(i); val u = c?.unit
            val m = Modifier.weight(1f).fillMaxHeight()
            if (u != null) Cell(s, u, tile, perRow, today, m, { open(u.id) }) { hold(u, it, tile, perRow) }
            else Box(m.clickable { if (c != null) fill(Hole(floor, c.no)) else add() }, Alignment.Center) {
                Icon(Icons.Outlined.Add, if (c != null) "ساختن دوبارهٔ واحد ${Fa.digits("${c.no}")}" else "افزودن واحد به طبقهٔ $floor", Modifier.size(30.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .5f))
            }
        }
    }
}

private fun paneStatus(s: AppState, u: AptUnit, t: BillType, today: LocalDate): Status? =
    Engine.current(s, u.id, t)?.let { Engine.status(s, it, today) }

/** یک واحد: لمس صفحه‌اش را باز می‌کند، نگه داشتن حذف و ویرایش می‌آورد */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Cell(s: AppState, u: AptUnit, tile: Dp, perRow: Int, today: LocalDate, modifier: Modifier, open: () -> Unit, hold: (Rect) -> Unit) {
    val label = u.name + BillType.entries.joinToString("") { t -> paneStatus(s, u, t, today)?.takeIf { it != Status.PAID }?.let { "، ${t.fa} ${it.fa}" } ?: "" }
    var at by remember { mutableStateOf(Rect.Zero) }
    CellBody(s, u, tile, perRow, today, modifier.onGloballyPositioned { at = Rect(it.positionInRoot(), it.size.toSize()) }
        .combinedClickable(onLongClickLabel = "حذف و ویرایش", onLongClick = { hold(at) }, onClick = open).clearAndSetSemantics { contentDescription = label; role = Role.Button })
}

/** نام و پنج نشان وسط‌چین؛ مبلغ فقط در صفحهٔ خود واحد نوشته می‌شود */
@Composable
private fun CellBody(s: AppState, u: AptUnit, tile: Dp, perRow: Int, today: LocalDate, modifier: Modifier) = Column(
    modifier.padding(horizontal = PAD).padding(top = 9.dp, bottom = 13.dp), verticalArrangement = Arrangement.spacedBy(9.dp),
) {
    val number: @Composable () -> Unit = {
        if (u.no != null && u.nameNumber != u.no) Text(Fa.digits("${u.no}"), Modifier.background(MaterialTheme.colorScheme.background, RoundedCornerShape(6.dp)).padding(horizontal = 7.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(u.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = if (perRow < 5) 2 else 1, overflow = TextOverflow.Ellipsis)
        if (perRow == 5) number()
    }
    if (perRow < 5) number()
    IdKind.entries.chunked(perRow).forEach { r ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(GAP, Alignment.CenterHorizontally)) {
            r.forEach { Pane(it, u, it.bill?.let { t -> paneStatus(s, u, t, today) }, tile) }
        }
    }
}

private class Held(val unit: AptUnit, val at: Rect, val tile: Dp, val perRow: Int)

/** بقیهٔ صفحه تاریک، خودِ واحد سیاه‌وسفید و محو، و روی آن دو نیمه: چپ حذف، راست ویرایش */
@Composable
private fun HoldLayer(s: AppState, h: Held, origin: Offset, today: LocalDate, close: () -> Unit, edit: () -> Unit, remove: () -> Unit) {
    val dark = LocalDark.current
    val d = LocalDensity.current
    BackHandler(onBack = close)
    val quiet = remember { MutableInteractionSource() }
    Box(Modifier.fillMaxSize().background(Color(0xFF0A0E1A).copy(alpha = .55f)).clickable(quiet, null, onClickLabel = "بستن", onClick = close))
    val cells = s.floorCells(h.unit.floor)
    val i = cells.indexOfFirst { it.unit?.id == h.unit.id }
    // گوشه‌های بیرونی با انحنای جدول یکی باشد
    val r = 15.dp
    fun corner(on: Boolean) = if (h.unit.isCommon || on) r else 0.dp
    val top = h.unit.floor == s.floors.firstOrNull(); val bottom = h.unit.floor == s.floors.lastOrNull(); val first = i == 0; val last = i == cells.lastIndex
    val shape = AbsoluteRoundedCornerShape(topRight = corner(top && first), topLeft = corner(top && last), bottomRight = corner(bottom && first), bottomLeft = corner(bottom && last))
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        // ظرف چپ‌چین لازم است؛ مختصات اندازه‌گیری‌شده از لبهٔ چپ است
        Box(Modifier.fillMaxSize()) { with(d) {
            Box(Modifier.offset((h.at.left - origin.x).toDp(), (h.at.top - origin.y).toDp()).size(h.at.width.toDp(), h.at.height.toDp()).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerLow)) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    CellBody(s, h.unit, h.tile, h.perRow, today, Modifier.fillMaxSize().grey(if (dark) .26f else .34f).blur(5.dp).clearAndSetSemantics { })
                }
                Row(Modifier.fillMaxSize()) {
                    Half("حذف ${h.unit.name}", X, if (dark) Color(0x5CEC4840) else Color(0x52F06058), if (dark) Color(0xFFFF8F86) else Color(0xFFD3190F), Modifier.weight(1f), remove)
                    Half("ویرایش ${h.unit.name}", PEN, if (dark) Color(0x5C3CA0E6) else Color(0x5C52B2EF), if (dark) Color(0xFF9ADAFF) else Color(0xFF0668AD), Modifier.weight(1f), edit)
                }
            }
        } }
    }
}

private const val X = "M6 6L18 18M18 6L6 18"
private const val PEN = "M4 20L8 20L19 9L15 5L4 16ZM13 7L17 11"

@Composable
private fun Half(label: String, path: String, back: Color, ink: Color, modifier: Modifier, onClick: () -> Unit) {
    val halo = if (LocalDark.current) Color(0x8C0A0E1A) else Color(0xB3FFFFFF)
    val p = remember(path) { PathParser().parsePathString(path).toPath() }
    Box(modifier.fillMaxHeight().background(back).clickable(onClickLabel = label, role = Role.Button, onClick = onClick).semantics { contentDescription = label }, Alignment.Center) {
        Canvas(Modifier.size(50.dp)) {
            scale(size.width / 24f, Offset.Zero) {
                for ((w, c) in listOf(6.6f to halo, 3.7f to ink)) drawPath(p, c, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

private fun Modifier.grey(alpha: Float) = drawWithCache {
    val paint = Paint().apply { colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }); this.alpha = alpha }
    onDrawWithContent { drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, size), paint); drawContent(); it.restore() } }
}

@Composable
fun ConfirmRemove(u: AptUnit, nav: Nav, close: () -> Unit) = Confirm(
    "حذف ${u.name}",
    if (u.isCommon) "شناسه‌ها و قبض‌های مشاع پاک می‌شوند و سهم‌های پرداخت‌نشدهٔ مشاع از بدهی واحدها کم می‌شود. بعداً از «ویرایش واحدها» می‌توانید دوباره اضافه‌اش کنید."
    else "شناسه‌ها و همهٔ قبض‌های این واحد هم پاک می‌شوند و برگشت ندارد.",
    "حذف", close,
) { nav.update { if (u.isCommon) Engine.removeCommon(it) else Engine.removeUnit(it, u.id) } }

/** همان رنگ و نشان جدول شناسه‌ها؛ کم‌رنگ یعنی هنوز شناسه ندارد، دورخط و علامت یعنی پرداخت‌نشده */
@Composable
private fun Pane(kind: IdKind, unit: AptUnit, status: Status?, tile: Dp) {
    val dark = LocalDark.current
    val box = MaterialTheme.colorScheme.surfaceContainerLow
    val on = status != null || unit.code(kind) != null
    val shape = RoundedCornerShape(7.dp)
    val alert = when (status) { Status.OVERDUE -> lateColor; Status.DUE -> dueColor; else -> null }
    Box(Modifier.size(tile)) {
        Box(
            Modifier.fillMaxSize().background(if (on) kind.bg else kind.bg.copy(alpha = if (dark) .13f else .28f).compositeOver(box), shape)
                .then(if (alert != null) Modifier.border(2.5.dp, alert, shape) else Modifier), Alignment.Center,
        ) { Icon(kind.painter(), null, Modifier.fillMaxSize().padding(4.dp), tint = if (on) kind.ink else if (dark) kind.bg.copy(alpha = .55f) else kind.ink.copy(alpha = .33f)) }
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
            val units = s.floorCells(f).mapNotNull { it.unit }
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("طبقهٔ ${Fa.digits("$f")}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    if (units.size < MAX_PER_FLOOR) FilledIconButton({ nav.update { Engine.addUnit(it, f) } }, shape = RoundedCornerShape(12.dp), colors = IconButtonDefaults.filledIconButtonColors(ButtonBlue, Color.White)) {
                        Icon(Icons.Outlined.Add, "افزودن واحد به طبقهٔ $f")
                    }
                }
                units.forEach { u ->
                    Row(Modifier.fillMaxWidth().clickable { nav.go("edit:${u.id}") }, verticalAlignment = Alignment.CenterVertically) {
                        Text(u.name + (if (u.no != null && u.nameNumber != u.no) " (${Fa.digits("${u.no}")})" else "") + if (u.resident.isNotBlank()) "، ${u.resident}" else "", Modifier.weight(1f))
                        IconButton({ removing = u }) { Icon(Icons.Rounded.Close, "حذف ${u.name}", tint = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("مشاع", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (s.commonHidden) TextButton({ nav.update(Engine::restoreCommon) }) { Text("افزودن مشاع") }
                else IconButton({ removing = s.common }) { Icon(Icons.Rounded.Close, "حذف مشاع", tint = MaterialTheme.colorScheme.error) }
            }
        }
        Button({ nav.update(Engine::addFloor) }, Modifier.fillMaxWidth()) { Text("افزودن طبقه") }
    }
    removing?.let { ConfirmRemove(it, nav) { removing = null } }
}
