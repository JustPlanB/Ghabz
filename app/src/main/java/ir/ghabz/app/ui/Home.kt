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
            CompositionLocalProvider(LocalContentColor provides Color.White) {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(s.settings.buildingName, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    IconButton({ nav.go("inbox") }) {
                        BadgedBox({ if (s.inbox.isNotEmpty()) Badge { Text(Fa.digits("${s.inbox.size}")) } }) { Icon(Icons.Rounded.Sms, "پیامک‌های نیازمند بررسی") }
                    }
                    IconButton({ nav.go("charges") }) { Icon(Icons.Rounded.Payments, "شارژ ماهانه") }
                    IconButton({ editing = !editing }) { Icon(if (editing) Icons.Rounded.Check else Icons.Rounded.Edit, if (editing) "پایان ویرایش" else "کم و زیاد کردن واحدها") }
                    IconButton({ nav.go("settings") }) { Icon(Icons.Rounded.Settings, "تنظیمات") }
                }
                Column(Modifier.padding(horizontal = 20.dp)) {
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
                    Button(nav.askSms, colors = ButtonDefaults.buttonColors(Scene.skyTop, Color.White)) { Text("اجازه می‌دهم") }
                }
            }

            Column(Modifier.padding(horizontal = 16.dp).padding(top = 8.dp)) {
                Roof(editing, { nav.update(Engine::addFloor) })
                Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp).background(Scene.stone)) {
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
        // منبع آب، خرپشته و آنتن روی پشت‌بام
        else Canvas(Modifier.fillMaxWidth().height(44.dp)) {
            val h = size.height
            val dark = Color(0xFF465480)
            drawRect(dark, Offset(size.width * .42f, h * .3f), Size(size.width * .16f, h * .7f))
            drawRoundRect(dark, Offset(size.width * .14f, h * .45f), Size(size.width * .13f, h * .42f), CornerRadius(6f, 6f))
            for (x in listOf(.16f, .24f)) drawRect(dark, Offset(size.width * x, h * .8f), Size(4f, h * .2f))
            val ax = size.width * .8f
            drawLine(dark, Offset(ax, h), Offset(ax, h * .1f), 4f)
            for (i in 0..2) drawLine(dark, Offset(ax - 26f + i * 6, h * (.18f + i * .14f)), Offset(ax + 26f - i * 6, h * (.18f + i * .14f)), 3f)
        }
        Box(Modifier.fillMaxWidth().height(10.dp).background(Scene.slab, RoundedCornerShape(3.dp)))
    }
}

@Composable
private fun Floor(s: AppState, floor: Int, editing: Boolean, today: LocalDate, open: (String) -> Unit, add: () -> Unit, remove: (AptUnit) -> Unit) {
    val units = s.units.filter { it.floor == floor }
    val right = (units.size + 1) / 2
    Column {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            units.take(right).forEach { Flat(s, it, units.size, editing, today, Modifier.weight(1f), open, remove) }
            // راه‌پله
            Column(
                Modifier.width(if (editing) 48.dp else 26.dp).fillMaxHeight().background(Scene.stair),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Text(Fa.digits("$floor"), color = Scene.inkSoft, style = MaterialTheme.typography.labelLarge, modifier = Modifier.semantics { contentDescription = "طبقهٔ $floor" })
                if (editing && units.size < MAX_PER_FLOOR) IconButton(add) { Icon(Icons.Rounded.Add, "افزودن واحد به طبقهٔ $floor", tint = Scene.ink) }
            }
            units.drop(right).forEach { Flat(s, it, units.size, editing, today, Modifier.weight(1f), open, remove) }
            if (units.size == 1) Spacer(Modifier.weight(1f))
        }
        Box(Modifier.fillMaxWidth().height(5.dp).background(Scene.slab))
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
    Box(modifier) {
        Column(
            Modifier.fillMaxWidth().clickable { open(u.id) }.clearAndSetSemantics { contentDescription = label; role = Role.Button }
                .padding(horizontal = if (perFloor > 2) 4.dp else 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(u.name, color = Scene.ink, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = if (perFloor > 2) 2 else 1, overflow = TextOverflow.Ellipsis)
            if (perFloor <= 2) Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                BillType.entries.forEach { Pane(it, u, paneStatus(s, u, it, today), Modifier.weight(1f)) }
            } else BillType.entries.chunked(2).forEach { r ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { r.forEach { Pane(it, u, paneStatus(s, u, it, today), Modifier.weight(1f), 28.dp) } }
            }
            Text(
                if (debt > 0) (if (perFloor > 2) Fa.num(if (s.settings.toman) debt / 10 else debt) else Fa.money(debt, s.settings.toman)) else "بدون بدهی",
                color = if (debt > 0) Scene.ink else Scene.inkSoft, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (editing) IconButton({ remove(u) }, Modifier.align(Alignment.TopEnd)) {
            Icon(Icons.Rounded.Close, "حذف ${u.name}", Modifier.background(Color.White, RoundedCornerShape(50)).padding(3.dp), tint = Scene.alarm)
        }
    }
}

/** هر پنجره یک قبض است: چراغ روشن یعنی پرداخت‌نشده، قرمز یعنی گذشته از مهلت، کرکرهٔ بسته یعنی بی‌شناسه */
@Composable
private fun Pane(type: BillType?, unit: AptUnit?, status: Status?, modifier: Modifier = Modifier, height: Dp = 34.dp) {
    val closed = status == null && unit != null && type !in unit.ids
    val color = when {
        closed -> Scene.shutter
        status == Status.OVERDUE -> Scene.alarm
        status == Status.DUE -> Scene.lit
        else -> Scene.glass
    }
    Box(
        modifier.height(height).clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp, bottomStart = 1.dp, bottomEnd = 1.dp)).background(color)
            .drawBehind {
                if (closed) { var y = 5.dp.toPx(); while (y < size.height) { drawLine(Color(0x33000000), Offset(0f, y), Offset(size.width, y), 1.dp.toPx()); y += 5.dp.toPx() } }
                else drawRect(Color.White.copy(alpha = .22f), size = Size(size.width, size.height * .42f))
            }.border(1.5.dp, Color(0xFFFDFBF6), RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp, bottomStart = 1.dp, bottomEnd = 1.dp)),
        Alignment.Center,
    ) {
        if (type != null) Icon(type.icon, null, Modifier.size(17.dp), tint = when {
            closed -> Scene.ink.copy(alpha = .45f)
            status == Status.OVERDUE -> Color.White
            else -> Scene.ink
        })
    }
}

@Composable
private fun Ground(s: AppState, today: LocalDate, open: () -> Unit) {
    val u = s.common
    val label = describe(s, u, today)
    val debt = Engine.ownBills(s, COMMON_ID).sumOf { it.amount }
    Row(
        Modifier.fillMaxWidth().background(Scene.plinth).clickable(onClick = open).clearAndSetSemantics { contentDescription = label; role = Role.Button }
            .height(IntrinsicSize.Min).padding(start = 16.dp, end = 16.dp, top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(u.name, color = Scene.ink, style = MaterialTheme.typography.titleMedium)
                Text(if (debt > 0) Fa.money(debt, s.settings.toman) else "بدون بدهی", color = Scene.ink, style = MaterialTheme.typography.labelLarge)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BillType.entries.forEach { Pane(it, u, paneStatus(s, u, it, today), Modifier.weight(1f), 38.dp) }
            }
        }
        // درِ ورودی
        Row(Modifier.width(56.dp).fillMaxHeight().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(Color(0xFF4A3B33)).padding(start = 4.dp, end = 4.dp, top = 4.dp)) {
            repeat(2) { Box(Modifier.weight(1f).fillMaxHeight().padding(1.dp).background(Color(0xFF6B5548))) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend() = FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    listOf(Scene.lit to "پرداخت‌نشده", Scene.alarm to "گذشته از مهلت", Scene.glass to "بدون بدهی", Scene.shutter to "شناسه ثبت نشده").forEach { (c, t) ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(12.dp).background(c, RoundedCornerShape(2.dp)))
            Text(t, color = Color.White, style = MaterialTheme.typography.labelMedium)
        }
    }
}
