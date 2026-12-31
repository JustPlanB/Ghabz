package ir.ghabz.app

import ir.ghabz.app.core.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import android.graphics.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class)
class ScanTest {
    private val net = DigitNet(File("src/main/assets/digits.bin").readBytes())
    private fun img(b: Bitmap) = Img(b.width, b.height, IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) })

    /** عکس واقعی کاربر فقط بیرون از مخزن نگه داشته می‌شود: GHABZ_SCAN_IMAGE و GHABZ_SCAN_TRUTH */
    @Test fun privateSheet() {
        val f = System.getenv("GHABZ_SCAN_IMAGE"); assumeTrue(f != null)
        val t0 = System.currentTimeMillis(); val r = Scanner(net).scan(img(BitmapFactory.decodeFile(f!!)))
        val out = r.blocks.joinToString("\n") { b -> "${b.number ?: if (b.common) 0 else "?"} " + b.rows.joinToString(" ") { "${it.kind}:${it.digits}:${it.sure}" } }
        File(System.getenv("GHABZ_SCAN_TRUTH")!!).writeText("ms=${System.currentTimeMillis() - t0}\n$out\n")
    }

    private fun bill(rnd: kotlin.random.Random, type: Int): String { while (true) { val b = "${rnd.nextInt(1000, 9999)}${rnd.nextInt(1000000, 9999999)}$type"; return b + SmsParser.check(b) } }

    /** جدول ساختگی: دو ستون، ردیف‌های رنگی یا سفید، با چرخش کم مثل عکس دوربین */
    private fun sheet(seed: Int, colored: Boolean, tilt: Double, zero: Char): Pair<Bitmap, Map<Int, List<String>>> {
        val rnd = kotlin.random.Random(seed); val im = Bitmap.createBitmap(1400, 1000, Bitmap.Config.ARGB_8888); val g = Canvas(im); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        g.drawColor(Color.WHITE); g.rotate(tilt.toFloat(), 700f, 500f)
        fun rect(x: Int, y: Int, h: Int, c: Int, line: Boolean = false) { p.color = c; p.style = if (line) Paint.Style.STROKE else Paint.Style.FILL; g.drawRect(x.toFloat(), y.toFloat(), x + 620f, y + h.toFloat(), p); p.style = Paint.Style.FILL }
        p.typeface = Typeface.createFromFile("src/main/res/font/vazir_bold.ttf"); p.textAlign = Paint.Align.CENTER; p.textSize = 30f; val truth = HashMap<Int, List<String>>()
        fun text(s: String, cx: Int, cy: Int, c: Int) { p.color = c; g.drawText(s, cx.toFloat(), cy + 11f, p) }
        for (u in 1..6) {
            val x = if (u % 2 == 0) 720 else 60; val y = 40 + (2 - (u - 1) / 2) * 310
            val v = listOf(bill(rnd, 1), bill(rnd, 2), bill(rnd, 3), "${rnd.nextLong(1_000_000_000, 9_999_999_999)}"); truth[u] = v
            rect(x, y, 55, if (colored) Color.rgb(112, 48, 160) else Color.WHITE)
            text("واحد " + "$u".map { zero + (it - '0') }.joinToString(""), x + 330, y + 27, if (colored) Color.WHITE else Color.BLACK)
            val bg = listOf("#70D8F0", "#FFE599", "#F98A7A", "#2B3A8C").map(Color::parseColor)
            v.forEachIndexed { i, s ->
                val yy = y + 55 + i * 55; rect(x, yy, 55, if (colored) bg[i] else Color.WHITE); rect(x, yy, 55, Color.BLACK, true); g.drawLine(x + 400f, yy.toFloat(), x + 400f, yy + 55f, p)
                val c = if (colored && i == 3) Color.parseColor("#B8944A") else Color.BLACK
                text(s.map { zero + (it - '0') }.joinToString(""), x + 200, yy + 27, c); text(listOf("آب", "برق", "گاز", "کد پستی")[i], x + 500, yy + 27, c)
            }
        }
        return im to truth
    }

    @Test fun readsSheets() {
        for ((i, c) in listOf(Triple(true, 0.0, '۰'), Triple(false, 0.0, '۰'), Triple(true, 2.0, '٠'), Triple(false, -3.0, '۰')).withIndex()) {
            val (im, truth) = sheet(i, c.first, c.second, c.third)
            val r = Scanner(net).scan(img(im)); val got = r.blocks.associate { it.number to it.rows }
            assertEquals("حالت $i", truth.keys, got.keys)
            for ((u, v) in truth) { assertEquals("حالت $i واحد $u", v, got[u]!!.map { it.digits }); assertEquals(listOf(IdKind.WATER, IdKind.POWER, IdKind.GAS, IdKind.POSTAL), got[u]!!.map { it.kind }) }
        }
    }

    @Test fun lowQualityPhoto() {
        // کوچک و فشرده، مثل عکسی که با پیام‌رسان رسیده
        val (im, truth) = sheet(9, true, 1.0, '٠')
        val small = Bitmap.createScaledBitmap(im, 1000, 714, true); val o = java.io.ByteArrayOutputStream(); small.compress(Bitmap.CompressFormat.JPEG, 60, o)
        val rows = Scanner(net).scan(img(BitmapFactory.decodeByteArray(o.toByteArray(), 0, o.size()))).blocks.flatMap { b -> b.rows.map { b.number to it } }
        val all = truth.flatMap { (u, v) -> v.map { u to it } }.toSet(); val right = rows.count { (it.first to it.second.digits) in all }
        assertTrue("درست: $right از ${all.size}", right >= 21)
        // عددی که اشتباه خوانده شده نباید مطمئن اعلام شود
        assertTrue(rows.filter { (it.first to it.second.digits) !in all }.none { it.second.sure })
    }

    @Test fun photoFileToUnits() {
        // همان مسیری که عکس گالری یا دوربین طی می‌کند: فایل → خواندن → پیش‌نویس → ثبت
        val c = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        val (im, truth) = sheet(4, true, 0.0, '٠'); val f = File(c.cacheDir, "p.jpg"); f.outputStream().use { im.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        val s = AppState(); val d = ir.ghabz.app.ui.Scans.drafts(s, ir.ghabz.app.ui.Scans.read(c, ir.ghabz.app.ui.Scans.load(c, android.net.Uri.fromFile(f))), null)
        val next = Engine.applyScan(s, ir.ghabz.app.ui.collect(s, d).getOrThrow())
        for ((u, v) in truth) next.unit("u$u")!!.let { assertEquals(v, IdKind.entries.take(4).map(it::code)) }
    }

    @Test fun emptyImage() = assertTrue(Scanner(net).scan(Img(400, 300, IntArray(120000) { -1 })).blocks.isEmpty())
}
