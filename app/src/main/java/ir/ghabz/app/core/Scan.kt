package ir.ghabz.app.core

import kotlin.math.*

/** تصویر سادهٔ ARGB تا کل اسکن بدون اندروید تست شود */
class Img(val w: Int, val h: Int, val px: IntArray) {
    fun lum() = FloatArray(px.size) { val p = px[it]; .299f * (p shr 16 and 255) + .587f * (p shr 8 and 255) + .114f * (p and 255) }

    /** چرخش حول مرکز؛ اندازه ثابت می‌ماند */
    fun rotated(rad: Double): Img {
        val c = cos(rad); val s = sin(rad); val out = IntArray(px.size)
        for (y in 0 until h) for (x in 0 until w) {
            val dx = x - w / 2.0; val dy = y - h / 2.0
            val sx = (c * dx + s * dy + w / 2.0).coerceIn(0.0, w - 1.001); val sy = (-s * dx + c * dy + h / 2.0).coerceIn(0.0, h - 1.001)
            val x0 = sx.toInt(); val y0 = sy.toInt(); val fx = sx - x0; val fy = sy - y0; val i = y0 * w + x0
            val i1 = min(i + 1, px.size - 1); val i2 = min(i + w, px.size - 1); val i3 = min(i + w + 1, px.size - 1)
            var v = 255 shl 24
            for (sh in intArrayOf(16, 8, 0)) {
                fun ch(k: Int) = (px[k] shr sh and 255).toDouble()
                v = v or (((ch(i) * (1 - fx) + ch(i1) * fx) * (1 - fy) + (ch(i2) * (1 - fx) + ch(i3) * fx) * fy).toInt() shl sh)
            }
            out[y * w + x] = v
        }
        return Img(w, h, out)
    }

    fun quarter(): Img { val o = IntArray(px.size); for (y in 0 until h) for (x in 0 until w) o[x * h + (h - 1 - y)] = px[y * w + x]; return Img(h, w, o) }
}

data class Box(val x0: Int, val y0: Int, val x1: Int, val y1: Int) {
    val w get() = x1 - x0; val h get() = y1 - y0
    val cx get() = (x0 + x1) / 2f; val cy get() = (y0 + y1) / 2f
}

/** sure=false یعنی کاربر باید با عکس مقایسه کند */
data class ScanRow(val kind: IdKind?, val digits: String, val sure: Boolean, val box: Box)
data class ScanBlock(val number: Int?, val common: Boolean, val rows: List<ScanRow>)
data class ScanResult(val image: Img, val blocks: List<ScanBlock>)

/** شبکهٔ کوچک رقم‌خوان؛ ساخته‌شده با tools/digits. خروجی: ۰-۹ لاتین، ۱۰-۱۹ فارسی/عربی، ۲۰ غیررقم */
class DigitNet(bytes: ByteArray) {
    private val p = FloatArray(bytes.size / 2) { half((bytes[2 * it].toInt() and 255 shl 8) or (bytes[2 * it + 1].toInt() and 255)) }
    init { require(p.size == 30757) }

    private fun half(h: Int): Float {
        val e = h shr 10 and 31; val m = h and 1023; val s = if (h shr 15 == 1) -1f else 1f
        return if (e == 0) s * m * 2f.pow(-24) else s * (1 + m / 1024f) * 2f.pow(e - 15)
    }

    private fun conv(x: FloatArray, ci: Int, n: Int, co: Int, k: Int, at: Int): FloatArray {
        val o = n - k + 1; val out = FloatArray(co * o * o); val bias = at + co * ci * k * k
        for (c in 0 until co) for (y in 0 until o) for (z in 0 until o) {
            var v = p[bias + c]
            for (i in 0 until ci) for (a in 0 until k) { val w = at + ((c * ci + i) * k + a) * k; val q = (i * n + y + a) * n + z; for (b in 0 until k) v += p[w + b] * x[q + b] }
            out[(c * o + y) * o + z] = max(0f, v)
        }
        return out
    }

    private fun pool(x: FloatArray, c: Int, n: Int): FloatArray {
        val o = n / 2; return FloatArray(c * o * o) { val i = it / (o * o); val y = it / o % o; val z = it % o; val q = (i * n + 2 * y) * n + 2 * z; max(max(x[q], x[q + 1]), max(x[q + n], x[q + n + 1])) }
    }

    private fun fc(x: FloatArray, o: Int, at: Int) = FloatArray(o) { var v = p[at + o * x.size + it]; for (i in x.indices) v += p[at + it * x.size + i] * x[i]; v }

    /** لگاریتم احتمال هر کلاس */
    fun run(g: FloatArray): FloatArray {
        var at = 0
        var x = pool(conv(g, 1, 24, 12, 3, at), 12, 22); at += 12 * 9 + 12
        x = pool(conv(x, 12, 11, 24, 4, at), 24, 8); at += 24 * 12 * 16 + 24
        x = fc(x, 64, at); for (i in x.indices) x[i] = max(0f, x[i]); at += 64 * 384 + 64
        x = fc(x, 21, at)
        val m = x.max(); val z = ln(x.sumOf { exp((it - m).toDouble()) }).toFloat() + m
        return FloatArray(21) { x[it] - z }
    }
}

class Scanner(private val net: DigitNet) {
    private class Glyph(val box: Box, val lp: FloatArray)
    private class Line(val comps: List<Box>, val box: Box, val dark: Boolean)
    private class Num(val digits: String, val conf: Float, val glyphs: List<Glyph>, val box: Box, val bg: Int, val score: Float, val fixed: Boolean)

    fun scan(src: Img): ScanResult {
        var img = src
        var page = Page(img)
        if (page.nums.size < 2) for (turn in 1..3) {
            img = img.quarter(); val p = Page(img); if (p.nums.size > page.nums.size) page = p
        }
        page.slope()?.takeIf { abs(it) > .006 }?.let { val p = Page(page.img.rotated(-atan(it))); if (p.nums.size >= page.nums.size) page = p }
        return ScanResult(page.img, page.blocks())
    }

    private inner class Page(val img: Img) {
        val w = img.w; val h = img.h
        val lum = img.lum()
        val lines: List<Line>
        val nums: List<Num>

        init {
            val integ = DoubleArray((w + 1) * (h + 1))
            for (y in 0 until h) { var r = 0.0; for (x in 0 until w) { r += lum[y * w + x]; integ[(y + 1) * (w + 1) + x + 1] = integ[y * (w + 1) + x + 1] + r } }
            val r = max(12, max(w, h) / 75)
            fun mask(dark: Boolean) = BooleanArray(w * h) { i ->
                val x = i % w; val y = i / w
                val x0 = max(0, x - r); val x1 = min(w, x + r + 1); val y0 = max(0, y - r); val y1 = min(h, y + r + 1)
                val m = (integ[y1 * (w + 1) + x1] - integ[y0 * (w + 1) + x1] - integ[y1 * (w + 1) + x0] + integ[y0 * (w + 1) + x0]) / ((x1 - x0) * (y1 - y0))
                if (dark) lum[i] < m - 16 else lum[i] > m + 16
            }
            lines = listOf(true, false).flatMap { d -> group(components(mask(d)), d) }
            val all = lines.filter { it.comps.size >= 5 }.mapNotNull(::read).sortedByDescending { it.score }
            // دو ماسک تیره و روشن ممکن است یک عدد را دو بار بدهند
            val keep = ArrayList<Num>()
            for (n in all) if (keep.none { k -> abs(k.box.cy - n.box.cy) < k.box.h * .6f && min(k.box.x1, n.box.x1) > max(k.box.x0, n.box.x0) }) keep += n
            nums = keep
        }

        private fun components(m: BooleanArray): List<Box> {
            val out = ArrayList<Box>(); val st = IntArray(w * h); val hMax = h / 10
            for (s in m.indices) if (m[s]) {
                var n = 0; st[n++] = s; m[s] = false
                var x0 = w; var x1 = 0; var y0 = h; var y1 = 0; var area = 0
                while (n > 0) {
                    val i = st[--n]; val x = i % w; val y = i / w; area++
                    x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y)
                    for (dy in -1..1) for (dx in -1..1) { val a = x + dx; val b = y + dy; if (a in 0 until w && b in 0 until h) { val j = b * w + a; if (m[j]) { m[j] = false; st[n++] = j } } }
                }
                val b = Box(x0, y0, x1 + 1, y1 + 1)
                if (area >= 5 && b.h in 2..hMax && b.w <= hMax * 2) out += b
            }
            return out
        }

        /** نویسه‌های هم‌ردیف و نزدیک به هم؛ از نویسه‌های بلند شروع می‌شود تا صفرِ نقطه‌ای هم به ردیفش بپیوندد */
        private fun group(cs: List<Box>, dark: Boolean): List<Line> {
            val s = cs.sortedBy { it.x0 }; val used = BooleanArray(s.size); val out = ArrayList<Line>()
            val widest = s.maxOfOrNull { it.w } ?: 0
            for (seed in s.indices.sortedByDescending { s[it].h }) {
                val b = s[seed]
                if (used[seed] || b.h < 8 || b.w > 3.5 * b.h) continue
                val hh = b.h.toFloat(); val got = arrayListOf(seed); used[seed] = true
                for (dir in intArrayOf(1, -1)) {
                    var edge = if (dir > 0) b.x1.toFloat() else b.x0.toFloat(); var cy = b.cy; var i = seed + dir
                    while (i in s.indices) {
                        val c = s[i]
                        if (dir > 0 && c.x0 > edge + .95f * hh || dir < 0 && c.x0 + widest < edge - .95f * hh) break
                        val gap = if (dir > 0) c.x0 - edge else edge - c.x1
                        val tol = hh * if (c.h > .6f * hh) .3f else .55f
                        if (!used[i] && gap < .95f * hh && gap > -.6f * hh && c.h > .1f * hh && abs(c.cy - cy) < tol && c.w < 3.5f * hh) {
                            used[i] = true; got += i
                            edge = if (dir > 0) max(edge, c.x1.toFloat()) else min(edge, c.x0.toFloat())
                            if (c.h > .6f * hh) cy = c.cy
                        }
                        i += dir
                    }
                }
                val l = got.map { s[it] }.sortedBy { it.x0 }
                out += Line(l, bound(l), dark)
            }
            return out
        }

        private fun bound(l: List<Box>) = Box(l.minOf { it.x0 }, l.minOf { it.y0 }, l.maxOf { it.x1 }, l.maxOf { it.y1 })

        /** برش دقیق‌تر یک ردیف: شدت جوهر ۰ تا ۱، نویسه‌ها و رنگ زمینه */
        private inner class Strip(l: Line) {
            private val H = l.box.h
            val ox = max(0, l.box.x0 - H / 3); val oy = max(0, l.box.y0 - max(2, H / 10))
            val sw = min(w, l.box.x1 + H / 3) - ox; val sh = min(h, l.box.y1 + max(2, H / 10)) - oy
            val soft: FloatArray; val lab = IntArray(sw * sh); val boxes = ArrayList<Box>(); val ids = ArrayList<Int>(); val bg: Int
            init {
                val v = FloatArray(sw * sh) { lum[(oy + it / sw) * w + ox + it % sw] }
                val hist = IntArray(256); v.forEach { hist[it.toInt().coerceIn(0, 255)]++ }
                val total = v.size.toDouble(); val sum = hist.indices.sumOf { it * hist[it].toDouble() }
                var c = 0.0; var m = 0.0; var best = -1.0; var t = 127
                for (i in 0..255) { c += hist[i]; m += i * hist[i].toDouble(); if (c > 0 && c < total) { val q = (sum * c / total - m).pow(2) / (c * (total - c)); if (q > best) { best = q; t = i } } }
                var a = 0.0; var an = 0; var b = 0.0; var bn = 0
                val isInk = { x: Float -> if (l.dark) x.toInt() <= t else x.toInt() > t }
                var rr = 0L; var gg = 0L; var bb = 0L
                v.forEachIndexed { i, x -> if (isInk(x)) { a += x; an++ } else { b += x; bn++; val p = img.px[(oy + i / sw) * w + ox + i % sw]; rr += p shr 16 and 255; gg += p shr 8 and 255; bb += p and 255 } }
                val fg = (a / max(1, an)).toFloat(); val back = (b / max(1, bn)).toFloat()
                bg = if (bn == 0) 0 else ((rr / bn).toInt() shl 16) or ((gg / bn).toInt() shl 8) or (bb / bn).toInt()
                soft = FloatArray(v.size) { ((v[it] - back) / (if (abs(fg - back) < 1) 1f else fg - back)).coerceIn(0f, 1f) }
                var id = 0; val st = IntArray(v.size)
                for (s in v.indices) if (lab[s] == 0 && isInk(v[s])) {
                    id++; var n = 0; st[n++] = s; lab[s] = id; var x0 = sw; var x1 = 0; var y0 = sh; var y1 = 0
                    while (n > 0) { val i = st[--n]; val x = i % sw; val y = i / sw; x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y)
                        for (dy in -1..1) for (dx in -1..1) { val p = x + dx; val q = y + dy; if (p in 0 until sw && q in 0 until sh) { val j = q * sw + p; if (lab[j] == 0 && isInk(v[j])) { lab[j] = id; st[n++] = j } } } }
                    val q = Box(x0, y0, x1 + 1, y1 + 1)
                    val cx = q.cx + ox; val cy = q.cy + oy
                    // خط جدول و تکه‌های ردیف‌های کناری کنار گذاشته می‌شوند
                    if (q.h >= .12 * H && q.w * q.h >= .012 * H * H && q.w < 3.5 * H && cx > l.box.x0 - 2 && cx < l.box.x1 + 2 && cy > l.box.y0 && cy < l.box.y1) { boxes += q; ids += id }
                }
                val o = boxes.indices.sortedBy { boxes[it].cx }; val bs = o.map { boxes[it] }; val ii = o.map { ids[it] }
                boxes.clear(); boxes += bs; ids.clear(); ids += ii
            }

            /** همان نرمال‌سازی gen.py: ارتفاع کل ردیف به ۲۰ پیکسل، نویسه در وسط افقی */
            fun glyphs(range: IntRange): List<Glyph> {
                val y0 = range.minOf { boxes[it].y0 }; val y1 = range.maxOf { boxes[it].y1 }; val sc = (y1 - y0) / 20f
                return range.map { k ->
                    val b = boxes[k]; val g = FloatArray(576)
                    for (yy in 0 until 72) { val y = floor((y0 + y1) / 2f + ((yy + .5f) / 3 - 12) * sc).toInt(); if (y < max(0, y0 - 1) || y >= min(sh, y1 + 1)) continue
                        for (xx in 0 until 72) { val x = floor(b.cx + ((xx + .5f) / 3 - 12) * sc).toInt(); if (x < max(0, b.x0 - 1) || x >= min(sw, b.x1 + 1)) continue
                            val i = y * sw + x; if (lab[i] == 0 || lab[i] == ids[k]) g[yy / 3 * 24 + xx / 3] += soft[i] / 9 } }
                    Glyph(Box(b.x0 + ox, b.y0 + oy, b.x1 + ox, b.y1 + oy), net.run(g))
                }
            }
        }

        private fun read(l: Line): Num? {
            val s = Strip(l); if (s.boxes.size !in 5..20) return null
            val g = s.glyphs(s.boxes.indices)
            if (g.count { it.lp[20] > ln(.5f) } * 5 > g.size) return null
            fun total(o: Int) = g.sumOf { q -> (0..9).maxOf { q.lp[o + it] }.toDouble() }
            val o = if (total(0) > total(10)) 0 else 10
            val p = g.map { q -> val z = ln((0..9).sumOf { exp(q.lp[o + it].toDouble()) }).toFloat(); FloatArray(10) { q.lp[o + it] - z } }
            var d = p.joinToString("") { q -> q.indices.maxBy { q[it] }.toString() }
            var conf = p.minOf { exp(it.max()) }
            val mean = g.map { q -> (0..9).maxOf { q.lp[o + it] } }.average().toFloat()
            if (mean < -1.6f) return null
            var fixed = false
            if (d.length >= 11 && !SmsParser.validBillId(d)) {
                // اگر رقم کنترل نخواند و فقط یک رقم مردد باشد، حدس دومش امتحان می‌شود؛ باز هم کاربر باید تأیید کند
                p.indices.flatMap { i -> val top = p[i].max(); (0..9).map { Triple(i, it, top - p[i][it]) } }.filter { it.third > 0 && it.third < 2.5f }.sortedBy { it.third }
                    .firstOrNull { (i, c, _) -> SmsParser.validBillId(d.replaceRange(i, i + 1, "$c")) }?.let { (i, c, _) -> d = d.replaceRange(i, i + 1, "$c"); fixed = true; conf = 0f }
            }
            return Num(d, conf, g, Box(s.boxes.first().x0 + s.ox, s.boxes.minOf { it.y0 } + s.oy, s.boxes.last().x1 + s.ox, s.boxes.maxOf { it.y1 } + s.oy), s.bg, mean, fixed)
        }

        fun slope(): Double? {
            val a = nums.filter { it.glyphs.size >= 8 }.mapNotNull { n ->
                val t = n.glyphs.map { it.box }.filter { it.h > .6f * n.box.h }; if (t.size < 4) return@mapNotNull null
                val mx = t.map { it.cx }.average(); val my = t.map { it.cy }.average()
                t.sumOf { (it.cx - mx) * (it.cy - my) } / t.sumOf { (it.cx - mx).pow(2) }
            }.sorted()
            return a.getOrNull(a.size / 2)
        }

        private fun rgbDist(a: Int, b: Int) = sqrt(intArrayOf(16, 8, 0).sumOf { ((a shr it and 255) - (b shr it and 255)).toDouble().pow(2) })

        private fun kinds(): Map<Num, IdKind?> {
            val sure = nums.associateWith { n ->
                val d = n.digits
                when {
                    d.length >= 11 && SmsParser.validBillId(d) -> BillType.entries.find { it.serviceDigit == d[d.length - 2] }?.let { IdKind.of(it) }
                    d.length == 10 && d[0] != '0' -> IdKind.POSTAL
                    d.length == 11 && d[0] == '0' && d[1] in '1'..'8' || d.length == 8 && d[0] in '1'..'8' -> IdKind.PHONE
                    else -> null
                }
            }
            // جدول رنگی: رنگ زمینهٔ ردیف‌های شناخته‌شده، نوع ردیف‌های ناشناخته را معلوم می‌کند
            val color = sure.entries.filter { it.value != null }.groupBy({ it.value!! }, { it.key.bg }).mapValues { (_, v) -> v.minBy { a -> v.sumOf { rgbDist(a, it) } } }
            return sure.mapValues { (n, k) ->
                k ?: color.entries.sortedBy { rgbDist(it.value, n.bg) }.let { o -> o.firstOrNull()?.takeIf { rgbDist(it.value, n.bg) < 45 && (o.size == 1 || rgbDist(o[1].value, n.bg) > 2 * rgbDist(it.value, n.bg) + 20) && o.size > 1 }?.key }
            }
        }

        fun blocks(): List<ScanBlock> {
            val kind = kinds()
            val cols = ArrayList<MutableList<Num>>()
            for (n in nums.sortedBy { it.box.y0 }) (cols.find { c -> c.any { abs(it.box.cx - n.box.cx) < .45f * max(it.box.w, n.box.w) } } ?: ArrayList<Num>().also { cols += it }) += n
            val pitch = cols.flatMap { c -> c.zipWithNext { a, b -> b.box.cy - a.box.cy } }.sorted().let { it.getOrNull(it.size / 2) } ?: 0f
            val raw = ArrayList<List<Num>>()
            for (c in cols) {
                var cur = ArrayList<Num>()
                for (n in c) {
                    if (cur.isNotEmpty() && (kind[n] != null && cur.any { kind[it] == kind[n] } || n.box.cy - cur.last().box.cy > 1.6f * pitch)) { raw += cur; cur = ArrayList() }
                    cur += n
                }
                raw += cur
            }
            val out = raw.map { b -> header(b) to b }.sortedWith(compareBy({ it.second[0].box.y0 / (4 * it.second[0].box.h + 1) }, { -it.second[0].box.x0 }))
            val none = out.count { it.first == null }
            return out.map { (n, b) ->
                ScanBlock(n, n == null && none == 1 && out.size > 1, b.map {
                    val k = kind[it]
                    val ok = if (k?.bill != null && k != IdKind.PHONE) SmsParser.validBillId(it.digits) && it.conf > .6f else k != null && it.conf > .8f
                    ScanRow(k, it.digits, ok, it.box)
                })
            }
        }

        /** شمارهٔ واحد از نوشتهٔ بالای هر دسته، مثل «واحد ۱۲» */
        private fun header(b: List<Num>): Int? {
            val f = b[0].box
            val above = nums.filter { it.box.y1 < f.y0 && it.box.x1 > f.x0 - 1.3f * f.w && it.box.x0 < f.x1 + 1.3f * f.w }.maxOfOrNull { it.box.y1 }?.toFloat() ?: (f.y0 - 7f * f.h)
            val right = nums.filter { it.box.x0 > f.x1 && abs(it.box.cy - f.cy) < 2 * f.h }.minOfOrNull { it.box.x0 }?.toFloat() ?: w.toFloat()
            val near = lines.filter { it.box.h > .55f * f.h && it.box.cy > above + .4f * f.h && it.box.y1 < f.cy - .4f * f.h && it.box.cx > f.x0 - f.h && it.box.cx < min(right, f.x1 + 1.3f * f.w) }
                .sortedByDescending { it.box.cy }
            // فقط نزدیک‌ترین نوشتهٔ بالای دسته؛ تکه‌های جداماندهٔ یک سطر (مثل «و» در «واحد») به هم وصل می‌شوند
            return listOf(false, true).mapNotNull { d ->
                val n = near.filter { it.dark == d }; if (n.isEmpty()) return@mapNotNull null
                val big = n.filter { it.box.cy > n[0].box.cy - 1.3f * n[0].box.h }.maxBy { it.box.w }
                // نقطه‌ها و صفرهای همان سطر هم باید باشند
                val c = lines.filter { it.dark == d && abs(it.box.cy - big.box.cy) < .5f * big.box.h && it.box.h < 1.8f * big.box.h && it.box.x0 > big.box.x0 - 1.2f * big.box.h && it.box.x1 < big.box.x1 + 1.2f * big.box.h }.flatMap { it.comps }.sortedBy { it.x0 }
                Line(c, bound(c), d)
            }.sortedByDescending { it.box.w }.firstNotNullOfOrNull(::unitNumber)
        }

        private fun unitNumber(l: Line): Int? {
            val s = Strip(l); val b = s.boxes; val n = b.size
            if (n == 0 || n > 30) return null
            fun value(r: IntRange): Int? {
                val g = s.glyphs(r); val o = if (g.sumOf { q -> (0..9).maxOf { q.lp[it] }.toDouble() } > g.sumOf { q -> (10..19).maxOf { q.lp[it] }.toDouble() }) 0 else 10
                if (g.any { q -> (0..9).maxOf { q.lp[o + it] } < ln(.45f) }) return null
                return g.joinToString("") { q -> (0..9).maxBy { q.lp[o + it] }.toString() }.toInt().takeIf { it > 0 }
            }
            if (n <= 3) value(0 until n)?.let { return it }
            fun gap(i: Int) = b[i + 1].x0 - b.subList(0, i + 1).maxOf { it.x1 }
            val left = (1..3).filter { it < n }.map { Triple(0 until it, gap(it - 1), (1 until it).maxOfOrNull { j -> gap(j - 1) } ?: 0) }
            return left.filter { (_, g, inner) -> g > .24f * l.box.h && g > 1.25f * inner }.sortedByDescending { it.second }.firstNotNullOfOrNull { value(it.first) }
        }
    }
}

/** بهترین حدس از عددهای یک عکس برای یک قبض مشخص؛ sure=false یعنی کاربر باید انتخاب یا مقایسه کند */
data class BillScan(val id: ScanRow?, val payId: ScanRow?, val amount: Long?, val all: List<ScanRow>) {
    companion object {
        fun of(r: ScanResult, type: BillType): BillScan {
            val rows = r.blocks.flatMap { it.rows }.distinctBy { it.digits }
            val valid = rows.filter { SmsParser.validBillId(it.digits) && it.digits.trimStart('0').let { d -> d[d.length - 2] } == type.serviceDigit }
            // جفت شناسهٔ قبض و پرداخت سه رقم کنترل هم‌خوان دارد و اشتباه گرفتنش بسیار بعید است
            for (b in valid) for (p in rows) if (p !== b && SmsParser.validPayId(p.digits, b.digits)) return BillScan(b, p, SmsParser.amountOfPayId(p.digits), rows)
            val kind = IdKind.of(type)
            val id = valid.maxByOrNull { it.digits.length } ?: rows.firstOrNull { it.kind == kind } ?: rows.singleOrNull()
            return BillScan(id, null, null, rows)
        }
    }
}
