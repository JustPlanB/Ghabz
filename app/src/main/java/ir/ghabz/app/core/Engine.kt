package ir.ghabz.app.core

import java.time.LocalDate
import java.util.UUID
import kotlin.math.abs

enum class Status(val fa: String) {
    PAID("پرداخت‌شده"), DUE("پرداخت‌نشده"), OVERDUE("گذشته از مهلت"), CARRIED("منتقل‌شده به قبض بعدی")
}

sealed interface Event {
    data class NewBill(val billId: String) : Event
    data class Paid(val billId: String) : Event
    data class NeedsReview(val item: InboxItem) : Event
}

/** همهٔ قاعده‌های برنامه؛ تابع‌های خالص روی AppState تا بدون گوشی تست شوند */
object Engine {
    private const val DAY = 86_400_000L
    private fun id() = UUID.randomUUID().toString()

    // ---------- خواندن ----------
    fun slot(s: AppState, unitId: String, type: BillType): List<Bill> =
        s.bills.filter { it.unitId == unitId && it.type == type }.sortedByDescending { it.at }

    fun current(s: AppState, unitId: String, type: BillType): Bill? =
        s.bills.filter { it.unitId == unitId && it.type == type }.maxByOrNull { it.at }

    /** قبض تازهٔ هر خدمت، بدهی قبض پرداخت‌نشدهٔ قبلی را در خود دارد؛ پس فقط آخرین قبض بدهی حساب می‌شود */
    fun status(s: AppState, b: Bill, today: LocalDate): Status = when {
        b.paidAt != null || b.amount <= 0 -> Status.PAID
        current(s, b.unitId, b.type)?.id != b.id -> Status.CARRIED
        b.due != null && b.due < today.toEpochDay() -> Status.OVERDUE
        else -> Status.DUE
    }

    private fun isOwed(s: AppState, b: Bill) =
        b.paidAt == null && b.amount > 0 && current(s, b.unitId, b.type)?.id == b.id

    /** آنچه هر واحد باید برای این قبض مشاع بدهد؛ سهمی که برای قبض منتقل‌شده داده بود کم می‌شود */
    fun shareDue(s: AppState, b: Bill, unitId: String): Long {
        val share = b.shares[unitId] ?: return 0
        val credit = slot(s, b.unitId, b.type).filter { it.at < b.at }.takeWhile { it.paidAt == null }
            .filter { unitId in it.sharePaid }
            .sumOf { shareDue(s, it, unitId) }
        return (share - credit).coerceAtLeast(0)
    }

    /** سهم‌های پرداخت‌نشدهٔ واحد از قبض‌های مشاع (قبضی که مدیر پرداخته هم تا گرفتن سهم‌ها می‌ماند) */
    fun openShares(s: AppState, unitId: String): List<Pair<Bill, Long>> =
        s.bills.filter { it.unitId == COMMON_ID && unitId in it.shares && unitId !in it.sharePaid }
            .filter { it.paidAt != null || current(s, it.unitId, it.type)?.id == it.id }
            .map { it to shareDue(s, it, unitId) }.filter { it.second > 0 }.sortedByDescending { it.first.at }

    fun openCharges(s: AppState, unitId: String): List<Pair<Charge, Long>> =
        s.charges.filter { unitId !in it.paid }.mapNotNull { c -> c.shares[unitId]?.takeIf { it > 0 }?.let { c to it } }
            .sortedByDescending { it.first.ym }

    fun ownBills(s: AppState, unitId: String): List<Bill> =
        BillType.entries.mapNotNull { current(s, unitId, it) }.filter { isOwed(s, it) }

    fun debt(s: AppState, unitId: String): Long = ownBills(s, unitId).sumOf { it.amount } +
        openShares(s, unitId).sumOf { it.second } + openCharges(s, unitId).sumOf { it.second }

    /** جمع قبض‌هایی که هنوز به شرکت‌ها پرداخت نشده (واحدها و مشاع) */
    fun unpaidBills(s: AppState): List<Bill> = s.allUnits.flatMap { ownBills(s, it.id) }

    data class Anomaly(val percent: Int, val byUsage: Boolean)

    /** جهش غیرعادی نسبت به میانگین قبض‌های پیشین؛ اگر بدهی انباشته باشد مبلغ معیار نیست */
    fun anomaly(s: AppState, b: Bill): Anomaly? {
        val prev = slot(s, b.unitId, b.type).filter { it.at < b.at }.take(6)
        if (prev.size < 2) return null
        val byUsage = b.usage != null && prev.all { (it.usage ?: 0.0) > 0 }
        if (!byUsage && prev.first().paidAt == null) return null
        val now = if (byUsage) b.usage!! else b.amount.toDouble()
        val avg = prev.map { if (byUsage) it.usage!! else it.amount.toDouble() }.average()
        if (avg <= 0) return null
        val pct = ((now / avg - 1) * 100).toInt()
        return if (pct >= 50) Anomaly(pct, byUsage) else null
    }

    // ---------- پیامک ----------
    internal fun hash(text: String): String =
        java.security.MessageDigest.getInstance("SHA-256").digest(Fa.normalize(text).trim().toByteArray())
            .take(12).joinToString("") { "%02x".format(it) }

    fun match(s: AppState, normalized: String): List<Pair<AptUnit, BillType>> = s.allUnits.flatMap { u ->
        u.ids.filter { (t, i) -> SmsParser.containsId(normalized, i, t) }.map { u to it.key }
    }

    fun processSms(s: AppState, text: String, sender: String?, at: Long): Pair<AppState, Event?> {
        val h = hash(text)
        // زمان پیامک زنده و زمان صندوق کمی فرق دارند؛ متن یکسان در فاصلهٔ کوتاه همان پیامک است
        if (s.seen.any { it.hash == h && abs(it.at - at) < 3 * DAY }) return s to null
        val seen = s.copy(seen = s.seen + Seen(h, at))
        val p = SmsParser.parse(text, Fa.localDate(at))
        val hits = match(s, Fa.normalize(text))

        fun review(reason: InboxItem.Reason, unit: String? = null, type: BillType? = p.typeGuess): Pair<AppState, Event?> {
            val item = InboxItem(id(), text, sender, at, reason, unit, type)
            return seen.copy(inbox = seen.inbox + item) to Event.NeedsReview(item)
        }

        if (hits.isEmpty()) return when {
            p.looksLikeBill && !p.isPayment -> review(InboxItem.Reason.UNKNOWN_ID)
            else -> s to null
        }
        if (hits.size > 1) return review(InboxItem.Reason.AMBIGUOUS)
        val (unit, type) = hits.single()

        if (p.isPayment) {
            val b = slot(s, unit.id, type).firstOrNull { it.at <= at + DAY } ?: return seen to null
            if (b.paidAt != null) return seen to null
            if (p.amount != null && abs(p.amount - b.amount) >= 1000) return review(InboxItem.Reason.PAID_MISMATCH, unit.id, type)
            return replace(seen, b.copy(paidAt = at)) to Event.Paid(b.id)
        }
        if (p.amount == null) {
            // اطلاعیه‌ها (مثل قطعی برنامه‌ریزی‌شده) قبض نیستند
            return if (p.looksLikeBill || "قبض" in Fa.normalize(text)) review(InboxItem.Reason.NO_AMOUNT, unit.id, type) else seen to null
        }
        val bill = Bill(
            id = id(), unitId = unit.id, type = type, amount = p.amount, due = p.due?.toEpochDay(),
            billId = p.billId ?: SmsParser.cleanId(unit.ids.getValue(type)), payId = p.payId, usage = p.usage,
            at = at, sms = text, sender = sender,
        )
        val old = slot(s, unit.id, type).find { sameBill(it, bill) }
        if (old != null) {
            // یادآوری همان قبض: فقط اطلاعات کامل‌تر می‌شود
            return replace(seen, old.copy(
                due = bill.due ?: old.due, payId = old.payId ?: bill.payId, usage = old.usage ?: bill.usage,
                sms = old.sms ?: bill.sms, sender = old.sender ?: bill.sender,
            )) to null
        }
        return addBill(seen, bill) to Event.NewBill(bill.id)
    }

    internal fun sameBill(a: Bill, b: Bill): Boolean {
        if (a.payId != null && b.payId != null) return a.payId.trimStart('0') == b.payId.trimStart('0')
        return abs(a.amount - b.amount) < 1000 && abs(a.at - b.at) < 25 * DAY
    }

    /** پس از تغییر شناسه‌ها: قبض‌های پیامکی به واحد درست می‌روند و پیامک‌های ناشناس دوباره بررسی می‌شوند */
    fun rematch(s: AppState): AppState {
        var r = s
        for (b in s.bills.filter { it.sms != null }) {
            val (u, t) = match(s, Fa.normalize(b.sms!!)).singleOrNull() ?: continue
            if (u.id == b.unitId && t == b.type) continue
            r = r.copy(bills = r.bills - b)
            r = addBill(r, b.copy(unitId = u.id, type = t, shares = emptyMap(), sharePaid = emptySet()))
        }
        val pending = r.inbox.filter { it.reason != InboxItem.Reason.PAID_MISMATCH }
        for (i in pending.sortedBy { it.at }) {
            if (match(r, Fa.normalize(i.text)).size != 1) continue
            val h = hash(i.text)
            r = r.copy(inbox = r.inbox.filter { it.id != i.id }, seen = r.seen.filterNot { it.hash == h && it.at == i.at })
            r = processSms(r, i.text, i.sender, i.at).first
        }
        return r
    }

    // ---------- تغییر ----------
    fun split(s: AppState, amount: Long): Map<String, Long> {
        if (s.settings.split == SplitMode.NONE || s.units.isEmpty() || amount <= 0) return emptyMap()
        var w = s.units.map { if (s.settings.split == SplitMode.OCCUPANTS) it.occupants.coerceAtLeast(0) else 1 }
        if (w.sum() == 0) w = w.map { 1 }
        val total = w.sum()
        val base = w.map { amount * it / total / 1000 * 1000 }.toMutableList()
        // باقی‌ماندهٔ گرد کردن، هزارتا هزارتا بین واحدهای سهم‌دار پخش می‌شود تا جمع دقیق بماند
        var rest = amount - base.sum()
        val active = w.indices.filter { w[it] > 0 }
        var k = 0
        while (rest > 0) {
            val step = minOf(1000L, rest)
            base[active[k % active.size]] += step
            rest -= step; k++
        }
        return s.units.indices.associate { s.units[it].id to base[it] }.filterValues { it > 0 }
    }

    fun addBill(s: AppState, b: Bill): AppState =
        s.copy(bills = s.bills + if (b.unitId == COMMON_ID && b.shares.isEmpty()) b.copy(shares = split(s, b.amount)) else b)

    fun replace(s: AppState, b: Bill): AppState {
        val old = s.bills.find { it.id == b.id } ?: return s
        val nb = if (b.unitId == COMMON_ID && old.amount != b.amount) b.copy(shares = split(s, b.amount)) else b
        return s.copy(bills = s.bills.map { if (it.id == b.id) nb else it })
    }

    fun deleteBill(s: AppState, id: String) = s.copy(bills = s.bills.filter { it.id != id })

    /** تغییر نفرات یا روش تقسیم: قبض‌های مشاع جاری که هنوز کسی سهمی نداده دوباره تقسیم می‌شوند */
    fun resplit(s: AppState): AppState = s.copy(bills = s.bills.map { b ->
        if (b.unitId == COMMON_ID && b.sharePaid.isEmpty() && isOwed(s, b)) b.copy(shares = split(s, b.amount)) else b
    })

    fun toggleShare(s: AppState, billId: String, unitId: String) = s.copy(bills = s.bills.map {
        if (it.id == billId) it.copy(sharePaid = it.sharePaid.toggle(unitId)) else it
    })

    fun toggleCharge(s: AppState, chargeId: String, unitId: String) = s.copy(charges = s.charges.map {
        if (it.id == chargeId) it.copy(paid = it.paid.toggle(unitId)) else it
    })

    private fun Set<String>.toggle(x: String) = if (x in this) this - x else this + x

    /** نخستین تداخل شناسه با واحد دیگر یا خدمت دیگر همین واحد */
    fun conflict(s: AppState, u: AptUnit): Pair<BillType, String>? {
        val mine = u.ids.mapValues { SmsParser.cleanId(it.value).trimStart('0') }
        for ((t, i) in mine) {
            mine.entries.find { it.key != t && it.value == i }?.let { return t to "${it.key.fa} همین واحد" }
            for (o in s.allUnits) if (o.id != u.id) for ((ot, oi) in o.ids)
                if (SmsParser.cleanId(oi).trimStart('0') == i) return t to "${ot.fa} ${o.name}"
            s.foreignIds[i]?.let { return t to it }
        }
        return null
    }

    fun saveUnit(s: AppState, u: AptUnit): AppState {
        val old = s.unit(u.id)
        val clean = u.copy(ids = u.ids.mapValues { SmsParser.cleanId(it.value) }.filterValues { it.isNotEmpty() }, postal = SmsParser.cleanId(u.postal))
        var r = if (u.isCommon) s.copy(common = clean) else s.copy(units = s.units.map { if (it.id == u.id) clean else it })
        if (old?.occupants != u.occupants) r = resplit(r)
        return if (old?.ids != clean.ids) rematch(r) else r
    }

    /** قبض خوانده‌شده از عکس: شناسه همیشه، و اگر شناسهٔ پرداخت هم بود خود قبض با مبلغش */
    fun saveScannedBill(s: AppState, unitId: String, type: BillType, id: String, payId: String?, amount: Long?, at: Long): AppState {
        val u = s.unit(unitId) ?: return s
        val r = saveUnit(s, u.copy(ids = u.ids + (type to id)))
        if (amount == null) return r
        val b = Bill(id(), unitId, type, amount, billId = SmsParser.cleanId(id), payId = payId, at = at)
        val old = slot(r, unitId, type).find { sameBill(it, b) }
        return if (old != null) replace(r, old.copy(payId = old.payId ?: payId, billId = old.billId ?: b.billId)) else addBill(r, b)
    }

    /** ثبت نتیجهٔ اسکن: واحد → شناسه‌ها. فقط مقدارهای داده‌شده عوض می‌شوند */
    fun applyScan(s: AppState, found: Map<String, Map<IdKind, String>>): AppState {
        fun merge(u: AptUnit): AptUnit {
            val f = found[u.id] ?: return u
            return u.copy(
                ids = u.ids + f.mapNotNull { (k, v) -> k.bill?.let { it to SmsParser.cleanId(v) } },
                postal = f[IdKind.POSTAL]?.let(SmsParser::cleanId) ?: u.postal,
            )
        }
        return rematch(s.copy(units = s.units.map(::merge), common = if (s.commonHidden) s.common else merge(s.common)))
    }

    fun addUnit(s: AppState, floor: Int): AppState {
        // جای خالی همان طبقه اول پر می‌شود
        s.holes.filter { it.floor == floor }.minByOrNull { it.no }?.let { return fillHole(s, it) }
        val n = ((s.units.mapNotNull { it.number } + s.holes.map { it.no }).maxOrNull() ?: 0) + 1
        return resplit(s.copy(units = s.units + newUnit(floor, n)))
    }

    private fun newUnit(floor: Int, n: Int) = AptUnit(id(), floor, "واحد " + Fa.digits("$n"), no = n)

    /** ساختن دوبارهٔ واحد حذف‌شده با همان شماره و در همان جا */
    fun fillHole(s: AppState, h: Hole): AppState =
        if (h !in s.holes) s else resplit(s.copy(units = s.units + newUnit(h.floor, h.no), holes = s.holes - h))

    fun addFloor(s: AppState): AppState {
        val f = (s.units.maxOfOrNull { it.floor } ?: 0) + 1
        return addUnit(addUnit(s, f), f)
    }

    /** واحد با همهٔ قبض‌ها، سهم‌ها و شارژهای پرداخت‌نشده‌اش حذف می‌شود؛ طبقهٔ خالی جمع می‌شود */
    fun removeUnit(s: AppState, unitId: String): AppState {
        val u = s.units.find { it.id == unitId } ?: return s
        val left = s.units - u
        val emptied = left.none { it.floor == u.floor }
        // هر طبقه دست‌کم دو خانه دارد؛ بیشتر از آن جمع می‌شود
        val keep = !emptied && s.floorCells(u.floor).size <= 2 && u.number != null
        fun down(f: Int) = if (emptied && f > u.floor) f - 1 else f
        return resplit(purge(s, unitId).copy(
            units = left.map { it.copy(floor = down(it.floor)) },
            holes = s.holes.filter { !(emptied && it.floor == u.floor) }.map { it.copy(floor = down(it.floor)) } + if (keep) listOf(Hole(u.floor, u.number!!)) else emptyList(),
            charges = s.charges.map { c -> if (unitId in c.paid) c else c.copy(shares = c.shares - unitId) },
        ))
    }

    /** پاک کردن قبض‌های واحد؛ پیامک‌هایشان اگر شناسه دوباره ثبت شود برمی‌گردند */
    private fun purge(s: AppState, unitId: String): AppState {
        val hashes = s.bills.filter { it.unitId == unitId }.mapNotNull { it.sms?.let(::hash) }.toSet()
        return s.copy(
            bills = s.bills.filter { it.unitId != unitId },
            inbox = s.inbox.map { if (it.unitId == unitId) it.copy(unitId = null, reason = InboxItem.Reason.UNKNOWN_ID) else it },
            seen = s.seen.filter { it.hash !in hashes },
        )
    }

    /** مشاع با شناسه‌ها، قبض‌ها و سهم‌های پرداخت‌نشده‌اش می‌رود */
    fun removeCommon(s: AppState) = purge(s, COMMON_ID).copy(common = AptUnit(COMMON_ID, 0, "مشاع"), commonHidden = true)
    fun restoreCommon(s: AppState) = s.copy(commonHidden = false)

    /** شارژ ماه جاری اگر روشن باشد و هنوز صادر نشده باشد */
    fun issueCharge(s: AppState, today: LocalDate): AppState {
        val ym = Jalali.of(today).ym
        if (s.settings.monthlyCharge <= 0 || s.charges.any { it.ym == ym }) return s
        val shares = s.units.associate { it.id to (it.charge ?: s.settings.monthlyCharge) }.filterValues { it > 0 }
        return if (shares.isEmpty()) s else s.copy(charges = s.charges + Charge(id(), ym, shares))
    }

    fun chargeTitle(ym: Int) = "شارژ ${Fa.months[ym % 100 - 1]} ${Fa.digits("${ym / 100}")}"

    // ---------- یادآوری ----------
    fun toRemind(s: AppState, today: LocalDate): List<Bill> = if (!s.settings.reminders) emptyList() else
        unpaidBills(s).filter { b ->
            val left = (b.due ?: return@filter false) - today.toEpochDay()
            left in 0..s.settings.reminderDays.toLong() || left == -1L || (left < 0 && -left % 7 == 0L && left >= -28)
        }.sortedBy { it.due }

    // ---------- متن برای ساکن ----------
    fun shareText(s: AppState, unitId: String, today: LocalDate): String {
        val u = s.unit(unitId) ?: return ""
        val toman = s.settings.toman
        return buildString {
            appendLine("${s.settings.buildingName} - ${u.name}")
            for (b in ownBills(s, unitId)) {
                appendLine(); appendLine("قبض ${b.type.fa}: ${Fa.money(b.amount, toman)}")
                b.due?.let { appendLine("مهلت: ${Fa.date(it)}" + if (it < today.toEpochDay()) " (گذشته)" else "") }
                b.billId?.let { appendLine("شناسه قبض: $it") }
                b.payId?.let { appendLine("شناسه پرداخت: $it") }
            }
            val extra = openShares(s, unitId).map { (b, a) -> "سهم ${b.type.fa} مشاع: ${Fa.money(a, toman)}" } +
                openCharges(s, unitId).map { (c, a) -> "${chargeTitle(c.ym)}: ${Fa.money(a, toman)}" }
            if (extra.isNotEmpty()) { appendLine(); extra.forEach(::appendLine) }
            appendLine(); append("جمع: ${Fa.money(debt(s, unitId), toman)}")
        }
    }
}
