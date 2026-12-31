package ir.ghabz.app

import ir.ghabz.app.core.*
import ir.ghabz.app.data.Store
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class WorldTest {
    private val today = LocalDate.of(2026, 12, 31)
    private val now = today.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val P1 = "9174639504124"; private val W1 = "2050327604613"
    private fun power(id: String = P1) = "قبض برق\nشناسه قبض: $id\nمبلغ قابل پرداخت: 129,000 ریال\nمهلت پرداخت: 1405/10/01"
    private fun World.id(name: String) = buildings.first { it.state.settings.buildingName == name }.id
    private fun World.give(b: String, no: Int, t: BillType, id: String) = edit(b) { s -> Engine.saveUnit(s, s.units.first { it.no == no }.let { it.copy(ids = it.ids + (t to id)) }) }
    private fun two() = World().edit { it.copy(settings = it.settings.copy(buildingName = "یاس")) }.add("نیلوفر", 3, 2)

    @Test fun oldDataBecomesFirstBuildingUnchanged() {
        var s = AppState(settings = Settings(buildingName = "یاس", monthlyCharge = 500, toman = false), lastScan = 77)
        s = Engine.saveUnit(s, s.unit("u3")!!.copy(name = "رضایی", ids = mapOf(BillType.POWER to P1)))
        s = Engine.processSms(s, power(), "T", now).first; s = Engine.processSms(s, "قبض آب\nشناسه قبض: $W1\nمبلغ 50,000 ریال", null, now).first
        val w = Store.decode(Json { encodeDefaults = true }.encodeToString(s))
        assertEquals(1, w.buildings.size); assertEquals(s, w.view().copy(foreignIds = emptyMap()))
        assertEquals(w, Store.decode(Store.encode(w)))
        for (bad in listOf("{}", "{\"version\":9,\"buildings\":[]}", "{\"buildings\":[]}", "x")) assertThrows(bad, Exception::class.java) { Store.decode(bad) }
    }

    @Test fun newBuildingHasItsOwnFloors() {
        val w = two()
        assertEquals("نیلوفر", w.view().settings.buildingName); assertEquals(listOf(3, 2, 1), w.view().floors); assertEquals(listOf(6, 5), w.view().floorCells(3).map { it.no })
        assertEquals(12, w.switch(World.FIRST).view().units.size)
        val solo = w.add("", 4, 1); assertEquals("ساختمان ۳", solo.view().settings.buildingName); assertEquals(4, solo.view().units.size)
        // هیچ شناسهٔ داخلی بین ساختمان‌ها مشترک نیست
        assertEquals(22, w.add("x", 2, 2).buildings.flatMap { it.state.units }.map { it.id }.toSet().size)
    }

    @Test fun smsGoesToItsBuildingWhicheverIsOpen() {
        var w = two(); val a = w.id("یاس"); val b = w.id("نیلوفر")
        w = w.give(a, 5, BillType.POWER, P1).give(b, 5, BillType.WATER, W1)
        for (open in listOf(a, b)) {
            val (n, e, id) = w.switch(open).processSms(power(), "T", now)
            assertTrue(e is Event.NewBill); assertEquals(a, id); assertEquals(1, n.view(a).bills.size); assertEquals(0, n.view(b).bills.size)
            assertSame(n, n.processSms(power(), "T", now + 1000).first)
            assertTrue(n.infos(today).first { it.id == a }.overdue); assertFalse(n.infos(today).first { it.id == b }.overdue)
        }
    }

    @Test fun unknownSmsCanBeClaimedFromAnyBuilding() {
        val w0 = two(); val (w, e, _) = w0.processSms(power(), null, now)
        assertTrue(e is Event.NeedsReview); assertEquals(1, w.view(World.FIRST).inbox.size); assertEquals(1, w.view(w.id("نیلوفر")).inbox.size)
        val c = w.give(World.FIRST, 7, BillType.POWER, P1)
        assertEquals(1, c.view(World.FIRST).bills.size); assertTrue(c.inbox.isEmpty())
        // پیامک با واحد معلوم فقط در ساختمان خودش دیده می‌شود
        val k = c.processSms("قبض برق $P1 لطفاً پرداخت شود", null, now + 9).first
        assertEquals(1, k.view(World.FIRST).inbox.size); assertEquals(0, k.view(k.id("نیلوفر")).inbox.size)
    }

    @Test fun idCannotRepeatAcrossBuildings() {
        val w = two().give(World.FIRST, 5, BillType.POWER, P1); val v = w.view(w.id("نیلوفر"))
        assertEquals("برق واحد ۵ در یاس", Engine.conflict(v, v.units[0].copy(ids = mapOf(BillType.POWER to "0$P1")))!!.second)
    }

    @Test fun settingsSharedOrOwn() {
        val w = two().edit { it.copy(settings = it.settings.copy(toman = false, theme = ThemeMode.NIGHT, monthlyCharge = 900, split = SplitMode.OCCUPANTS)) }
        val f = w.view(World.FIRST).settings
        assertFalse(f.toman); assertEquals(ThemeMode.NIGHT, f.theme); assertEquals(0L, f.monthlyCharge); assertEquals(SplitMode.EQUAL, f.split); assertEquals("یاس", f.buildingName)
        val c = w.each { Engine.issueCharge(it, today) }; assertEquals(1, c.view().charges.size); assertEquals(0, c.view(World.FIRST).charges.size)
    }

    @Test fun removingBuilding() {
        var w = two(); val b = w.id("نیلوفر"); w = w.give(b, 1, BillType.POWER, P1).processSms(power(), null, now).first
        val r = w.remove(b); assertEquals(World.FIRST, r.current); assertEquals(1, r.buildings.size); assertSame(r, r.remove(World.FIRST))
        // شناسه آزاد شد و پیامکش در ساختمان دیگر دوباره پذیرفته می‌شود
        assertEquals(1, r.give(World.FIRST, 2, BillType.POWER, P1).processSms(power(), null, now).first.view().bills.size)
    }
}
