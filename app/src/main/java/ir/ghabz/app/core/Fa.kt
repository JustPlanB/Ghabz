package ir.ghabz.app.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** ابزارهای متن فارسی و تاریخ شمسی */
object Fa {
    /** یکسان‌سازی: ارقام فارسی/عربی به لاتین، ی و ک عربی به فارسی، حذف نویسه‌های نامرئی */
    fun normalize(s: String): String = buildString(s.length) {
        for (c in s) when (c) {
            in '۰'..'۹' -> append('0' + (c - '۰'))
            in '٠'..'٩' -> append('0' + (c - '٠'))
            'ي', 'ى' -> append('ی')
            'ك' -> append('ک')
            'ة' -> append('ه')
            'أ', 'إ' -> append('ا')
            '٬' -> append(',')
            '٫' -> append('.')
            '\u200c', '\u00a0', '\u202f' -> append(' ')
            '\u200b', '\u200d', '\u200e', '\u200f', '\u2066', '\u2067', '\u2068', '\u2069', '\ufeff', 'ـ' -> {}
            in '\u202a'..'\u202e', in '\u064b'..'\u0652' -> {}
            '\r' -> {}
            else -> append(c)
        }
    }

    fun digits(s: String): String = buildString(s.length) {
        for (c in s) append(if (c in '0'..'9') '۰' + (c - '0') else c)
    }

    fun num(n: Long): String {
        val s = kotlin.math.abs(n).toString().reversed().chunked(3).joinToString("٬").reversed()
        return digits(if (n < 0) "−$s" else s)
    }

    /** مبلغ‌ها همه‌جا به ریال ذخیره می‌شوند */
    fun money(rial: Long, toman: Boolean): String =
        if (toman) num(rial / 10) + " تومان" else num(rial) + " ریال"

    fun dec(d: Double): String =
        if (d == d.toLong().toDouble()) num(d.toLong()) else digits("%.1f".format(java.util.Locale.US, d)).replace('.', '٫')

    val months = listOf(
        "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند",
    )

    fun date(d: LocalDate): String = Jalali.of(d).let { digits("${it.d} ${months[it.m - 1]} ${it.y}") }
    fun date(epochDay: Long): String = date(LocalDate.ofEpochDay(epochDay))
    fun dateOfMillis(ms: Long): String = date(localDate(ms))
    fun localDate(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
}

data class Jalali(val y: Int, val m: Int, val d: Int) {
    val ym get() = y * 100 + m

    fun toDate(): LocalDate {
        // نوروز هر سال از چرخهٔ ۲۸۲۰ ساله محاسبه می‌شود (برای سال‌های ۱۲۵۰ تا ۱۵۰۰ درست است)
        val dayOfYear = if (m <= 7) (m - 1) * 31 else 186 + (m - 7) * 30
        return LocalDate.ofEpochDay(newYear(y) + dayOfYear + d - 1)
    }

    companion object {
        private val breaks = intArrayOf(
            -61, 9, 38, 199, 426, 686, 756, 818, 1111, 1181, 1210,
            1635, 2060, 2097, 2192, 2262, 2324, 2394, 2456, 3178,
        )

        private fun newYear(jy: Int): Long {
            val gy = jy + 621
            var leapJ = -14
            var jp = breaks[0]
            var jump = 0
            for (i in 1 until breaks.size) {
                val jm = breaks[i]
                jump = jm - jp
                if (jy < jm) break
                leapJ += jump / 33 * 8 + jump % 33 / 4
                jp = jm
            }
            val n = jy - jp
            leapJ += n / 33 * 8 + (n % 33 + 3) / 4
            if (jump % 33 == 4 && jump - n == 4) leapJ += 1
            val leapG = gy / 4 - (gy / 100 + 1) * 3 / 4 - 150
            return LocalDate.of(gy, 3, 20 + leapJ - leapG).toEpochDay()
        }

        fun isLeap(y: Int) = newYear(y + 1) - newYear(y) == 366L
        fun monthLength(y: Int, m: Int) = if (m <= 6) 31 else if (m < 12 || isLeap(y)) 30 else 29

        fun of(date: LocalDate): Jalali {
            var y = date.year - 621
            if (date.toEpochDay() < newYear(y)) y--
            val n = (date.toEpochDay() - newYear(y)).toInt()
            return if (n < 186) Jalali(y, n / 31 + 1, n % 31 + 1)
            else Jalali(y, (n - 186) / 30 + 7, (n - 186) % 30 + 1)
        }

        /** تاریخ معتبر یا null؛ سال دو رقمی به ۱۴xx تبدیل می‌شود */
        fun parse(y: Int, m: Int, d: Int): LocalDate? {
            val yy = if (y < 100) 1400 + y else y
            if (yy !in 1390..1490 || m !in 1..12 || d < 1 || d > monthLength(yy, m)) return null
            return Jalali(yy, m, d).toDate()
        }

        fun parse(text: String): LocalDate? {
            val g = Regex("""^\s*(\d{2,4})\s*[/.\-]\s*(\d{1,2})\s*[/.\-]\s*(\d{1,2})\s*$""")
                .find(Fa.normalize(text))?.groupValues ?: return null
            return parse(g[1].toInt(), g[2].toInt(), g[3].toInt())
        }
    }
}
