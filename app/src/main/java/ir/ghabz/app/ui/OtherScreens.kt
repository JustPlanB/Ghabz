package ir.ghabz.app.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ir.ghabz.app.BuildConfig
import ir.ghabz.app.core.*
import ir.ghabz.app.data.Store
import java.time.LocalDate

@Composable
fun InboxScreen(s: AppState, nav: Nav) {
    var assign by remember { mutableStateOf<InboxItem?>(null) }
    Page("پیامک‌های نیازمند بررسی", nav) {
        if (s.inbox.isEmpty()) Text("چیزی برای بررسی نیست. پیامک قبضی که واحدش شناخته نشود اینجا می‌آید.", Modifier.padding(top = 24.dp))
        s.inbox.sortedByDescending { it.at }.forEach { i ->
            Panel {
                Text(i.reason.fa, style = MaterialTheme.typography.titleSmall)
                Hint("\u200F" + listOfNotNull(i.sender, Fa.dateOfMillis(i.at), i.unitId?.let { s.unit(it)?.name }, i.type?.fa).joinToString("، "))
                Text(i.text, style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (i.reason == InboxItem.Reason.UNKNOWN_ID || i.unitId == null) Button({ assign = i }) { Text("انتخاب واحد") }
                    else {
                        val unit = i.unitId; val type = i.type
                        if (i.reason == InboxItem.Reason.PAID_MISMATCH && type != null) Button({
                            nav.update { x -> Engine.current(x, unit, type)?.let { b -> Engine.replace(x, b.copy(paidAt = i.at)) }.let { y -> (y ?: x).copy(inbox = x.inbox - i) } }
                        }) { Text("قبض پرداخت شده") }
                        else Button({ nav.go("form:$unit:$type::${i.id}") }) { Text("ثبت مبلغ") }
                    }
                    TextButton({ nav.update { it.copy(inbox = it.inbox - i) } }) { Text("نادیده گرفتن") }
                }
            }
        }
    }
    assign?.let { AssignDialog(s, it, nav) { assign = null } }
}

@Composable
private fun AssignDialog(s: AppState, i: InboxItem, nav: Nav, close: () -> Unit) {
    val billId = remember { SmsParser.parse(i.text, Fa.localDate(i.at)).billId }
    var type by remember { mutableStateOf(i.type) }
    var unit by remember { mutableStateOf<AptUnit?>(null) }
    val previous = unit?.ids?.get(type)
    AlertDialog(close, title = { Text("این قبض برای کدام واحد است؟") }, text = {
        Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice(BillType.entries, type, { it.fa }) { type = it }
            HorizontalDivider()
            Choice(s.allUnits, unit, { it.name }) { unit = it }
            when {
                billId == null || i.reason == InboxItem.Reason.AMBIGUOUS -> Hint("این پیامک فقط همین یک بار برای واحد انتخابی ثبت می‌شود.")
                previous != null && SmsParser.cleanId(previous) != billId -> Text("شناسهٔ قبلی ${type?.fa} این واحد ($previous) با $billId جایگزین می‌شود.", color = MaterialTheme.colorScheme.error)
                else -> Hint("شناسهٔ $billId برای این واحد ذخیره می‌شود و قبض‌های بعدی خودکار ثبت می‌شوند.")
            }
        }
    }, confirmButton = {
        TextButton({
            val u = unit!!; val t = type!!
            close()
            if (billId == null || i.reason == InboxItem.Reason.AMBIGUOUS) nav.go("form:${u.id}:$t::${i.id}")
            else {
                val n = u.copy(ids = u.ids + (t to billId))
                val c = Engine.conflict(s, n)
                if (c != null) nav.message("این شناسه برای ${c.second} ثبت شده است") else { nav.update { Engine.saveUnit(it, n) }; nav.message("قبض برای ${u.name} ثبت شد") }
            }
        }, enabled = unit != null && type != null) { Text("ثبت") }
    }, dismissButton = { TextButton(close) { Text("انصراف") } })
}

@Composable
fun ChargesScreen(s: AppState, nav: Nav, today: LocalDate) {
    val toman = s.settings.toman
    var deleting by remember { mutableStateOf<Charge?>(null) }
    var amount by remember { mutableStateOf(s.settings.monthlyCharge.takeIf { it > 0 }) }
    Page("شارژ ماهانه", nav) {
        Panel {
            MoneyField(amount, { amount = it }, "شارژ هر واحد در ماه", toman, help = "خالی یا صفر یعنی خاموش. مبلغ جداگانهٔ هر واحد در ویرایش همان واحد است.")
            Button({
                nav.update { Engine.issueCharge(it.copy(settings = it.settings.copy(monthlyCharge = amount ?: 0)), today) }
                nav.message(if ((amount ?: 0) > 0) "شارژ از این پس اول هر ماه خودکار صادر می‌شود" else "شارژ ماهانه خاموش شد")
            }, enabled = (amount ?: 0) != s.settings.monthlyCharge) { Text("ذخیره") }
        }
        s.charges.sortedByDescending { it.ym }.forEach { c ->
            Section(Engine.chargeTitle(c.ym))
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("وصول ${Fa.money(c.shares.filterKeys { it in c.paid }.values.sum(), toman)} از ${Fa.money(c.shares.values.sum(), toman)}", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    TextButton({ deleting = c }) { Text("حذف", color = MaterialTheme.colorScheme.error) }
                }
                s.units.filter { it.id in c.shares }.forEach { u ->
                    CheckRow(u.name, Fa.money(c.shares.getValue(u.id), toman), u.id in c.paid) { nav.update { Engine.toggleCharge(it, c.id, u.id) } }
                }
            }
        }
    }
    deleting?.let { c ->
        val now = c.ym == Jalali.of(today).ym && s.settings.monthlyCharge > 0
        Confirm("حذف ${Engine.chargeTitle(c.ym)}", "ثبت پرداخت‌های این ماه هم پاک می‌شود." + if (now) " چون شارژ ماهانه روشن است، شارژ این ماه با مبلغ فعلی دوباره صادر می‌شود." else "", "حذف", { deleting = null }) {
            nav.update { Engine.issueCharge(it.copy(charges = it.charges - c), today) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(s: AppState, nav: Nav, smsGranted: Boolean) {
    val c = LocalContext.current
    val st = s.settings
    fun set(f: (Settings) -> Settings) = nav.update { it.copy(settings = f(it.settings)) }
    var name by remember { mutableStateOf(st.buildingName) }
    Page("تنظیمات", nav) {
        Panel {
            Text("تم برنامه", style = MaterialTheme.typography.titleMedium)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ThemeMode.entries.forEachIndexed { i, m ->
                    SegmentedButton(
                        st.theme == m, { set { it.copy(theme = m) } }, SegmentedButtonDefaults.itemShape(i, 3, RoundedCornerShape(12.dp)),
                        colors = SegmentedButtonDefaults.colors(activeContainerColor = ButtonBlue, activeContentColor = androidx.compose.ui.graphics.Color.White), icon = {},
                    ) { Text(m.fa, maxLines = 1) }
                }
            }
        }
        Panel {
            Field(name, { name = it; set { x -> x.copy(buildingName = it.trim().ifEmpty { "ساختمان من" }) } }, "نام ساختمان")
            Text("واحد پول"); Choice(listOf(true, false), st.toman, { if (it) "تومان" else "ریال" }) { v -> set { it.copy(toman = v) } }
        }
        Section("قبض‌های مشاع")
        Panel {
            Text("تقسیم بین واحدها")
            Choice(SplitMode.entries, st.split, { it.fa }) { v -> nav.update { Engine.resplit(it.copy(settings = it.settings.copy(split = v))) } }
            Hint("تغییر روش، قبض جاری مشاع را هم دوباره تقسیم می‌کند، مگر واحدی سهمش را داده باشد.")
        }
        Section("یادآوری")
        Panel {
            SwitchRow("یادآوری مهلت پرداخت", st.reminders) { v -> set { it.copy(reminders = v) } }
            if (st.reminders) { Text("شروع یادآوری"); Choice(listOf(1, 3, 5, 7), st.reminderDays, { Fa.digits("$it") + " روز مانده" }) { v -> set { it.copy(reminderDays = v) } } }
        }
        Section("پیامک")
        Panel {
            if (smsGranted) {
                Hint("پیامک‌های تازه خودکار بررسی می‌شوند.")
                OutlinedButton({ nav.rescan(true) }) { Text("بررسی دوبارهٔ یک سال اخیر") }
            } else {
                Text("اجازهٔ خواندن پیامک داده نشده است.")
                Button(nav.askSms) { Text("اجازه می‌دهم") }
                Hint("اگر گزینهٔ پیامک در تنظیمات گوشی خاکستری بود: در صفحهٔ اطلاعات برنامه، منوی سه‌نقطه را بزنید و «اجازهٔ تنظیمات محدودشده» را انتخاب کنید.")
            }
        }
        Section("پرداخت")
        Panel(onClick = { nav.go("payapp") }) {
            Text("برنامهٔ پرداخت")
            Hint(st.payApp?.let { p -> runCatching { c.packageManager.run { getApplicationLabel(getApplicationInfo(p, 0)).toString() } }.getOrNull() } ?: "انتخاب نشده")
        }
        Hint("Ghabz نسخهٔ ${Fa.digits(BuildConfig.VERSION_NAME)}")
    }
}

@Composable
fun BackupScreen(nav: Nav, today: LocalDate) {
    val c = LocalContext.current
    var restore by remember { mutableStateOf<World?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching { c.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(Store.encode(Store.world.value).encodeToByteArray()) } }
            .onSuccess { nav.message("پشتیبان ذخیره شد") }.onFailure { nav.message("پشتیبان ذخیره نشد") }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { Store.decode(c.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }) }
            .onSuccess { restore = it }.onFailure { nav.message("این فایل پشتیبان Ghabz نیست") }
    }
    Page("پشتیبان و بازگردانی", nav) {
        Panel {
            Text("ذخیرهٔ پشتیبان", style = MaterialTheme.typography.titleMedium)
            Hint("همهٔ ساختمان‌ها، واحدها، شناسه‌ها، قبض‌ها و متن پیامک‌های قبض در یک فایل ذخیره می‌شود؛ جای امنی نگه دارید.")
            Button({ Jalali.of(today).let { save.launch("ghabz-backup-%d-%02d-%02d.json".format(java.util.Locale.US, it.y, it.m, it.d)) } }) { Text("ذخیرهٔ پشتیبان") }
        }
        Panel {
            Text("بازگردانی", style = MaterialTheme.typography.titleMedium)
            Hint("دادهٔ فعلی برنامه با محتوای فایل جایگزین می‌شود.")
            OutlinedButton({ open.launch(arrayOf("*/*")) }) { Text("انتخاب فایل") }
        }
    }
    restore?.let { r ->
        Confirm("بازگردانی پشتیبان", "${Fa.digits("${r.buildings.size}")} ساختمان، ${Fa.digits("${r.buildings.sumOf { it.state.units.size }}")} واحد و ${Fa.digits("${r.buildings.sumOf { it.state.bills.size }}")} قبض جای همهٔ داده‌های فعلی را می‌گیرند.", "بازگردانی", { restore = null }) {
            nav.world { r }; nav.message("پشتیبان بازگردانی شد")
        }
    }
}

@Composable
fun PayAppScreen(s: AppState, nav: Nav) {
    val c = LocalContext.current
    val apps = remember {
        c.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(c.packageManager).toString() }.filter { it.first != c.packageName }.distinctBy { it.first }.sortedBy { it.second }
    }
    var q by remember { mutableStateOf("") }
    Page("برنامهٔ پرداخت", nav) {
        Hint("برنامهٔ بانکی یا پرداختی را که با آن قبض می‌پردازید انتخاب کنید. دکمهٔ «پرداخت» شناسه‌ها را کپی و همین برنامه را باز می‌کند.")
        Field(q, { q = it }, "جستجو")
        Panel {
            apps.filter { q.isBlank() || it.second.contains(q.trim(), true) }.forEach { (p, l) ->
                Row(Modifier.fillMaxWidth().clickable { nav.update { it.copy(settings = it.settings.copy(payApp = p)) }; nav.message("$l انتخاب شد"); nav.back() }.padding(vertical = 12.dp)) {
                    Text(l, Modifier.weight(1f)); if (p == s.settings.payApp) Icon(Icons.Rounded.Check, "انتخاب‌شده")
                }
            }
        }
    }
}
