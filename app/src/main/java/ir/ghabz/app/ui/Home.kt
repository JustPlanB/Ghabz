package ir.ghabz.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import ir.ghabz.app.core.*
import java.time.LocalDate

const val MAX_PER_FLOOR = 4

@Composable
fun Home(s: AppState, nav: Nav, smsGranted: Boolean, today: LocalDate) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var removing by remember { mutableStateOf<AptUnit?>(null) }
    val unpaid = Engine.unpaidBills(s)
    val overdue = unpaid.count { Engine.status(s, it, today) == Status.OVERDUE }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Scene.skyTop, .55f to Scene.skyMid, 1f to Scene.skyLow))) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).systemBarsPadding()) {
            CompositionLocalProvider(LocalContentColor provides Scene.ink) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    IconButton({ nav.go("inbox") }) {
                        BadgedBox({ if (s.inbox.isNotEmpty()) Badge { Text(Fa.digits("${s.inbox.size}")) } }) { Icon(Icons.Rounded.Sms, "پیامک‌های نیازمند بررسی") }
                    }
                    IconButton({ nav.go("scan:") }) { Icon(Icons.Rounded.DocumentScanner, "اسکن شناسه‌ها") }
                    IconButton({ nav.go("charges") }) { Icon(Icons.Rounded.Payments, "شارژ ماهانه") }
                    IconButton({ editing = !editing }) { Icon(if (editing) Icons.Rounded.Check else Icons.Rounded.Edit, if (editing) "پایان ویرایش" else "کم و زیاد کردن واحدها") }
                    IconButton({ nav.go("settings") }) { Icon(Icons.Rounded.Settings, "تنظیمات") }
                }
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Text(s.settings.buildingName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (unpaid.isEmpty()) Text("قبض پرداخت‌نشده‌ای نیست", style = MaterialTheme.typography.headlineSmall)
                    else {
                        Text(Fa.money(unpaid.sumOf { it.amount }, s.settings.toman), style = MaterialTheme.typography.headlineMedium)
                        Text(
                            Fa.digits("${unpaid.size}") + " قبض پرداخت‌نشده" + if (overdue > 0) "، ${Fa.digits("$overdue")} مورد گذشته از مهلت" else "",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            if (!smsGranted) Surface(Modifier.padding(horizontal = 20.dp).padding(top = 14.dp), shape = RoundedCornerShape(14.dp), color = Color.White, contentColor = Scene.ink) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("برای ثبت خودکار قبض‌ها، اجازهٔ خواندن پیامک لازم است. پیامک‌ها از گوشی بیرون نمی‌روند؛ برنامه اصلاً به اینترنت دسترسی ندارد.", style = MaterialTheme.typography.bodyMedium)
                    Button(nav.askSms, colors = ButtonDefaults.buttonColors(Color(0xFF5766AC), Color.White)) { Text("اجازه می‌دهم") }
                }
            }

            if (s.allUnits.all { it.ids.isEmpty() }) Surface({ nav.go("scan:") }, Modifier.padding(horizontal = 20.dp).padding(top = 14.dp), shape = RoundedCornerShape(14.dp), color = Color.White, contentColor = Scene.ink) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Rounded.DocumentScanner, null)
                    Column { Text("ورود همهٔ شناسه‌ها با عکس", style = MaterialTheme.typography.titleSmall); Text("از فهرست شناسه‌ها عکس بگیرید تا هر عدد سر جای خودش برود.", style = MaterialTheme.typography.bodySmall) }
                }
            }
            Column(Modifier.padding(horizontal = 16.dp).padding(top = 8.dp)) {
                Roof(editing, { nav.update(Engine::addFloor) })
                Column(Modifier.fillMaxWidth()) {
                    s.floors.forEach { f ->
                        Floor(s, f, editing, today, { nav.go("unit:$it") }, { nav.update { st -> Engine.addUnit(st, f) } }, { removing = it })
                    }
                }
                Ground(s, today) { nav.go("unit:$COMMON_ID") }
            }
            Column(Modifier.fillMaxWidth().background(Scene.ground).padding(horizontal = 20.dp, vertical = 14.dp)) { Legend() }
        }
    }
    removing?.let { u ->
        Confirm("حذف ${u.name}", "شناسه‌ها و همهٔ قبض‌های این واحد هم حذف می‌شوند.", "حذف واحد", { removing = null }) { nav.update { Engine.removeUnit(it, u.id) } }
    }
}

@Composable
private fun Roof(editing: Boolean, addFloor: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        if (editing) Button(
            addFloor, Modifier.align(Alignment.CenterHorizontally).padding(vertical = 8.dp),
            colors = ButtonDefaults.buttonColors(Color.White, Scene.ink),
        ) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(6.dp)); Text("افزودن طبقه") }
        // روف‌گاردن: پرگولای چوبی، پنل خورشیدی و گیاه
        else Canvas(Modifier.fillMaxWidth().height(46.dp).padding(horizontal = 14.dp)) {
            val u = 1.dp.toPx(); val w = size.width; val h = size.height
            val px = w * .56f; val pw = w * .34f
            drawRect(Scene.wall, Offset(px + pw * .12f, h * .38f), Size(pw * .76f, h * .62f))
            drawRect(Scene.led.copy(alpha = .85f), Offset(px + pw * .2f, h * .5f), Size(pw * .6f, h * .5f))
            for (i in 0..3) drawRect(Scene.wood, Offset(px + pw * i / 3f - (if (i == 3) 3 * u else 0f), h * .22f), Size(3 * u, h * .78f))
            drawRect(Scene.slab, Offset(px - 6 * u, h * .16f), Size(pw + 12 * u, 5 * u))
            for (i in 0..1) {
                val x = w * (.08f + i * .17f)
                val p = Path().apply { moveTo(x, h * .86f); lineTo(x + w * .13f, h * .86f); lineTo(x + w * .15f, h * .48f); lineTo(x + w * .03f, h * .48f); close() }
                drawPath(p, Color(0xFFA9C3EE)); drawPath(p, Color(0xFFFFFFFF), style = androidx.compose.ui.graphics.drawscope.Stroke(1.2f * u))
                drawLine(Color(0xFFFFFFFF), Offset(x + w * .015f, h * .67f), Offset(x + w * .14f, h * .67f), u)
            }
            for (i in 0..4) drawCircle(Scene.leaf, (5 + i % 2 * 2) * u, Offset(w * .43f + i * 8 * u, h - 5 * u))
        }
        Slab()
    }
}

/** لبهٔ سفید کنسول با نوار نور زیر آن */
@Composable
private fun Slab() = Column {
    Box(Modifier.fillMaxWidth().height(7.dp).background(Brush.verticalGradient(listOf(Scene.slab, Scene.slabEdge)), RoundedCornerShape(2.dp)))
    Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(2.dp).background(Scene.led))
}

@Composable
private fun Floor(s: AppState, floor: Int, editing: Boolean, today: LocalDate, open: (String) -> Unit, add: () -> Unit, remove: (AptUnit) -> Unit) {
    val (right, left) = s.floorSides(floor)
    val n = right.size + left.size
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(IntrinsicSize.Min).background(Scene.wall)) {
            right.forEach { Flat(s, it, n, editing, today, Modifier.weight(1f), open, remove) }
            // هستهٔ راه‌پله با لوورهای چوبی
            Column(
                Modifier.width(if (editing) 48.dp else 24.dp).fillMaxHeight().background(Scene.woodDark).drawBehind {
                    var x = 0f; val st = 4.dp.toPx(); while (x < size.width) { drawRect(Scene.wood, Offset(x, 0f), Size(st * .68f, size.height)); x += st }
                },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Text(Fa.digits("$floor"), Modifier.background(Color.White, RoundedCornerShape(4.dp)).padding(horizontal = 5.dp).semantics { contentDescription = "طبقهٔ $floor" }, color = Scene.ink, style = MaterialTheme.typography.labelLarge)
                if (editing && n < MAX_PER_FLOOR) IconButton(add) { Icon(Icons.Rounded.Add, "افزودن واحد به طبقهٔ $floor", Modifier.background(Color.White, RoundedCornerShape(50)).padding(3.dp), tint = Scene.ink) }
            }
            left.forEach { Flat(s, it, n, editing, today, Modifier.weight(1f), open, remove) }
            if (n == 1) Spacer(Modifier.weight(1f))
        }
        Slab()
    }
}

private fun paneStatus(s: AppState, u: AptUnit, t: BillType, today: LocalDate): Status? =
    Engine.current(s, u.id, t)?.let { Engine.status(s, it, today) }

private fun describe(s: AppState, u: AptUnit, today: LocalDate) = buildString {
    append(u.name).append("، ")
    val d = Engine.debt(s, u.id)
    append(if (d > 0) "بدهی ${Fa.money(d, s.settings.toman)}" else "بدون بدهی")
    BillType.entries.forEach { t -> paneStatus(s, u, t, today)?.takeIf { it != Status.PAID }?.let { append("، ${t.fa} ${it.fa}") } }
}

@Composable
private fun Flat(s: AppState, u: AptUnit, perFloor: Int, editing: Boolean, today: LocalDate, modifier: Modifier, open: (String) -> Unit, remove: (AptUnit) -> Unit) {
    val label = describe(s, u, today)
    val debt = Engine.debt(s, u.id)
    val tight = perFloor > 2
    Box(modifier) {
        Column(
            Modifier.fillMaxWidth().clickable { open(u.id) }.clearAndSetSemantics { contentDescription = label; role = Role.Button }
                .background(Brush.linearGradient(listOf(Scene.glassHi, Scene.wall, Scene.wallAlt)))
                .padding(horizontal = if (tight) 4.dp else 8.dp).padding(top = 7.dp, bottom = 13.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (tight) Text(u.name, color = Scene.ink, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(u.name, Modifier.weight(1f), color = Scene.ink, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IdKind.entries.chunked(if (tight) 2 else 5).forEach { r ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    r.forEach { Pane(it, u, it.bill?.let { t -> paneStatus(s, u, t, today) }, Modifier.weight(1f), if (tight) 28.dp else 32.dp) }
                    if (tight && r.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            Text(
                if (debt > 0) (if (tight) Fa.num(if (s.settings.toman) debt / 10 else debt) else Fa.money(debt, s.settings.toman)) else "بدون بدهی",
                color = if (debt > 0) Scene.ink else Scene.soft, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        // نردهٔ شیشه‌ای تراس
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(9.dp).background(Color(0x59A6DCF4)).drawBehind { drawLine(Color(0xFFFFFFFF), Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) })
        if (editing) IconButton({ remove(u) }, Modifier.align(Alignment.TopEnd)) {
            Icon(Icons.Rounded.Close, "حذف ${u.name}", Modifier.background(Color.White, RoundedCornerShape(50)).padding(3.dp), tint = Color(0xFFB84A44))
        }
    }
}

private val due = Color(0xFFEE9A4D)
private val late = Color(0xFFDC635C)

/** هر پنجره یک ردیف جدول شناسه‌هاست با همان رنگ و نشان؛ کم‌رنگ یعنی هنوز شناسه ندارد، علامت گوشه یعنی قبض پرداخت‌نشده */
@Composable
private fun Pane(kind: IdKind, unit: AptUnit, status: Status?, modifier: Modifier = Modifier, height: Dp) {
    val on = status != null || unit.code(kind) != null
    val shape = RoundedCornerShape(5.dp)
    val alert = when (status) { Status.OVERDUE -> late; Status.DUE -> due; else -> null }
    Box(modifier.height(height)) {
        Box(
            Modifier.fillMaxSize().clip(shape).background(if (on) kind.bg else kind.bg.copy(alpha = .32f).compositeOver(Scene.wall))
                .drawBehind { if (on) drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .35f), Color.Transparent), endY = size.height * .5f)) }
                .then(if (alert != null) Modifier.border(2.dp, alert, shape) else Modifier),
            Alignment.Center,
        ) { Icon(kind.painter(), null, Modifier.fillMaxSize().padding(4.dp), tint = if (on) kind.ink else kind.ink.copy(alpha = .28f)) }
        if (alert != null) Box(Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-4).dp).size(14.dp).background(alert, RoundedCornerShape(50)).border(1.5.dp, Color.White, RoundedCornerShape(50)), Alignment.Center) {
            Canvas(Modifier.size(8.dp)) { drawLine(Color.White, Offset(size.width / 2, size.height * .1f), Offset(size.width / 2, size.height * .58f), 1.6.dp.toPx()); drawCircle(Color.White, .9.dp.toPx(), Offset(size.width / 2, size.height * .88f)) }
        }
    }
}

/** همکف: لابی شیشه‌ای و مشاع */
@Composable
private fun Ground(s: AppState, today: LocalDate, open: () -> Unit) {
    val u = s.common
    val label = describe(s, u, today)
    val debt = Engine.ownBills(s, COMMON_ID).sumOf { it.amount }
    Row(
        Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.White, Scene.wallAlt))).clickable(onClick = open).clearAndSetSemantics { contentDescription = label; role = Role.Button }
            .height(IntrinsicSize.Min).padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f).padding(vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(u.name, color = Scene.ink, style = MaterialTheme.typography.titleMedium)
                Text(if (debt > 0) Fa.money(debt, s.settings.toman) else "بدون بدهی", color = Scene.ink, style = MaterialTheme.typography.labelLarge)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IdKind.entries.forEach { Pane(it, u, it.bill?.let { t -> paneStatus(s, u, t, today) }, Modifier.weight(1f), 38.dp) }
            }
        }
        // لابی روشن با درِ شیشه‌ای
        Canvas(Modifier.width(62.dp).fillMaxHeight()) {
            val p = 1.dp.toPx(); val w = size.width; val h = size.height
            drawRect(Scene.wood, Offset(-3 * p, h * .1f), Size(w + 6 * p, 6 * p))
            drawRect(Brush.verticalGradient(listOf(Scene.led, Color(0xFFFBDDA8))), Offset(0f, h * .1f + 6 * p), Size(w, h))
            for (x in listOf(0f, w * .5f, w)) drawLine(Color(0xFFB79A7C), Offset(x, h * .1f + 6 * p), Offset(x, h), 2.5f * p)
            drawLine(Color(0xFFB79A7C), Offset(w * .42f, h * .5f), Offset(w * .42f, h * .74f), 2 * p); drawLine(Color(0xFFB79A7C), Offset(w * .58f, h * .5f), Offset(w * .58f, h * .74f), 2 * p)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend() = FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    listOf(due to "پرداخت‌نشده", late to "گذشته از مهلت", Color(0xFFEDF6FB) to "کم‌رنگ: شناسه ثبت نشده").forEach { (c, t) ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(12.dp).background(c, RoundedCornerShape(50)))
            Text(t, color = Scene.ink, style = MaterialTheme.typography.labelMedium)
        }
    }
}
