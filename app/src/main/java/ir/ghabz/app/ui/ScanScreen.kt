package ir.ghabz.app.ui

import android.content.Context
import android.graphics.*
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import ir.ghabz.app.core.*
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.max

/** ردیف قابل ویرایش در صفحهٔ بازبینی */
class DraftRow(kind: IdKind?, digits: String, val sure: Boolean, val crop: Bitmap?) {
    val read = digits
    var kind by mutableStateOf(kind)
    var text by mutableStateOf(digits)
}
class DraftBlock(unitId: String?, val rows: List<DraftRow>) { var unitId by mutableStateOf(unitId) }

object Scans {
    private const val MAX = 2400

    fun load(c: Context, uri: Uri): Bitmap {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        c.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, o) }
        val big = max(o.outWidth, o.outHeight); require(big > 0)
        val b = c.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = Integer.highestOneBit(max(1, big / MAX)) }) }!!
        val turn = runCatching { c.contentResolver.openInputStream(uri)!!.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) } }.getOrDefault(1)
        val k = (MAX.toFloat() / max(b.width, b.height)).coerceAtMost(1f)
        val m = Matrix().apply { postScale(k, k); postRotate(when (turn) { 3 -> 180f; 6 -> 90f; 8 -> 270f; else -> 0f }) }
        return Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
    }

    fun read(c: Context, b: Bitmap): ScanResult {
        val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        return Scanner(DigitNet(c.assets.open("digits.bin").use { it.readBytes() })).scan(Img(b.width, b.height, px))
    }

    fun crop(i: Img, b: ir.ghabz.app.core.Box): Bitmap {
        val m = b.h / 3; val x = max(0, b.x0 - m); val y = max(0, b.y0 - m)
        val w = minOf(i.w, b.x1 + m) - x; val h = minOf(i.h, b.y1 + m) - y
        return Bitmap.createBitmap(i.px, y * i.w + x, i.w, w, h, Bitmap.Config.ARGB_8888)
    }

    /** دسته‌ها به واحدی با همان شماره وصل می‌شوند؛ اگر صفحه از یک واحد باز شده باشد تنها دسته مال همان است */
    fun drafts(s: AppState, r: ScanResult, only: AptUnit?): List<DraftBlock> = r.blocks.map { b ->
        val id = if (only != null) only.id.takeIf { r.blocks.size == 1 || (if (only.isCommon) b.common else b.number == only.number) }
        else if (b.common) COMMON_ID.takeIf { !s.commonHidden } else b.number?.let { n -> s.units.singleOrNull { it.number == n }?.id }
        DraftBlock(id, b.rows.map { DraftRow(it.kind, it.digits, it.sure, crop(r.image, it.box)) })
    }
}

/** نتیجهٔ ثبت: خطا یا نگاشت نهایی */
fun collect(s: AppState, blocks: List<DraftBlock>): Result<Map<String, Map<IdKind, String>>> = runCatching {
    val out = LinkedHashMap<String, MutableMap<IdKind, String>>()
    for (b in blocks) {
        val u = b.unitId?.let(s::unit) ?: continue
        for (r in b.rows) {
            val v = SmsParser.cleanId(r.text); val k = r.kind
            if (v.isEmpty() || k == null) continue
            require(if (k == IdKind.POSTAL) v.length == 10 else v.length >= 5) { "${k.fa} ${u.name} کامل نیست" }
            require(out.getOrPut(u.id) { mutableMapOf() }.put(k, v) == null) { "برای ${u.name} دو ${k.fa} انتخاب شده است" }
        }
    }
    require(out.isNotEmpty()) { "واحدی انتخاب نشده است" }
    val next = Engine.applyScan(s, out)
    next.allUnits.forEach { u -> Engine.conflict(next, u)?.let { (t, w) -> error("شناسهٔ ${t.fa} ${u.name} با $w یکی است") } }
    out
}

/** دوربین یا گالری؛ خواندن عددها بیرون از نخ اصلی */
@Composable
private fun ScanButtons(nav: Nav, busy: Boolean, setBusy: (Boolean) -> Unit, done: (ScanResult) -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    fun start(uri: Uri) {
        setBusy(true)
        scope.launch {
            val r = withContext(Dispatchers.Default) { runCatching { Scans.read(c, Scans.load(c, uri)) } }
            File(c.cacheDir, "scan").deleteRecursively()
            setBusy(false)
            r.onSuccess(done).onFailure { nav.message("این عکس باز نشد") }
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(::start) }
    val shoot = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) photo?.let { start(Uri.parse(it)) } }
    fun camera() {
        val f = File(File(c.cacheDir, "scan").apply { mkdirs() }, "page.jpg")
        val uri = FileProvider.getUriForFile(c, "${c.packageName}.files", f); photo = uri.toString()
        runCatching { shoot.launch(uri) }.onFailure { nav.message("برنامهٔ دوربین پیدا نشد") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(::camera, enabled = !busy) { Icon(Icons.Rounded.PhotoCamera, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("عکس گرفتن") }
        OutlinedButton({ pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = !busy) { Icon(Icons.Rounded.Image, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("انتخاب از گالری") }
    }
}

@Composable
private fun Reading() = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { CircularProgressIndicator(Modifier.size(24.dp)); Text("در حال خواندن عددها") }

/** اسکن فقط برای یک قبض: شناسه، و اگر عکسِ خود قبض باشد شناسهٔ پرداخت و مبلغ */
@Composable
fun BillScanScreen(s: AppState, u: AptUnit, type: BillType, nav: Nav, initial: ScanResult? = null) {
    var found by remember { mutableStateOf(initial?.let { BillScan.of(it, type) }) }
    var image by remember { mutableStateOf(initial?.image) }
    var busy by remember { mutableStateOf(false) }
    var id by remember { mutableStateOf(found?.id?.digits ?: "") }
    var pay by remember { mutableStateOf(found?.payId?.digits ?: "") }
    var amount by remember { mutableStateOf(found?.amount) }
    var error by remember { mutableStateOf<String?>(null) }
    fun save() {
        val v = SmsParser.cleanId(id)
        error = if (v.length < 5) "شناسه را وارد یا انتخاب کنید" else Engine.conflict(s, u.copy(ids = u.ids + (type to v)))?.let { "این شناسه برای ${it.second} ثبت شده است" }
        if (error != null) return
        nav.update { Engine.saveScannedBill(it, u.id, type, v, SmsParser.cleanId(pay).ifEmpty { null }, amount, System.currentTimeMillis()) }
        nav.rescan(false)
        nav.message(if (amount != null) "قبض ${type.fa} ${u.name} ثبت شد" else "شناسهٔ ${type.fa} ${u.name} ثبت شد"); nav.back()
    }
    val f = found
    Page("اسکن ${type.fa} ${u.name}", nav, bottom = {
        if (f != null && f.all.isNotEmpty()) Surface(color = MaterialTheme.colorScheme.background) { Button(::save, Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) { Text("ثبت") } }
    }) {
        ScanButtons(nav, busy, { busy = it; if (it) found = null }) { r ->
            image = r.image; BillScan.of(r, type).let { found = it; id = it.id?.digits ?: ""; pay = it.payId?.digits ?: ""; amount = it.amount; error = null }
        }
        when {
            busy -> Reading()
            f == null -> Hint("از قبض ${type.fa} یا هر برگه‌ای که شناسه‌اش را دارد عکس بگیرید. اگر شناسهٔ پرداخت هم در عکس باشد، مبلغ هم خوانده و قبض ثبت می‌شود. عکس از گوشی بیرون نمی‌رود.")
            f.all.isEmpty() -> Text("شناسه‌ای در این عکس پیدا نشد. نزدیک‌تر و با نور بیشتر عکس بگیرید.")
            else -> {
                Panel {
                    f.id?.takeIf { it.digits == SmsParser.cleanId(id) }?.let { r -> image?.let { Crop(it, r.box) } }
                    val doubt = f.id != null && SmsParser.cleanId(id) == f.id.digits && !f.id.sure
                    Field(id, { id = it; error = null }, "شناسهٔ ${type.fa}", number = true, icon = { KindTile(IdKind.of(type), 32.dp) }, error = error ?: if (doubt) "مطمئن نیستم؛ با عکس مقایسه کنید" else null)
                    if (f.payId != null) {
                        image?.let { Crop(it, f.payId.box) }
                        Field(pay, { pay = it }, "شناسهٔ پرداخت", number = true)
                        MoneyField(amount, { amount = it }, "مبلغ", s.settings.toman, help = "از شناسهٔ پرداخت خوانده شده است")
                    }
                }
                if (f.all.size > 1) Panel {
                    Hint("اگر عدد درستی انتخاب نشده، از بین عددهای عکس انتخاب کنید:")
                    Choice(f.all, f.all.find { it.digits == SmsParser.cleanId(id) }, { it.digits }) { id = it.digits; error = null }
                }
            }
        }
    }
}

@Composable
private fun Crop(i: Img, b: ir.ghabz.app.core.Box) = Image(remember(i, b) { Scans.crop(i, b) }.asImageBitmap(), "عکس عدد", Modifier.height(30.dp).clip(RoundedCornerShape(4.dp)), contentScale = ContentScale.Fit)

@Composable
fun ScanScreen(s: AppState, only: AptUnit?, nav: Nav, initial: List<DraftBlock>? = null) {
    var blocks by remember { mutableStateOf(initial) }
    var busy by remember { mutableStateOf(false) }
    val b = blocks
    Page("اسکن شناسه‌ها", nav, bottom = {
        if (!b.isNullOrEmpty()) Surface(color = MaterialTheme.colorScheme.background) {
            Button({
                collect(s, b).onSuccess { m ->
                    nav.update { Engine.applyScan(it, m) }; nav.rescan(false)
                    nav.message("${Fa.digits("${m.values.sumOf { it.size }}")} شناسه برای ${Fa.digits("${m.size}")} واحد ثبت شد"); nav.back()
                }.onFailure { nav.message(it.message ?: "ثبت نشد") }
            }, Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) { Text("ثبت شناسه‌ها") }
        }
    }) {
        ScanButtons(nav, busy, { busy = it; if (it) blocks = null }) { blocks = Scans.drafts(s, it, only) }
        when {
            busy -> Reading()
            b == null -> Hint("یک عکس می‌تواند شناسه‌های همهٔ واحدها را داشته باشد؛ مثل جدولی که بالای هر دسته «واحد ۱۲» نوشته شده است. عکس را صاف، نزدیک و بدون سایه بگیرید. عکس از گوشی بیرون نمی‌رود.")
            b.isEmpty() -> Text("شناسه‌ای در این عکس پیدا نشد. نزدیک‌تر و با نور بیشتر عکس بگیرید.")
            else -> {
                val doubt = b.sumOf { x -> x.rows.count { !it.sure } }; val lost = b.count { it.unitId == null }
                Text("${Fa.digits("${b.sumOf { it.rows.size }}")} عدد در ${Fa.digits("${b.size}")} دسته پیدا شد. پیش از ثبت با عکس مقایسه کنید.")
                if (doubt > 0) Text("${Fa.digits("$doubt")} عدد مطمئن نیست و با رنگ قرمز مشخص شده است.", color = MaterialTheme.colorScheme.error)
                if (lost > 0) Text("واحد ${Fa.digits("$lost")} دسته معلوم نشد؛ تا انتخاب نکنید ثبت نمی‌شود.", color = MaterialTheme.colorScheme.error)
                b.forEach { BlockCard(s, it) }
            }
        }
    }
}

@Composable
private fun BlockCard(s: AppState, b: DraftBlock) = Panel {
    var open by remember { mutableStateOf(false) }
    val u = b.unitId?.let(s::unit)
    Box {
        TextButton({ open = true }, contentPadding = PaddingValues(0.dp)) {
            Text(u?.name ?: "انتخاب واحد", style = MaterialTheme.typography.titleMedium, color = if (u == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            Icon(Icons.Rounded.ArrowDropDown, "عوض کردن واحد")
        }
        DropdownMenu(open, { open = false }) {
            s.allUnits.sortedBy { if (it.isCommon) Int.MAX_VALUE else it.number ?: 999 }.forEach { x -> DropdownMenuItem({ Text(x.name) }, { b.unitId = x.id; open = false }) }
            DropdownMenuItem({ Text("ثبت نشود") }, { b.unitId = null; open = false })
        }
    }
    b.rows.forEach { r ->
        val k = r.kind
        if (k == null) { Hint("این عدد کدام است؟"); Choice(IdKind.entries, null as IdKind?, { it.fa }) { r.kind = it } }
        r.crop?.let { Image(it.asImageBitmap(), null, Modifier.height(30.dp).clip(RoundedCornerShape(4.dp)), contentScale = ContentScale.Fit) }
        val typed = SmsParser.cleanId(r.text)
        val valid = k?.bill != null && typed.length >= 11 && SmsParser.validBillId(typed)
        // پس از ویرایش، رقم کنترل دوباره سنجیده می‌شود
        val doubt = if (typed == r.read) !r.sure else k?.bill != null && k != IdKind.PHONE && !valid
        Field(r.text, { r.text = it }, k?.fa ?: "نوع نامعلوم", number = true, icon = k?.let { { KindTile(it, 32.dp) } }, error = if (doubt) "مطمئن نیستم؛ با عکس مقایسه کنید" else null)
    }
}
