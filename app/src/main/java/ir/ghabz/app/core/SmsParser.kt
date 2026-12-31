package ir.ghabz.app.core

import java.time.LocalDate

data class ParsedSms(
    val amount: Long?,
    val due: LocalDate?,
    val billId: String?,
    val payId: String?,
    val usage: Double?,
    val isPayment: Boolean,
    val looksLikeBill: Boolean,
    val typeGuess: BillType?,
)

/** ورودی همهٔ تابع‌ها متن نرمال‌شده با Fa.normalize است، مگر parse */
object SmsParser {
    private val run = Regex("""(?<![\d,])\d+(?![\d,]*\d)""")

    /** رقم کنترل مبنای ۱۱ با وزن‌های ۲ تا ۷ از راست */
    internal fun check(digits: String): Int {
        var w = 2
        var sum = 0
        for (c in digits.reversed()) { sum += (c - '0') * w; w = if (w == 7) 2 else w + 1 }
        val r = sum % 11
        return if (r < 2) 0 else 11 - r
    }

    fun validBillId(id: String): Boolean {
        val s = id.trimStart('0')
        return s.length in 6..13 && check(s.dropLast(1)) == s.last() - '0'
    }

    fun validPayId(payId: String, billId: String): Boolean {
        val p = payId.trimStart('0')
        val b = billId.trimStart('0')
        return p.length in 6..13 && check(p.dropLast(2)) == p[p.length - 2] - '0' &&
            check(b + p.dropLast(1)) == p.last() - '0'
    }

    /** مبلغ داخل شناسهٔ پرداخت: همه به‌جز پنج رقم آخر، به هزار ریال */
    fun amountOfPayId(payId: String): Long? =
        payId.trimStart('0').dropLast(5).takeIf { it.isNotEmpty() && it.length <= 8 }?.toLongOrNull()?.times(1000)

    private fun labelled(t: String, label: String): String? =
        Regex("""(?:$label)[^\d\n]{0,20}\n?[^\d\n]{0,6}(\d[\d \-]{4,20}\d)(?!\d)""").find(t)?.groupValues?.get(1)
            // اگر دو عدد با فاصله کنار هم بودند فقط اولی شناسه است
            ?.let { g -> g.split(' ').first().filter(Char::isDigit).takeIf { it.length >= 6 } ?: g.filter(Char::isDigit) }
            ?.takeIf { it.length in 6..18 }

    private fun ids(t: String): Pair<String?, String?> {
        val runs = run.findAll(t).map { it.value }.filter { it.trimStart('0').length in 6..13 }.distinct().toList()
        var b = labelled(t, """شناسه\s*ی?\s*قبض|ش\.?\s*قبض""")
        var p = labelled(t, """شناسه\s*ی?\s*پرداخت|ش\.?\s*پرداخت""")
        if (b == null && p != null) b = runs.find { it != p && validBillId(it) && validPayId(p!!, it) }
        if (p == null && b != null) p = runs.find { it != b && validPayId(it, b!!) }
        if (b == null && p == null) {
            // بدون برچسب: فقط جفتی که هر سه رقم کنترلش درست است
            for (x in runs) for (y in runs) if (x != y && validBillId(x) && validPayId(y, x)) return x to y
        }
        return b to p
    }

    private const val NUM = """(\d{1,3}(?:[,،]\d{3})+|\d+)(?![\d/])"""
    private const val CUR = """\s*(?:\(\s*)?(ریال|تومان)?"""
    private val amountLabels = listOf(
        """قابل\s*پرداخت""", """مبلغ""", """جمع\s*کل|بدهی(?:\s*کل)?|صورت\s*حساب""",
    ).map { Regex("""(?:$it)[^\d]{0,30}?$NUM$CUR""") }
    private val amountCurrency = Regex("""(?<![\d/])$NUM\s*(ریال|تومان)""")

    private fun amount(t: String, billId: String?, payId: String?): Long? {
        val fromPay = payId?.let(::amountOfPayId)
        fun value(m: MatchResult): Long? {
            val raw = m.groupValues[1]
            val d = raw.filter(Char::isDigit)
            val cur = m.groupValues[2]
            if (d == billId || d == payId || d.length > 12) return null
            if (cur.isEmpty() && d.length < 4) return null
            val n = d.toLongOrNull() ?: return null
            return when {
                cur == "تومان" -> n * 10
                cur.isEmpty() && fromPay != null && kotlin.math.abs(n * 10 - fromPay) < 1000 -> n * 10
                // واحد پول گاهی پیش از عدد می‌آید: «مبلغ به تومان: ...»
                cur.isEmpty() && "تومان" in m.value -> n * 10
                else -> n
            }
        }
        for (r in amountLabels) r.findAll(t).forEach { m -> value(m)?.let { return it } }
        amountCurrency.findAll(t).forEach { m -> value(m)?.let { return it } }
        return fromPay
    }

    private const val GAP = """[^\d]{0,30}?"""
    private val months = Fa.months.joinToString("|")
    // اول برچسب‌های روشن؛ «تا» تنها فقط وقتی چیز دیگری نبود (بازهٔ مصرف هم «از … تا …» دارد)
    private val dueLabels = listOf(
        """(?:مهلت|سر\s*رسید|حداکثر\s*تا|لغایت|موعد)""",
        """(?<![آ-ی])تا(?![آ-ی])""",
    )
    private val dueForms: List<Pair<Regex, Int>> = dueLabels.flatMap { l ->
        listOf(
            Regex("""$l$GAP(\d{2,4})[/.\-](\d{1,2})[/.\-](\d{1,2})(?!\d)""") to 0,
            Regex("""$l$GAP(\d{1,2})[/.\-](\d{1,2})[/.\-](1[34]\d\d)(?!\d)""") to 1,
            Regex("""$l$GAP(1[34]\d\d)(\d\d)(\d\d)(?!\d)""") to 0,
            Regex("""$l$GAP(\d{1,2})\s*($months)(?:\s*(?:ماه|سال)?\s*(\d{2,4}))?""") to 2,
        )
    }
    private val rangeStart = Regex("""از\s[^\n]{0,15}\d[\d/.\-]*\s*$""")

    private fun due(t: String, received: LocalDate): LocalDate? {
        dueForms.forEachIndexed { i, (r, form) -> for (m in r.findAll(t)) {
            if (i >= dueForms.size / 2 && rangeStart.containsMatchIn(t.substring(0, m.range.first))) continue
            val (a, b, c) = m.destructured
            val date = when (form) {
                0 -> Jalali.parse(a.toInt(), b.toInt(), c.toInt())
                1 -> Jalali.parse(c.toInt(), b.toInt(), a.toInt())
                else -> {
                    val mo = Fa.months.indexOf(b) + 1
                    val y = Jalali.of(received).y
                    // بدون سال: نزدیک‌ترین سال به زمان دریافت
                    if (c.isNotEmpty()) Jalali.parse(c.toInt(), mo, a.toInt())
                    else listOf(y - 1, y, y + 1).mapNotNull { Jalali.parse(it, mo, a.toInt()) }
                        .minByOrNull { kotlin.math.abs(it.toEpochDay() - received.toEpochDay()) }
                }
            }
            if (date != null) return date
        } }
        return null
    }

    private val usage = Regex("""(?:مصرف|کارکرد)(?!\s*کننده)[^\d]{0,30}?(\d[\d,]*(?:\.\d+)?)\s*(?:کیلو\s*وات|متر\s*مکعب|مترمکعب|kwh|m3)""", RegexOption.IGNORE_CASE)
    private val paid = Regex("""(?:پرداخت|وصول|تسویه|دریافت)\s*(?:شد|گردید|شده\s*است|گردیده\s*است)(?![آ-ی])|با\s*موفقیت|از\s*پرداخت\s*(?:به\s*موقع\s*)?(?:شما|قبض)[^\n]{0,40}(?:سپاس|تشکر|متشکر)""")
    private val conditional = Regex("""در\s*صورت(?!\s*حساب)|چنانچه|اگر|پرداخت\s*ن(?:شده|گردیده)|عدم\s*پرداخت""")
    private val otp = Regex("""رمز\s*(?:پویا|یکبار|یک\s*بار|دوم)|کد\s*(?:تایید|ورود|فعال)""")

    private val typeWords = listOf(
        BillType.POWER to Regex("""(?<![آ-ی])برق|کیلو\s*وات|توانیر"""),
        BillType.WATER to Regex("""(?<![آ-ی])آب(?![آ-ی])|آبفا|فاضلاب"""),
        BillType.GAS to Regex("""(?<![آ-ی])گاز(?![آ-ی])"""),
        BillType.PHONE to Regex("""تلفن|مخابرات"""),
    )

    fun guessType(t: String, billId: String?): BillType? {
        if (billId != null && validBillId(billId)) {
            val s = billId.trimStart('0')
            BillType.entries.find { it.serviceDigit == s[s.length - 2] }?.let { return it }
        }
        return typeWords.map { (type, r) -> type to r.findAll(t).count() }.filter { it.second > 0 }.maxByOrNull { it.second }?.first
    }

    fun parse(text: String, received: LocalDate): ParsedSms {
        val t = Fa.normalize(text)
        val (b, p) = ids(t)
        val type = guessType(t, b)
        val amount = amount(t, b, p)
        val bill = !otp.containsMatchIn(t) &&
            ((b != null && p != null) || (Regex("""قبض|صورت\s*حساب""").containsMatchIn(t) && (b != null || type != null) && amount != null))
        return ParsedSms(
            amount = amount,
            due = due(t, received),
            billId = b,
            payId = p,
            usage = usage.find(t)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull(),
            isPayment = paid.containsMatchIn(t) && !conditional.containsMatchIn(t),
            looksLikeBill = bill,
            typeGuess = type,
        )
    }

    /** شکل یکسان شناسه برای مقایسه و ذخیره */
    fun cleanId(s: String): String = Fa.normalize(s).filter { it.isLetterOrDigit() }.lowercase()

    /** آیا این شناسه به‌صورت یک عدد کامل (نه بخشی از عدد دیگر) در متن هست؟ */
    fun containsId(normalized: String, rawId: String, type: BillType): Boolean {
        val id = cleanId(rawId)
        if (id.length < 5) return false
        if (!id.all { it in '0'..'9' }) {
            val body = id.toCharArray().joinToString("""[\s\-]?""") { Regex.escape(it.toString()) }
            return Regex("""(?<![\p{L}\d])$body(?![\p{L}\d])""").containsMatchIn(normalized.lowercase())
        }
        val core = id.trimStart('0').ifEmpty { return false }
        val variants = buildSet {
            add(core)
            // تلفن ثابت با یا بدون کد شهر: ۰۲۱۱۲۳۴۵۶۷۸
            if (type == BillType.PHONE && id.startsWith("0") && core.length == 10) add(core.takeLast(8))
        }
        return variants.any { v ->
            val body = v.toCharArray().joinToString("""[ \-]?""")
            Regex("""(?<!\d)(?<!\d[,.])0*$body(?!\d)(?![,.]\d)""").containsMatchIn(normalized)
        }
    }
}
