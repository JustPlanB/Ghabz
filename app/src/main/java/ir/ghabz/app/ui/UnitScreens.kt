package ir.ghabz.app.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import ir.ghabz.app.core.*
import ir.ghabz.app.out.Report
import ir.ghabz.app.sms.Sms
import java.time.LocalDate
import java.util.UUID

fun openPayApp(c: Context, s: AppState, b: Bill, nav: Nav) {
    val app = s.settings.payApp?.let { c.packageManager.getLaunchIntentForPackage(it) }
    val text = listOfNotNull(b.billId, b.payId).joinToString("\n")
    if (text.isNotEmpty()) copy(c, "شناسه‌ها", text)
    if (app == null) { nav.message("اول برنامهٔ پرداخت را انتخاب کنید"); nav.go("payapp") }
    else { nav.message("شناسه‌ها کپی شد"); c.startActivity(app) }
}

@Composable
fun UnitScreen(s: AppState, u: AptUnit, nav: Nav, today: LocalDate) {
    val c = LocalContext.current
    val toman = s.settings.toman
    val debt = Engine.debt(s, u.id)
    var idOf by remember { mutableStateOf<IdKind?>(null) }
    Page(u.name, nav, actions = {
        IconButton({ nav.go("edit:${u.id}") }) { Icon(Icons.Rounded.Edit, "ویرایش واحد و شناسه‌ها") }
    }) {
        Panel {
            Column {
                Hint(if (u.isCommon) "بدهی مشاع" else "بدهی این واحد" + if (u.resident.isNotBlank()) "، ${u.resident}" else "")
                Text(if (debt > 0) Fa.money(debt, toman) else "بدون بدهی", style = MaterialTheme.typography.headlineSmall)
            }
            if (debt > 0 && !u.isCommon) listOf(
                "قبض‌های خود واحد" to Engine.ownBills(s, u.id).sumOf { it.amount }, "سهم از مشاع" to Engine.openShares(s, u.id).sumOf { it.second }, "شارژ" to Engine.openCharges(s, u.id).sumOf { it.second },
            ).filter { it.second > 0 }.forEach { (k, v) -> HorizontalDivider(); KeyValue(k, Fa.money(v, toman)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!u.isCommon) OutlinedButton({
                val text = Engine.shareText(s, u.id, today)
                // پنجرهٔ اشتراک‌گذاری خود اندروید؛ برنامه و گیرنده را کاربر انتخاب می‌کند
                val i = Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "اشتراک‌گذاری")
                runCatching { c.startActivity(i) }.onFailure { nav.message("برنامه‌ای برای ارسال پیدا نشد") }
            }) { Icon(Icons.Rounded.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("اشتراک‌گذاری") }
            OutlinedButton({ runCatching { Report.share(c, Report.write(c, s, u.id, today)) }.onFailure { nav.message("ساخت PDF انجام نشد") } }) {
                Icon(Icons.Rounded.PictureAsPdf, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("PDF")
            }
        }
        BillType.entries.forEach { SlotCard(s, u, it, nav, today) { idOf = IdKind.of(it) } }
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KindTile(IdKind.POSTAL)
                if (u.postal.isEmpty()) { Text("کد پستی", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium); TextButton({ idOf = IdKind.POSTAL }) { Text("ثبت") } }
                else CopyRow("کد پستی", u.postal, nav, Modifier.weight(1f))
            }
        }

        if (!u.isCommon) {
            val shares = Engine.openShares(s, u.id)
            val charges = Engine.openCharges(s, u.id)
            if (shares.isNotEmpty() || charges.isNotEmpty()) {
                Section("سهم مشاع و شارژ")
                Panel {
                    shares.forEach { (b, a) -> DueRow("${b.type.fa} مشاع، ${Fa.dateOfMillis(b.at)}", a, toman) { nav.update { Engine.toggleShare(it, b.id, u.id) }; nav.message("سهم ${b.type.fa} مشاع پرداخت‌شده ثبت شد") } }
                    charges.forEach { (ch, a) -> DueRow(Engine.chargeTitle(ch.ym), a, toman) { nav.update { Engine.toggleCharge(it, ch.id, u.id) }; nav.message("${Engine.chargeTitle(ch.ym)} پرداخت‌شده ثبت شد") } }
                }
            }
        }
    }
    idOf?.let { IdDialog(s, u, it, nav) { idOf = null } }
}

/** ثبت یا تغییر یک شناسه، بدون رفتن به ویرایش کل واحد */
@Composable
fun IdDialog(s: AppState, u: AptUnit, kind: IdKind, nav: Nav, close: () -> Unit) = Dialog(close) { IdBox(s, u, kind, nav, close) }

@Composable
fun IdBox(s: AppState, u: AptUnit, kind: IdKind, nav: Nav, close: () -> Unit) {
    val old = u.code(kind) ?: ""
    var text by rememberSaveable { mutableStateOf(old) }
    var error by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    fun save() {
        val v = SmsParser.cleanId(text)
        val n = if (kind.bill == null) u.copy(postal = v) else u.copy(ids = if (v.isEmpty()) u.ids - kind.bill else u.ids + (kind.bill to v))
        error = when {
            v.isEmpty() && old.isEmpty() -> "عدد را وارد کنید"
            v.isNotEmpty() && kind.bill == null && (v.length != 10 || !v.all(Char::isDigit)) -> "کد پستی ده رقم است"
            v.isNotEmpty() && kind.bill != null && v.length < 5 -> "شناسه خیلی کوتاه است"
            else -> Engine.conflict(s, n)?.let { "این شناسه برای ${it.second} ثبت شده است" }
        }
        if (error != null) return
        nav.update { Engine.saveUnit(it, n) }
        if (kind.bill != null && v.isNotEmpty()) nav.rescan(false)
        nav.message(if (v.isEmpty()) "${kind.fa} پاک شد" else "${kind.fa} ثبت شد")
        close()
    }
        Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    KindTile(kind, 42.dp)
                    Text((if (kind.bill == null) "کد پستی " else "شناسهٔ ${kind.fa} ") + u.name, style = MaterialTheme.typography.titleMedium)
                }
                Field(text, { text = it; error = null }, if (kind.bill == null) "کد پستی" else "شناسه", Modifier.focusRequester(focus), number = true, error = error, help = when (kind) {
                    IdKind.PHONE -> "شمارهٔ تلفن با کد شهر هم پذیرفته می‌شود"
                    IdKind.POSTAL -> "ده رقم"
                    else -> "شماره‌ای که همیشه در پیامک این قبض می‌آید"
                })
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(::save, Modifier.weight(1f)) { Text("ذخیره") }
                    OutlinedButton(close, Modifier.weight(1f)) { Text("بستن") }
                }
            }
        }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@Composable
private fun DueRow(title: String, amount: Long, toman: Boolean, onPaid: () -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.bodyMedium); Text(Fa.money(amount, toman), style = MaterialTheme.typography.titleSmall) }
    TextButton(onPaid) { Text("پرداخت شد") }
}

@Composable
private fun SlotCard(s: AppState, u: AptUnit, type: BillType, nav: Nav, today: LocalDate, setId: () -> Unit) {
    val b = Engine.current(s, u.id, type)
    val c = LocalContext.current
    Panel(onClick = { nav.go("slot:${u.id}:$type") }) {
        val st = b?.let { Engine.status(s, it, today) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KindTile(IdKind.of(type), 42.dp)
            Column(Modifier.weight(1f)) {
                Text(type.fa + if (b != null) "، ${Fa.money(b.amount, s.settings.toman)}" else "", style = MaterialTheme.typography.titleMedium)
                if (b != null && st != null) Text(st.fa + (b.due?.let { "، مهلت ${Fa.date(it)}" } ?: ""), style = MaterialTheme.typography.bodySmall, color = statusColor(st))
                else Hint(u.ids[type]?.let { "منتظر پیامک قبض با شناسهٔ $it" } ?: "شناسه ثبت نشده")
            }
            if (b == null && type !in u.ids) TextButton(setId) { Text("ثبت شناسه") }
        }
        if (b != null && st != Status.PAID) {
            AnomalyLine(s, b)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ openPayApp(c, s, b, nav) }) { Text("پرداخت") }
                OutlinedButton({ nav.update { x -> Engine.replace(x, b.copy(paidAt = System.currentTimeMillis())) }; nav.message("قبض ${type.fa} پرداخت‌شده ثبت شد") }) { Text("پرداخت شد") }
            }
        }
    }
}

@Composable
private fun AnomalyLine(s: AppState, b: Bill) = Engine.anomaly(s, b)?.let {
    Text("${if (it.byUsage) "مصرف" else "مبلغ"} ${Fa.digits("${it.percent}")}٪ بیشتر از میانگین قبض‌های قبلی", style = MaterialTheme.typography.bodySmall, color = statusColor(Status.OVERDUE))
} ?: Unit

@Composable
fun SlotScreen(s: AppState, u: AptUnit, type: BillType, nav: Nav, today: LocalDate) {
    val bills = Engine.slot(s, u.id, type)
    var editId by remember { mutableStateOf(false) }
    if (editId) IdDialog(s, u, IdKind.of(type), nav) { editId = false }
    Page("${type.fa} ${u.name}", nav, actions = {
        IconButton({ nav.go("scan:${u.id}:$type") }) { Icon(Icons.Rounded.DocumentScanner, "اسکن ${type.fa} از روی عکس") }
    }) {
        u.ids[type]?.let { id ->
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Hint("شناسهٔ ${type.fa}"); Text(id, style = MaterialTheme.typography.titleMedium) }
                    TextButton({ editId = true }) { Text("تغییر شناسه") }
                }
            }
        }
        if (bills.isEmpty()) {
            Panel {
                Text("هنوز قبضی ثبت نشده است.")
                Hint(u.ids[type]?.let { "پیامکی که شناسهٔ $it را داشته باشد خودکار اینجا می‌آید." } ?: "شناسهٔ این قبض را ثبت کنید تا پیامک‌هایش خودکار اینجا بیاید.")
                if (type !in u.ids) Button({ editId = true }) { Text("ثبت شناسه") }
            }
        }
        OutlinedButton({ nav.go("form:${u.id}:$type:") }, Modifier.fillMaxWidth()) { Text("ثبت دستی قبض") }
        if (bills.size > 1) BillChart(bills.take(12).reversed(), type, s.settings.toman)
        bills.forEach { b ->
            Panel(onClick = { nav.go("bill:${b.id}") }) {
                Row { Text(Fa.money(b.amount, s.settings.toman), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium); StatusText(Engine.status(s, b, today)) }
                Hint("ثبت ${Fa.dateOfMillis(b.at)}" + (b.due?.let { "، مهلت ${Fa.date(it)}" } ?: ""))
            }
        }
    }
}

@Composable
private fun BillChart(bills: List<Bill>, type: BillType, toman: Boolean) {
    val hasUsage = bills.count { it.usage != null } > 1
    var usage by rememberSaveable { mutableStateOf(false) }
    val value: (Bill) -> Double = { if (usage) it.usage ?: 0.0 else it.amount.toDouble() }
    val max = bills.maxOf(value).coerceAtLeast(1.0)
    val show: (Bill) -> String = { if (usage) it.usage?.let { u -> Fa.dec(u) + " " + type.usageUnit } ?: "نامشخص" else Fa.money(it.amount, toman) }
    Panel {
        if (hasUsage) Choice(listOf(false, true), usage, { if (it) "مصرف" else "مبلغ" }) { usage = it }
        var picked by remember(bills) { mutableStateOf(bills.last().id) }
        val p = bills.find { it.id == picked } ?: bills.last()
        Text("${Fa.dateOfMillis(p.at)}: ${show(p)}", style = MaterialTheme.typography.titleSmall)
        Row(Modifier.fillMaxWidth().height(140.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            bills.forEach { b ->
                Column(
                    Modifier.weight(1f).fillMaxHeight().clickable { picked = b.id }.clearAndSetSemantics { contentDescription = "${Fa.dateOfMillis(b.at)} ${show(b)}" },
                    verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.widthIn(max = 32.dp).fillMaxWidth().height((112 * value(b) / max).dp.coerceAtLeast(2.dp)).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                        .background(if (b.id == p.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(alpha = .35f)))
                    Text(Fa.digits("${Jalali.of(Fa.localDate(b.at)).m}"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Hint("عدد زیر هر ستون، ماه دریافت قبض است.")
    }
}

@Composable
fun BillScreen(s: AppState, b: Bill, nav: Nav, today: LocalDate) {
    val u = s.unit(b.unitId) ?: return
    val c = LocalContext.current
    val toman = s.settings.toman
    val st = Engine.status(s, b, today)
    var deleting by remember { mutableStateOf(false) }
    Page("قبض ${b.type.fa} ${u.name}", nav, actions = {
        IconButton({ nav.go("form:${u.id}:${b.type}:${b.id}") }) { Icon(Icons.Rounded.Edit, "ویرایش قبض") }
        IconButton({ deleting = true }) { Icon(Icons.Rounded.Delete, "حذف قبض") }
    }) {
        Column { Text(Fa.money(b.amount, toman), style = MaterialTheme.typography.headlineMedium); StatusText(st); AnomalyLine(s, b) }
        if (st == Status.CARRIED) Hint("قبض تازه‌تری آمده و بدهی این قبض در آن حساب شده است.")
        Panel {
            b.due?.let { KeyValue("مهلت پرداخت", Fa.date(it)) }
            b.usage?.let { KeyValue("مصرف", "${Fa.dec(it)} ${b.type.usageUnit}") }
            KeyValue(if (b.sms != null) "دریافت پیامک" else "ثبت دستی", Fa.dateOfMillis(b.at))
            b.paidAt?.let { KeyValue("پرداخت", Fa.dateOfMillis(it)) }
            b.billId?.let { CopyRow("شناسه قبض", it, nav) }
            b.payId?.let { CopyRow("شناسه پرداخت", it, nav) }
        }
        if (st == Status.DUE || st == Status.OVERDUE) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ openPayApp(c, s, b, nav) }) { Text("پرداخت") }
            OutlinedButton({ nav.update { Engine.replace(it, b.copy(paidAt = System.currentTimeMillis())) } }) { Text("پرداخت شد") }
        } else if (b.paidAt != null) OutlinedButton({ nav.update { Engine.replace(it, b.copy(paidAt = null)) } }) { Text("لغو ثبت پرداخت") }

        if (b.shares.isNotEmpty()) {
            Section("سهم واحدها")
            Panel {
                Hint("${Fa.digits("${b.sharePaid.count { it in b.shares }}")} از ${Fa.digits("${b.shares.size}")} واحد پرداخته‌اند")
                s.units.filter { it.id in b.shares }.forEach { x ->
                    CheckRow(x.name, Fa.money(Engine.shareDue(s, b, x.id), toman), x.id in b.sharePaid) { nav.update { Engine.toggleShare(it, b.id, x.id) } }
                }
            }
        }
        b.sms?.let { t ->
            Section("متن پیامک")
            Panel {
                b.sender?.let { Hint("فرستنده: $it") }
                if (Sms.isPersonal(b.sender)) Text("این پیامک از یک شمارهٔ شخصی آمده است. پیش از پرداخت، درستی قبض را بررسی کنید.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                SelectionContainer { Text(t, style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
    if (deleting) Confirm("حذف قبض", "این قبض از تاریخچه پاک می‌شود و پیامکش دوباره ثبت نمی‌شود.", "حذف قبض", { deleting = false }) { nav.back(); nav.update { Engine.deleteBill(it, b.id) } }
}

@Composable
fun CheckRow(title: String, value: String, checked: Boolean, onToggle: () -> Unit) = Row(
    Modifier.fillMaxWidth().toggleableRow(checked, onToggle), verticalAlignment = Alignment.CenterVertically,
) {
    Checkbox(checked, null, Modifier.padding(vertical = 12.dp).padding(end = 12.dp))
    Text(title, Modifier.weight(1f)); Text(value, style = MaterialTheme.typography.bodyMedium)
}

private fun Modifier.toggleableRow(checked: Boolean, f: () -> Unit) =
    clickable(role = Role.Checkbox, onClick = f).semantics { toggleableState = if (checked) androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Off }

@Composable
fun UnitEditScreen(s: AppState, u: AptUnit, nav: Nav, smsGranted: Boolean) {
    var name by rememberSaveable { mutableStateOf(u.name) }
    var resident by rememberSaveable { mutableStateOf(u.resident) }
    var occupants by rememberSaveable { mutableStateOf(Fa.digits("${u.occupants}")) }
    var charge by rememberSaveable { mutableStateOf(u.charge) }
    // کلید با مقدار ذخیره‌شده عوض می‌شود؛ وگرنه پس از برگشت از اسکن، مقدار قدیمی می‌ماند و ذخیره آن را رویش می‌نویسد
    var postal by rememberSaveable(key = "postal-${u.postal}") { mutableStateOf(u.postal) }
    var postalBad by remember { mutableStateOf(false) }
    val ids = BillType.entries.map { t -> rememberSaveable(key = "$t-${u.ids[t]}") { mutableStateOf(u.ids[t] ?: "") } }
    var error by remember { mutableStateOf<Pair<BillType, String>?>(null) }

    fun save() {
        val map = BillType.entries.associateWith { ids[it.ordinal].value.trim() }.filterValues { it.isNotEmpty() }
        val n = u.copy(
            name = name.trim().ifEmpty { u.name }, resident = resident.trim(),
            occupants = Fa.normalize(occupants).toIntOrNull()?.coerceIn(0, 50) ?: u.occupants, charge = charge, ids = map, postal = postal,
        )
        error = map.entries.find { SmsParser.cleanId(it.value).length < 5 }?.let { it.key to "شناسه خیلی کوتاه است" }
            ?: Engine.conflict(s, n)?.let { (t, w) -> t to "این شناسه برای $w ثبت شده است" }
        postalBad = SmsParser.cleanId(postal).let { it.isNotEmpty() && (it.length != 10 || !it.all(Char::isDigit)) }
        if (error != null || postalBad) return
        nav.update { Engine.saveUnit(it, n) }
        if (n.ids != u.ids && smsGranted) nav.rescan(false)
        nav.back()
    }

    Page(if (u.isCommon) "شناسه‌های مشاع" else "ویرایش ${u.name}", nav, bottom = {
        Surface(color = MaterialTheme.colorScheme.background) { Button(::save, Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) { Text("ذخیره") } }
    }) {
        OutlinedButton({ nav.go("scan:${u.id}") }) { Icon(Icons.Rounded.DocumentScanner, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("خواندن از روی عکس") }
        Section("شناسه‌های قبض")
        Hint("شناسهٔ قبض، شمارهٔ اشتراک یا هر شماره‌ای را وارد کنید که همیشه در پیامک همان قبض می‌آید. شناسهٔ پرداخت را وارد نکنید؛ در هر قبض عوض می‌شود.")
        BillType.entries.forEach { t ->
            val v = ids[t.ordinal]
            Field(v.value, { v.value = it; if (error?.first == t) error = null }, "شناسه ${t.fa}", error = error?.takeIf { it.first == t }?.second,
                help = if (t == BillType.PHONE) "شمارهٔ تلفن با کد شهر هم پذیرفته می‌شود" else null, icon = { KindTile(IdKind.of(t), 32.dp) }, number = false)
        }
        Field(postal, { postal = it; postalBad = false }, "کد پستی", number = true, error = if (postalBad) "کد پستی ده رقم است" else null, icon = { KindTile(IdKind.POSTAL, 32.dp) })
        if (!u.isCommon) {
            Section("مشخصات")
            Field(name, { name = it }, "نام واحد")
            Field(resident, { resident = it }, "نام ساکن (اختیاری)")
            Field(occupants, { occupants = it }, "تعداد نفرات", number = true, help = "برای تقسیم قبض مشاع بر اساس نفرات؛ واحد خالی صفر")
            MoneyField(charge, { charge = it }, "شارژ اختصاصی (اختیاری)", s.settings.toman, help = "خالی یعنی همان شارژ عمومی ساختمان")
        }
    }
}

@Composable
fun BillForm(s: AppState, u: AptUnit, type: BillType, b: Bill?, draft: InboxItem?, nav: Nav) {
    val parsed = remember { draft?.let { SmsParser.parse(it.text, Fa.localDate(it.at)) } }
    var amount by rememberSaveable { mutableStateOf(b?.amount ?: parsed?.amount) }
    var due by rememberSaveable { mutableStateOf((b?.due ?: parsed?.due?.toEpochDay())?.let { d -> Jalali.of(LocalDate.ofEpochDay(d)).let { Fa.digits("%d/%02d/%02d".format(java.util.Locale.US, it.y, it.m, it.d)) } } ?: "") }
    var billId by rememberSaveable { mutableStateOf(b?.billId ?: parsed?.billId ?: u.ids[type] ?: "") }
    var payId by rememberSaveable { mutableStateOf(b?.payId ?: parsed?.payId ?: "") }
    var usage by rememberSaveable { mutableStateOf((b?.usage ?: parsed?.usage)?.let { Fa.dec(it).replace("٬", "") } ?: "") }
    var bad by remember { mutableStateOf("") }

    fun save() {
        val d = if (due.isBlank()) null else Jalali.parse(due)
        bad = when { amount == null -> "amount"; due.isNotBlank() && d == null -> "due"; else -> "" }
        if (bad.isNotEmpty()) return
        val n = (b ?: Bill(UUID.randomUUID().toString(), u.id, type, 0, at = draft?.at ?: System.currentTimeMillis(), sms = draft?.text, sender = draft?.sender)).copy(
            amount = amount!!, due = d?.toEpochDay(), billId = SmsParser.cleanId(billId).ifEmpty { null }, payId = SmsParser.cleanId(payId).ifEmpty { null },
            usage = Fa.normalize(usage).replace(",", "").toDoubleOrNull(),
        )
        nav.update { x -> (if (b == null) Engine.addBill(x, n) else Engine.replace(x, n)).let { y -> if (draft != null) y.copy(inbox = y.inbox.filter { it.id != draft.id }) else y } }
        nav.back()
    }
    Page(if (b == null) "ثبت قبض ${type.fa} ${u.name}" else "ویرایش قبض", nav, bottom = {
        Surface(color = MaterialTheme.colorScheme.background) { Button(::save, Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) { Text("ذخیره") } }
    }) {
        draft?.let { Panel { Text(it.text, style = MaterialTheme.typography.bodyMedium) } }
        MoneyField(amount, { amount = it }, "مبلغ", s.settings.toman, error = if (bad == "amount") "مبلغ را وارد کنید" else null)
        Field(due, { due = it }, "مهلت پرداخت (اختیاری)", error = if (bad == "due") "تاریخ را مثل ۱۴۰۵/۱۰/۲۵ وارد کنید" else null, help = "مثل ۱۴۰۵/۱۰/۲۵")
        Field(billId, { billId = it }, "شناسه قبض (اختیاری)", number = true)
        Field(payId, { payId = it }, "شناسه پرداخت (اختیاری)", number = true)
        if (type != BillType.PHONE) Field(usage, { usage = it }, "مصرف (اختیاری)", suffix = type.usageUnit)
    }
}
