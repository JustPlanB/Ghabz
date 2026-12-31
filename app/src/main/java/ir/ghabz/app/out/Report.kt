package ir.ghabz.app.out

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.TextUtils
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import ir.ghabz.app.R
import ir.ghabz.app.core.*
import java.io.File
import java.time.LocalDate

/** گزارش PDF با اندازهٔ A4؛ unitId خالی یعنی کل ساختمان */
object Report {
    private const val W = 595
    private const val H = 842
    private const val M = 40f

    fun write(c: Context, s: AppState, unitId: String?, today: LocalDate): File {
        val dir = File(c.cacheDir, "reports").apply { deleteRecursively(); mkdirs() }
        val out = File(dir, "ghabz-${Jalali.of(today).let { "%d-%02d-%02d".format(java.util.Locale.US, it.y, it.m, it.d) }}.pdf")
        val doc = PdfDocument()
        try {
            var page: PdfDocument.Page? = null
            draw(c, s, unitId, today) { n ->
                page?.let(doc::finishPage)
                doc.startPage(PdfDocument.PageInfo.Builder(W, H, n).create()).also { page = it }.canvas
            }
            page?.let(doc::finishPage)
            out.outputStream().use(doc::writeTo)
        } finally { doc.close() }
        return out
    }

    /** newPage برای هر صفحه یک بوم تازه می‌دهد */
    fun draw(c: Context, s: AppState, unitId: String?, today: LocalDate, newPage: (Int) -> Canvas) {
        Pages(c, newPage, "${s.settings.buildingName}، ${Fa.date(today)}").apply {
            if (unitId == null) building(s, today) else unit(s, s.unit(unitId)!!, today, true)
        }
    }

    fun share(c: Context, f: File) {
        val uri = FileProvider.getUriForFile(c, "${c.packageName}.files", f)
        c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/pdf")
            .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "ارسال گزارش"))
    }

    private class Pages(c: Context, val next: (Int) -> Canvas, val header: String) {
        val regular: Typeface = ResourcesCompat.getFont(c, R.font.vazir_regular)!!
        val bold: Typeface = ResourcesCompat.getFont(c, R.font.vazir_bold)!!
        var n = 0
        var y = 0f
        lateinit var canvas: Canvas

        init { newPage() }

        fun paint(size: Float, b: Boolean = false, color: Int = 0xFF1B2233.toInt()) =
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; typeface = if (b) bold else regular; this.color = color; textAlign = Paint.Align.RIGHT }

        fun newPage() {
            canvas = next(++n)
            canvas.drawText(header, W - M, 44f, paint(10f, color = 0xFF667085.toInt()))
            canvas.drawText(Fa.digits("$n"), M + 10, 44f, paint(10f, color = 0xFF667085.toInt()))
            y = 72f
        }

        fun need(h: Float) { if (y + h > H - M) newPage() }

        fun title(t: String) { need(70f); canvas.drawText(t, W - M, y + 14, paint(17f, true)); y += 34 }
        fun line(t: String, b: Boolean = false) { need(20f); canvas.drawText(t, W - M, y + 10, paint(11f, b)); y += 20 }

        /** ستون‌ها از راست به چپ؛ وزن هر ستون سهم آن از عرض است */
        fun row(cells: List<String>, weights: List<Float>, head: Boolean = false) {
            need(24f)
            if (head) canvas.drawRect(M, y, W - M, y + 22, Paint().apply { color = 0xFFE8ECF4.toInt() })
            var x = W - M - 6
            val p = paint(9.5f, head)
            val unit = (W - 2 * M - 12) / weights.sum()
            cells.forEachIndexed { i, t ->
                val w = weights[i] * unit
                canvas.drawText(TextUtils.ellipsize(t, p, w - 6, TextUtils.TruncateAt.END).toString(), x, y + 15, p)
                x -= w
            }
            y += 22
            canvas.drawLine(M, y, W - M, y, Paint().apply { color = 0xFFD5DAE5.toInt(); strokeWidth = .6f })
        }

        fun building(s: AppState, today: LocalDate) {
            val t = s.settings.toman
            title("وضعیت قبض‌های ${s.settings.buildingName}")
            line("جمع قبض‌های پرداخت‌نشده: ${Fa.money(Engine.unpaidBills(s).sumOf { it.amount }, t)}", true)
            y += 8
            val w = listOf(2.2f, 1.7f, 1.7f, 1.7f, 1.7f, 2.2f)
            val head = listOf("واحد") + BillType.entries.map { it.fa } + "جمع بدهی"
            row(head, w, true)
            for (u in s.allUnits.sortedBy { if (it.isCommon) Int.MAX_VALUE else it.number ?: 999 }) {
                if (y + 24 > H - M) { newPage(); row(head, w, true) }
                row(listOf(u.name) + BillType.entries.map { ty ->
                    Engine.current(s, u.id, ty)?.let { b -> if (Engine.status(s, b, today) == Status.PAID) "پرداخت‌شده" else Fa.num(if (t) b.amount / 10 else b.amount) } ?: "-"
                } + Fa.num(Engine.debt(s, u.id).let { if (t) it / 10 else it }), w)
            }
            y += 6
            line("مبلغ‌ها به ${if (t) "تومان" else "ریال"}. جمع بدهی هر واحد، سهم مشاع و شارژ را هم در بر دارد.")
            for (u in s.allUnits.sortedBy { if (it.isCommon) Int.MAX_VALUE else it.number ?: 999 }) if (Engine.debt(s, u.id) > 0) { y += 14; unit(s, u, today, false) }
        }

        fun unit(s: AppState, u: AptUnit, today: LocalDate, history: Boolean) {
            val t = s.settings.toman
            title(u.name + if (u.resident.isNotBlank()) "، ${u.resident}" else "")
            if (u.postal.isNotEmpty()) line("کد پستی: ${u.postal}")
            line("جمع بدهی: ${Fa.money(Engine.debt(s, u.id), t)}", true)
            val w = listOf(1f, 1.9f, 1.7f, 1.8f, 1.8f, 1.4f)
            val bills = if (history) s.bills.filter { it.unitId == u.id }.sortedByDescending { it.at }.take(48) else Engine.ownBills(s, u.id)
            if (bills.isNotEmpty()) row(listOf("قبض", "مبلغ", "مهلت", "شناسه قبض", "شناسه پرداخت", "وضعیت"), w, true)
            for (b in bills) row(listOf(
                b.type.fa, Fa.money(b.amount, t), b.due?.let(Fa::date) ?: "-", b.billId ?: "-", b.payId ?: "-",
                when (Engine.status(s, b, today)) { Status.CARRIED -> "منتقل‌شده"; Status.OVERDUE -> "معوق"; Status.PAID -> "پرداخت‌شده"; Status.DUE -> "پرداخت‌نشده" },
            ), w)
            if (!u.isCommon) {
                Engine.openShares(s, u.id).forEach { (b, a) -> line("سهم قبض ${b.type.fa} مشاع: ${Fa.money(a, t)}") }
                Engine.openCharges(s, u.id).forEach { (c, a) -> line("${Engine.chargeTitle(c.ym)}: ${Fa.money(a, t)}") }
            }
        }
    }
}
