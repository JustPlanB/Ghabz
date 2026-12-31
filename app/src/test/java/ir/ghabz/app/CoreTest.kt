package ir.ghabz.app

import ir.ghabz.app.core.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** پیامک‌ها ساختگی‌اند؛ شناسه‌ها نمونه‌های عمومی با رقم کنترل درست هستند */
class CoreTest {
    private val day = 86_400_000L
    private val today = LocalDate.of(2026, 12, 31)
    private val now = today.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val POWER = "9174639504124"
    private val PAY = "12908190"
    private val WATER = "2050327604613"

    private fun base(vararg ids: Triple<String, BillType, String>): AppState =
        ids.fold(AppState()) { s, (u, t, i) -> Engine.saveUnit(s, s.unit(u)!!.let { it.copy(ids = it.ids + (t to i)) }) }

    private fun powerSms(amount: String = "129,000", pay: String = PAY, due: String = "1405/10/25") =
        "مشترك گرامي\nقبض برق شما صادر شد\nشناسه قبض: $POWER\nشناسه پرداخت: $pay\nمبلغ قابل پرداخت: $amount ريال\nمهلت پرداخت: $due"

    private fun parse(t: String) = SmsParser.parse(t, today)

    @Test fun jalali() {
        assertEquals(LocalDate.of(2026, 3, 21), Jalali(1405, 1, 1).toDate())
        assertEquals(LocalDate.of(2025, 3, 21), Jalali(1404, 1, 1).toDate())
        assertEquals(LocalDate.of(2025, 3, 20), Jalali(1403, 12, 30).toDate())
        assertEquals(Jalali(1405, 10, 10), Jalali.of(today))
        assertTrue(Jalali.isLeap(1403)); assertFalse(Jalali.isLeap(1404))
        var d = LocalDate.of(2015, 1, 1)
        while (d.year < 2050) { assertEquals(d, Jalali.of(d).toDate()); d = d.plusDays(1) }
        assertNull(Jalali.parse(1404, 12, 30)); assertNull(Jalali.parse(1405, 13, 1))
    }

    @Test fun money() {
        assertEquals("۱٬۲۳۴٬۵۶۷ ریال", Fa.money(1234567, false))
        assertEquals("۱۲۳٬۴۵۶ تومان", Fa.money(1234567, true))
        assertEquals("۰ تومان", Fa.money(0, true))
    }

    @Test fun checkDigits() {
        assertTrue(SmsParser.validBillId(POWER)); assertTrue(SmsParser.validPayId(PAY, POWER))
        assertTrue(SmsParser.validBillId("7748317800142")); assertTrue(SmsParser.validPayId("1770160", "7748317800142"))
        assertFalse(SmsParser.validBillId("9174639504125"))
        assertEquals(129_000L, SmsParser.amountOfPayId(PAY))
        assertEquals(BillType.PHONE, SmsParser.guessType("", "7748317800142"))
        assertEquals(BillType.WATER, SmsParser.guessType("", WATER))
    }

    @Test fun parsesFullBill() {
        for (t in listOf(powerSms(), Fa.digits(powerSms()), powerSms().replace("\n", " "))) {
            val p = parse(t)
            assertEquals(129_000L, p.amount); assertEquals(POWER, p.billId); assertEquals(PAY, p.payId)
            assertEquals(Jalali(1405, 10, 25).toDate(), p.due); assertEquals(BillType.POWER, p.typeGuess)
            assertTrue(p.looksLikeBill); assertFalse(p.isPayment)
        }
    }

    @Test fun amountForms() {
        assertEquals(1_250_000L, parse("قبض گاز مبلغ: 125,000 تومان").amount)
        assertEquals(1_250_000L, parse("قبض گاز\nبدهی قبلی 300,000 ریال\nقابل پرداخت 1.250.000 ریال".replace("1.250.000", "1٬250٬000")).amount)
        assertEquals("مبلغ از شناسهٔ پرداخت", 129_000L, parse("قبض برق ش قبض $POWER ش پرداخت $PAY").amount)
        assertEquals(129_000L, parse("$POWER $PAY").amount)
        assertEquals(850_000L, parse("مبلغ قبض با شناسه $POWER برابر 850,000 ریال است").amount)
        assertNull(parse("قطع برق برنامه‌ریزی شده برای شناسه $POWER ساعت 10 تا 12").amount)
        assertEquals(0L, parse("قبض آب قابل پرداخت: 0 ریال").amount)
    }

    @Test fun dueForms() {
        fun due(t: String) = parse(t).due?.let { Jalali.of(it) }
        assertEquals(Jalali(1405, 10, 25), due("مهلت پرداخت 05/10/25"))
        assertEquals(Jalali(1405, 10, 25), due("مهلت: 25/10/1405"))
        assertEquals(Jalali(1405, 10, 25), due("سررسید 14051025"))
        assertEquals(Jalali(1405, 10, 25), due("لطفا تا 25 دی ماه پرداخت کنید"))
        assertEquals(Jalali(1406, 1, 5), due("مهلت پرداخت 5 فروردین"))
        assertEquals(Jalali(1405, 10, 25), due("مصرف از 1405/08/01 تا 1405/09/30\nمهلت پرداخت: 1405/10/25"))
        assertEquals(Jalali(1405, 10, 25), due("دوره از 1405/08/01 تا 1405/09/30 مهلت پرداخت 1405/10/25"))
        assertNull(due("دوره از 1405/08/01 تا 1405/09/30"))
    }

    @Test fun usage() {
        assertEquals(312.0, parse("مصرف: 312 کیلووات ساعت").usage!!, 0.0)
        assertEquals(18.5, parse("کارکرد دوره 18.5 مترمکعب").usage!!, 0.0)
    }

    @Test fun idMatchesOnlyWholeNumber() {
        fun has(t: String, i: String, ty: BillType = BillType.POWER) = SmsParser.containsId(Fa.normalize(t), i, ty)
        assertTrue(has("شناسه ۹۱۷۴۶۳۹۵۰۴۱۲۴.", POWER)); assertTrue(has("id 0$POWER", POWER)); assertTrue(has(POWER, "0$POWER"))
        assertTrue(has("9174 6395 04124", POWER)); assertTrue(has("https://x.ir/b/$POWER/1", POWER))
        assertFalse(has("5$POWER", POWER)); assertFalse(has("${POWER}7", POWER)); assertFalse(has("مبلغ 1,234,567", "234567"))
        assertTrue(has("تلفن 22334455", "02122334455", BillType.PHONE)); assertTrue(has("تلفن 2122334455", "021-22334455", BillType.PHONE))
        assertFalse(has("22334455", "02122334455", BillType.POWER))
        assertTrue(has("اشتراک AB-12345", "ab12345"))
    }

    @Test fun billGoesToItsUnitAndUpdates() {
        var s = base(Triple("u3", BillType.POWER, POWER), Triple("u4", BillType.WATER, WATER))
        val (s1, e) = Engine.processSms(s, powerSms(), "Tavanir", now)
        assertTrue(e is Event.NewBill)
        val b = s1.bills.single()
        assertEquals("u3", b.unitId); assertEquals(129_000L, Engine.debt(s1, "u3")); assertEquals(0L, Engine.debt(s1, "u4"))
        assertEquals(Status.DUE, Engine.status(s1, b, today))
        assertEquals(Status.OVERDUE, Engine.status(s1, b, today.plusDays(20)))
        // همان پیامک از صندوق، با زمان کمی متفاوت
        assertSame(s1, Engine.processSms(s1, powerSms(), "Tavanir", now + 5000).first)
        // یادآوری همان قبض
        val rem = Engine.processSms(s1, "یادآوری\n" + powerSms(due = "1405/10/28"), "Tavanir", now + 3 * day)
        assertEquals(1, rem.first.bills.size); assertNull(rem.second)
        assertEquals(Jalali(1405, 10, 28).toDate().toEpochDay(), rem.first.bills.single().due)
        // قبض دورهٔ بعد جای قبلی را می‌گیرد
        s = Engine.processSms(rem.first, powerSms("300,000", "30001111"), "Tavanir", now + 60 * day).first
        assertEquals(2, s.bills.size); assertEquals(300_000L, Engine.debt(s, "u3"))
        assertEquals(Status.CARRIED, Engine.status(s, s.bills.first(), today))
    }

    @Test fun paymentSms() {
        val s = Engine.processSms(base(Triple("u3", BillType.POWER, POWER)), powerSms(), null, now).first
        val ok = Engine.processSms(s, "قبض برق با شناسه $POWER به مبلغ 129,000 ریال با موفقیت پرداخت شد", null, now + day)
        assertTrue(ok.second is Event.Paid); assertEquals(0L, Engine.debt(ok.first, "u3"))
        val cond = Engine.processSms(s, "قبض برق $POWER مبلغ 129,000 ریال. در صورتی که پرداخت شده است این پیام را نادیده بگیرید", null, now + day)
        assertEquals(129_000L, Engine.debt(cond.first, "u3"))
        val other = Engine.processSms(s, "قبض برق با شناسه $POWER به مبلغ 50,000 ریال پرداخت شد", null, now + day)
        assertEquals(InboxItem.Reason.PAID_MISMATCH, other.first.inbox.single().reason)
        assertEquals(129_000L, Engine.debt(other.first, "u3"))
    }

    @Test fun unrelatedSmsIsNeverStored() {
        val s = base(Triple("u3", BillType.POWER, POWER))
        for (t in listOf(
            "رمز پویا: 123456 مبلغ 500,000 ریال قبض برق", "سلام، قبض برق رو دادی؟", "واریز 5,000,000 ریال به حساب 123456789",
            "قطعی برق $POWER فردا 10 تا 12",
        )) {
            val r = Engine.processSms(s, t, null, now)
            assertTrue(t, r.first.bills.isEmpty() && r.first.inbox.isEmpty()); assertNull(r.second)
        }
    }

    @Test fun unknownBillIsAssignedLater() {
        var (s, e) = Engine.processSms(AppState(), powerSms(), null, now)
        assertTrue(e is Event.NeedsReview); assertEquals(BillType.POWER, s.inbox.single().type)
        s = Engine.saveUnit(s, s.unit("u7")!!.copy(ids = mapOf(BillType.POWER to POWER)))
        assertTrue(s.inbox.isEmpty()); assertEquals("u7", s.bills.single().unitId)
        // شناسه به واحد دیگری داده شد: قبض هم می‌رود
        s = Engine.saveUnit(s, s.unit("u7")!!.copy(ids = emptyMap()))
        assertEquals("u7", s.bills.single().unitId)
        s = Engine.saveUnit(s, s.unit("u8")!!.copy(ids = mapOf(BillType.POWER to POWER)))
        assertEquals("u8", s.bills.single().unitId)
    }

    @Test fun conflicts() {
        val s = base(Triple("u3", BillType.POWER, POWER))
        assertNotNull(Engine.conflict(s, s.unit("u4")!!.copy(ids = mapOf(BillType.POWER to "0" + Fa.digits(POWER)))))
        assertNotNull(Engine.conflict(s, s.common.copy(ids = mapOf(BillType.GAS to "12345", BillType.WATER to "12345"))))
        assertNull(Engine.conflict(s, s.unit("u3")!!))
    }

    @Test fun commonSplit() {
        var s = base(Triple(COMMON_ID, BillType.POWER, POWER))
        s = Engine.processSms(s, powerSms("1,234,567", "123401111"), null, now).first
        val b = s.bills.single()
        assertEquals(12, b.shares.size); assertEquals(1_234_567L, b.shares.values.sum())
        assertTrue(b.shares.values.max() - b.shares.values.min() <= 1000)
        s = s.copy(units = s.units.map { it.copy(occupants = if (it.id == "u1") 0 else if (it.id == "u2") 4 else 1) }, settings = s.settings.copy(split = SplitMode.OCCUPANTS))
        s = Engine.resplit(s)
        val c = s.bills.single()
        assertEquals(1_234_567L, c.shares.values.sum()); assertNull(c.shares["u1"]); assertTrue(c.shares["u2"]!! > 3 * c.shares["u3"]!!)
        assertTrue(Engine.resplit(s.copy(settings = s.settings.copy(split = SplitMode.NONE))).bills.single().shares.isEmpty())
    }

    @Test fun commonShareSurvivesPaymentAndCreditsCarriedBill() {
        fun bill(id: String, amount: Long, at: Long) = Bill(id, COMMON_ID, BillType.WATER, amount, at = at)
        var s = Engine.addBill(AppState(), bill("a", 1_200_000, now))
        // مدیر پرداخت کرد ولی واحد ۲ سهمش را نداده
        val paid = Engine.toggleShare(Engine.replace(s, s.bills[0].copy(paidAt = now)), "a", "u1")
        assertEquals(0L, Engine.debt(paid, "u1")); assertEquals(100_000L, Engine.debt(paid, "u2"))
        // مدیر پرداخت نکرد و بدهی به قبض بعد رفت: سهم پرداختی واحد ۱ کم می‌شود
        s = Engine.addBill(Engine.toggleShare(s, "a", "u1"), bill("b", 3_600_000, now + 60 * day))
        assertEquals(200_000L, Engine.debt(s, "u1")); assertEquals(300_000L, Engine.debt(s, "u2"))
        s = Engine.addBill(Engine.toggleShare(s, "b", "u1"), bill("c", 6_000_000, now + 120 * day))
        assertEquals(200_000L, Engine.debt(s, "u1")); assertEquals(500_000L, Engine.debt(s, "u2"))
    }

    @Test fun buildingGrowsAndShrinks() {
        var s = AppState()
        assertEquals(listOf(6, 5, 4, 3, 2, 1), s.floors); assertEquals(2, s.units.count { it.floor == 6 })
        s = Engine.addFloor(s); assertEquals(14, s.units.size); assertEquals("واحد ۱۴", s.units.last().name)
        s = Engine.addUnit(s, 1); assertEquals(3, s.units.count { it.floor == 1 })
        s = Engine.removeUnit(Engine.removeUnit(s, "u3"), "u4")
        assertEquals((6 downTo 1).toList(), s.floors); assertNull(s.unit("u3"))
        // واحد حذف‌شده و دوباره ساخته‌شده پیامک‌هایش را پس می‌گیرد
        var r = Engine.processSms(base(Triple("u5", BillType.POWER, POWER)), powerSms(), null, now).first
        r = Engine.removeUnit(r, "u5"); assertTrue(r.bills.isEmpty())
        r = Engine.saveUnit(r, r.unit("u6")!!.copy(ids = mapOf(BillType.POWER to POWER)))
        assertEquals("u6", Engine.processSms(r, powerSms(), null, now).first.bills.single().unitId)
    }

    @Test fun charge() {
        var s = AppState(settings = Settings(monthlyCharge = 5_000_000))
        s = s.copy(units = s.units.map { if (it.id == "u2") it.copy(charge = 0) else it })
        s = Engine.issueCharge(Engine.issueCharge(s, today), today)
        assertEquals(1, s.charges.size); assertEquals(5_000_000L, Engine.debt(s, "u1")); assertEquals(0L, Engine.debt(s, "u2"))
        assertEquals("شارژ دی ۱۴۰۵", Engine.chargeTitle(s.charges[0].ym))
        assertEquals(0L, Engine.debt(Engine.toggleCharge(s, s.charges[0].id, "u1"), "u1"))
        assertEquals(2, Engine.issueCharge(s, today.plusDays(25)).charges.size)
    }

    private fun AppState.row(f: Int) = floorCells(f).map { it.no to it.unit?.name }

    @Test fun placeDoesNotDependOnName() {
        var s = AppState()
        assertEquals(listOf(12 to "واحد ۱۲", 11 to "واحد ۱۱"), s.row(6))
        s = Engine.saveUnit(s, s.unit("u12")!!.copy(name = "احمدی")); s = Engine.saveUnit(s, s.unit("u11")!!.copy(name = "پلاک ۴"))
        assertEquals(listOf(12 to "احمدی", 11 to "پلاک ۴"), s.row(6))
        // شمارهٔ واحد تازه از نام‌ها گمراه نمی‌شود
        assertEquals(listOf(14, 13), Engine.addFloor(s).floorCells(7).map { it.no })
    }

    @Test fun oldDataGetsNumbersEvenIfRenamed() {
        val old = AppState().let { s -> s.copy(units = s.units.map { it.copy(no = null, name = if (it.id == "u12") "احمدی" else it.name) } + AptUnit("x-y", 7, "واحد ۱۴") + AptUnit("z", 7, "رضایی")) }
        val s = ir.ghabz.app.data.Store.decode(ir.ghabz.app.data.Store.encode(World.of(old))).view()
        assertEquals(12, s.unit("u12")!!.no); assertEquals(14, s.unit("x-y")!!.no); assertEquals(13, s.unit("z")!!.no)
        assertEquals(s.units.size, s.units.map { it.no }.toSet().size)
    }

    @Test fun removedUnitLeavesItsPlace() {
        var s = Engine.removeUnit(AppState(), "u12")
        assertEquals(listOf(12 to null, 11 to "واحد ۱۱"), s.row(6))
        val back = Engine.fillHole(s, Hole(6, 12)); assertEquals(listOf(12 to "واحد ۱۲", 11 to "واحد ۱۱"), back.row(6)); assertTrue(back.holes.isEmpty())
        assertEquals(back.row(6), Engine.addUnit(s, 6).row(6))
        // طبقهٔ کاملاً خالی جمع می‌شود و جای خالی طبقه‌های بالا پایین می‌آید
        s = Engine.removeUnit(Engine.removeUnit(s, "u1"), "u2")
        assertEquals((5 downTo 1).toList(), s.floors); assertEquals(listOf(Hole(5, 12)), s.holes)
        // خانهٔ سوم طبقه جای خالی نمی‌گذارد
        val three = Engine.addUnit(AppState(), 6); assertEquals(3, three.floorCells(6).size)
        assertTrue(Engine.removeUnit(three, three.units.last().id).holes.isEmpty())
    }

    @Test fun commonCanBeRemovedAndRestored() {
        var s = Engine.processSms(base(Triple(COMMON_ID, BillType.POWER, POWER)), powerSms(), null, now).first
        assertTrue(Engine.debt(s, "u1") > 0)
        s = Engine.removeCommon(s)
        assertNull(s.unit(COMMON_ID)); assertTrue(s.bills.isEmpty()); assertEquals(0L, Engine.debt(s, "u1")); assertEquals(12, s.allUnits.size)
        s = Engine.restoreCommon(s); assertTrue(s.common.ids.isEmpty())
        s = Engine.saveUnit(s, s.common.copy(ids = mapOf(BillType.POWER to POWER)))
        assertEquals(1, Engine.processSms(s, powerSms(), null, now).first.bills.size)
    }

    @Test fun scanFillsIdsAndClaimsPendingSms() {
        var s = Engine.processSms(AppState(), powerSms(), null, now).first
        s = Engine.applyScan(s, mapOf("u5" to mapOf(IdKind.POWER to Fa.digits(POWER), IdKind.POSTAL to "1234567890"), COMMON_ID to mapOf(IdKind.WATER to WATER)))
        assertEquals("1234567890", s.unit("u5")!!.postal); assertEquals(WATER, s.common.ids[BillType.WATER])
        assertEquals("u5", s.bills.single().unitId); assertTrue(s.inbox.isEmpty())
    }

    @Test fun anomalyAndReminder() {
        fun b(i: Int, amount: Long, paid: Boolean = true) =
            Bill("b$i", "u1", BillType.GAS, amount, due = today.toEpochDay() + 2, at = now + i * 60 * day, paidAt = if (paid) now else null)
        val s = AppState(bills = listOf(b(0, 100_000), b(1, 120_000), b(2, 330_000, false)))
        assertEquals(200, Engine.anomaly(s, s.bills[2])!!.percent)
        assertNull(Engine.anomaly(s.copy(bills = listOf(b(0, 100_000), b(1, 120_000, false), b(2, 330_000, false))), b(2, 330_000)))
        assertEquals(listOf("b2"), Engine.toRemind(s, today).map { it.id })
        assertTrue(Engine.toRemind(s, today.minusDays(5)).isEmpty()); assertEquals(1, Engine.toRemind(s, today.plusDays(3)).size)
        assertTrue(Engine.toRemind(s, today.plusDays(4)).isEmpty())
        assertTrue("جمع" in Engine.shareText(s, "u1", today))
    }
}
