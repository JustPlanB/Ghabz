package ir.ghabz.app.core

import kotlinx.serialization.Serializable

const val COMMON_ID = "common"

@Serializable
enum class BillType(val fa: String, val serviceDigit: Char, val usageUnit: String) {
    WATER("آب", '1', "مترمکعب"),
    POWER("برق", '2', "کیلووات‌ساعت"),
    GAS("گاز", '3', "مترمکعب"),
    PHONE("تلفن", '4', ""),
}

/** ردیف‌هایی که هر واحد دارد، به ترتیب نمایش: چهار قبض و کد پستی */
enum class IdKind(val fa: String, val bill: BillType?) {
    WATER("آب", BillType.WATER), POWER("برق", BillType.POWER), GAS("گاز", BillType.GAS), POSTAL("کد پستی", null), PHONE("تلفن", BillType.PHONE);
    companion object { fun of(t: BillType) = entries.first { it.bill == t } }
}

@Serializable
enum class SplitMode(val fa: String) { EQUAL("مساوی"), OCCUPANTS("بر اساس نفرات"), NONE("از محل شارژ (بدون تقسیم)") }

@Serializable
data class AptUnit(
    val id: String,
    val floor: Int,
    val name: String,
    val resident: String = "",
    val phone: String = "",
    val occupants: Int = 1,
    /** شارژ اختصاصی به ریال؛ null یعنی همان شارژ پیش‌فرض ساختمان */
    val charge: Long? = null,
    val ids: Map<BillType, String> = emptyMap(),
    val postal: String = "",
) {
    val isCommon get() = id == COMMON_ID
    /** شمارهٔ داخل نام: «واحد ۱۲» → ۱۲ */
    val number get() = Regex("""\d+""").find(Fa.normalize(name))?.value?.toIntOrNull()
    fun code(k: IdKind) = if (k.bill == null) postal.ifEmpty { null } else ids[k.bill]
}

@Serializable
data class Bill(
    val id: String,
    val unitId: String,
    val type: BillType,
    /** ریال */
    val amount: Long,
    val due: Long? = null,
    val billId: String? = null,
    val payId: String? = null,
    val usage: Double? = null,
    /** زمان دریافت یا ثبت */
    val at: Long,
    val paidAt: Long? = null,
    val sms: String? = null,
    val sender: String? = null,
    /** فقط قبض مشاع: سهم هر واحد (ریال) */
    val shares: Map<String, Long> = emptyMap(),
    val sharePaid: Set<String> = emptySet(),
)

@Serializable
data class Charge(
    val id: String,
    /** سال و ماه شمسی، مثل 140510 */
    val ym: Int,
    val shares: Map<String, Long>,
    val paid: Set<String> = emptySet(),
)

@Serializable
data class InboxItem(
    val id: String,
    val text: String,
    val sender: String? = null,
    val at: Long,
    val reason: Reason,
    val unitId: String? = null,
    val type: BillType? = null,
) {
    @Serializable
    enum class Reason(val fa: String) {
        UNKNOWN_ID("شناسهٔ این قبض به واحدی وصل نیست"),
        AMBIGUOUS("شناسهٔ بیش از یک واحد در این پیامک هست"),
        NO_AMOUNT("مبلغ در این پیامک پیدا نشد"),
        PAID_MISMATCH("پیام پرداخت با مبلغ قبض فعلی یکی نیست"),
    }
}

@Serializable
data class Seen(val hash: String, val at: Long)

@Serializable
enum class ThemeMode(val fa: String) { DAY("روز"), NIGHT("شب"), SYSTEM("مطابق گوشی") }

@Serializable
data class Settings(
    val buildingName: String = "ساختمان من",
    val toman: Boolean = true,
    val split: SplitMode = SplitMode.EQUAL,
    val reminderDays: Int = 3,
    val reminders: Boolean = true,
    /** شارژ ماهانهٔ هر واحد به ریال؛ صفر یعنی خاموش */
    val monthlyCharge: Long = 0,
    val payApp: String? = null,
    val theme: ThemeMode = ThemeMode.SYSTEM,
)

@Serializable
data class AppState(
    val version: Int = 1,
    val units: List<AptUnit> = defaultUnits(),
    val common: AptUnit = AptUnit(COMMON_ID, 0, "مشاع"),
    val bills: List<Bill> = emptyList(),
    val charges: List<Charge> = emptyList(),
    val inbox: List<InboxItem> = emptyList(),
    val seen: List<Seen> = emptyList(),
    val settings: Settings = Settings(),
    /** زمان آخرین مرور صندوق پیامک؛ صفر یعنی هنوز مرور نشده */
    val lastScan: Long = 0,
) {
    val allUnits get() = units + common
    fun unit(id: String) = if (id == COMMON_ID) common else units.find { it.id == id }
    /** واحدهای یک طبقه: زوج‌ها سمت راست راه‌پله، فردها سمت چپ */
    fun floorSides(floor: Int): Pair<List<AptUnit>, List<AptUnit>> {
        val u = units.filter { it.floor == floor }
        val (even, odd) = u.partition { (it.number ?: 1) % 2 == 0 }
        return if (even.isEmpty() || odd.isEmpty()) u.take((u.size + 1) / 2) to u.drop((u.size + 1) / 2) else even to odd
    }
    val floors get() = units.map { it.floor }.distinct().sortedDescending()

    companion object {
        fun defaultUnits() = (1..12).map { AptUnit("u$it", (it + 1) / 2, "واحد " + Fa.digits("$it")) }
    }
}
