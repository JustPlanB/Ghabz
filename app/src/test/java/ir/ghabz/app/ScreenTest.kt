package ir.ghabz.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.runtime.*
import ir.ghabz.app.core.*
import ir.ghabz.app.data.Store
import ir.ghabz.app.out.Report
import ir.ghabz.app.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "fa-w400dp-h880dp-xhdpi")
class ScreenTest {
    @get:Rule val rule = createComposeRule()
    private val today = LocalDate.of(2026, 12, 31)
    private val now = today.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val day = 86_400_000L
    private var state by mutableStateOf(sample())
    private val nav = Nav({}, {}, { f -> state = f(state) }, {})

    private fun sample(): AppState {
        var s = AppState(settings = Settings(buildingName = "ساختمان یاس", monthlyCharge = 5_000_000))
        s = s.copy(
            units = s.units.mapIndexed { i, u ->
                u.copy(resident = if (i == 2) "خانوادهٔ نمونه" else "", ids = BillType.entries.filter { (i + it.ordinal) % 5 != 4 }.associateWith { "9${it.ordinal}00${100 + i}00" }, postal = if (i % 3 == 0) "" else "12345678${10 + i}")
            },
            common = s.common.copy(ids = mapOf(BillType.WATER to "77001100", BillType.POWER to "77001101")),
        )
        fun add(u: String, t: BillType, a: Long, due: Long, ago: Long = 5, paid: Boolean = false, use: Double? = null) {
            s = Engine.addBill(s, Bill("$u-$t-$ago", u, t, a, today.toEpochDay() + due, "9174639504124", "12908197", use, now - ago * day, if (paid) now - (ago - 2) * day else null,
                "قبض ${t.fa} شما صادر شد\nشناسه قبض: 9174639504124\nمبلغ: 129,000 ریال", "Tavanir"))
        }
        for (k in 1..5L) add("u3", BillType.POWER, 800_000 + k * 90_000, -60 * k + 10, 60 * k + 5, true, 200.0 + 11 * k)
        add("u3", BillType.POWER, 1_850_000, 6, use = 420.0); add("u3", BillType.WATER, 640_000, -3); add("u3", BillType.GAS, 300_000, 9, paid = true)
        add("u8", BillType.GAS, 2_430_000, 2); add("u11", BillType.PHONE, 215_000, 12); add("u12", BillType.WATER, 990_000, -8)
        add(COMMON_ID, BillType.POWER, 7_560_000, 4)
        s = s.copy(inbox = listOf(InboxItem("i", "قبض گاز\nشناسه قبض: 2050327604613\nمبلغ 450,000 ریال", "Gas", now, InboxItem.Reason.UNKNOWN_ID, null, BillType.GAS)))
        return Engine.issueCharge(s, today)
    }

    private fun shot(name: String, dark: Boolean = false, route: () -> String) {
        rule.setContent { GhabzTheme(dark) { androidx.compose.material3.Surface { Screen(route(), state, nav, true, today) } } }
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }

    @Test fun home() {
        shot("home") { "home" }
        rule.onNodeWithContentDescription("واحد ۳", substring = true).assertHasClickAction()
        // هیچ مبلغی در صفحهٔ اصلی نیست
        rule.onAllNodesWithText("تومان", substring = true).assertCountEquals(0)
    }
    @Test fun homeNight() = shot("home-night", true) { "home" }

    private val release = ir.ghabz.app.out.Release("9.9.9", 999, 1_700_000, "", listOf("تغییر اول", "تغییر دوم"))
    private fun update(name: String, dark: Boolean, up: ir.ghabz.app.out.UpdateState, menu: Boolean) {
        rule.setContent { GhabzTheme(dark) { Home(state, nav, true, today, up, menuOpen = menu, updateOpen = !menu) } }
        if (menu) rule.onRoot().captureRoboImage("build/shots/$name.png") else rule.onNode(isDialog()).captureRoboImage("build/shots/$name.png")
    }
    @Test fun menu() {
        update("menu", false, ir.ghabz.app.out.UpdateState(release), true)
        rule.onNodeWithContentDescription("نسخهٔ تازه آماده است").assertExists()
        rule.onNodeWithText("بروزرسانی").performClick(); rule.waitForIdle()
        rule.onNodeWithText("تغییر دوم").assertIsDisplayed(); rule.onNodeWithText("دانلود").assertHasClickAction()
        rule.onNodeWithText("بستن").performClick(); rule.onNodeWithText("تغییر دوم").assertDoesNotExist()
    }
    private fun hold(name: String, dark: Boolean, unit: String) {
        rule.setContent { GhabzTheme(dark) { androidx.compose.material3.Surface { Home(state, nav, true, today) } } }
        rule.onNodeWithContentDescription(unit, substring = true).performTouchInput { longClick() }; rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }
    @Test fun holdDeletes() {
        hold("hold", false, "واحد ۸")
        val x = rule.onNodeWithContentDescription("حذف واحد ۸").fetchSemanticsNode().boundsInRoot; val e = rule.onNodeWithContentDescription("ویرایش واحد ۸").fetchSemanticsNode().boundsInRoot
        assertTrue("حذف چپ، ویرایش راست", x.right <= e.left + 1)
        rule.onNodeWithContentDescription("حذف واحد ۸").performClick(); assertNotNull(state.unit("u8"))
        rule.onNodeWithText("حذف").performClick(); assertNull(state.unit("u8"))
        rule.onNodeWithContentDescription("ساختن دوبارهٔ واحد ۸").performClick(); assertEquals(8, state.floorCells(4)[0].unit!!.no)
    }
    @Test fun holdNight() { state = Engine.saveUnit(state, state.unit("u12")!!.copy(name = "احمدی")); hold("hold-night", true, "احمدی") }
    @Test fun holdCommon() {
        hold("hold-common", true, "مشاع")
        rule.onNodeWithContentDescription("حذف مشاع").performClick(); rule.onNodeWithText("حذف").performClick(); assertTrue(state.commonHidden)
        rule.onNodeWithContentDescription("مشاع", substring = true).assertDoesNotExist()
    }
    private val three = listOf(BuildingInfo("a", "ساختمان یاس", 6, 12, true, false), BuildingInfo("b", "برج نیلوفر", 3, 6, false, true), BuildingInfo("c", "مجتمع پارس", 8, 32, false, false))
    private var world = World()
    private val wnav = Nav({}, {}, {}, {}, world = { f -> world = f(world) })
    private fun buildings(name: String, dark: Boolean) {
        rule.setContent { GhabzTheme(dark) { androidx.compose.material3.Surface { Home(state, wnav, true, today, buildings = three) } } }
        rule.onNode(hasText("ساختمان یاس") and hasClickAction()).performClick(); rule.waitForIdle(); rule.onRoot().captureRoboImage("build/shots/$name.png")
    }
    @Test fun buildingMenuMatchesBarWidth() {
        buildings("buildings", false)
        val bar = rule.onAllNodes(hasText("ساختمان یاس") and hasClickAction())[0].fetchSemanticsNode().boundsInRoot
        val row = rule.onNodeWithText("برج نیلوفر", substring = true).fetchSemanticsNode().boundsInRoot
        assertEquals(bar.left, row.left, 2f); assertEquals(bar.right, row.right, 2f)
        rule.onNodeWithText("برج نیلوفر", substring = true).performClick(); rule.onNodeWithText("ساختمان تازه").assertDoesNotExist()
    }
    @Test fun buildingMenuNight() = buildings("buildings-night", true)
    @Test fun createBuilding() {
        rule.setContent { GhabzTheme(false) { androidx.compose.material3.Surface { BuildingBox(null, false, wnav) {} } } }
        rule.onNode(hasSetTextAction()).performTextInput("برج نیلوفر"); rule.onNodeWithContentDescription("زیاد کردن تعداد طبقه").performClick(); rule.onNodeWithContentDescription("کم کردن واحد در هر طبقه").performClick()
        rule.onRoot().captureRoboImage("build/shots/building-new.png"); rule.onNodeWithText("ساختن").performClick()
        assertEquals("برج نیلوفر", world.view().settings.buildingName); assertEquals(4, world.view().units.size); assertEquals(4, world.view().floors.size)
        state = world.view()
    }
    @Test fun oneUnitPerFloor() { world = World().add("تک‌واحدی", 4, 1); state = world.view(); shot("solo") { "home" }; rule.onNodeWithContentDescription("افزودن واحد به طبقهٔ 1").assertDoesNotExist() }
    @Test fun removeBuildingAsks() {
        world = World().add("نیلوفر", 2, 2); val i = world.infos(today)[1]
        rule.setContent { GhabzTheme(false) { androidx.compose.material3.Surface { BuildingBox(i, true, wnav) {} } } }
        rule.onNodeWithText("حذف این ساختمان").performClick(); assertEquals(2, world.buildings.size); rule.onNodeWithText("حذف").performClick(); assertEquals(1, world.buildings.size)
    }
    @Test fun renamedAndRemoved() { state = Engine.removeUnit(Engine.saveUnit(state, state.unit("u7")!!.copy(name = "خانم رضایی")), "u10"); shot("renamed") { "home" } }

    // خود پنجرهٔ روباز با خانهٔ متن در Robolectric هرگز آرام نمی‌گیرد؛ محتوایش جدا تست می‌شود
    private val blank = Img(60, 60, IntArray(3600) { -1 })
    private fun scanned(vararg d: String) = ScanResult(blank, listOf(ScanBlock(null, false, d.mapIndexed { i, x -> ScanRow(null, x, true, ir.ghabz.app.core.Box(5, 5 + i * 10, 50, 13 + i * 10)) })))

    @Test fun scanInsideBillReadsIdPayIdAndAmount() {
        val s0 = state
        rule.setContent { GhabzTheme(false) { androidx.compose.material3.Surface { BillScanScreen(state, state.unit("u5")!!, BillType.POWER, nav, scanned("22334455", "9174639504124", "12908190")) } } }
        rule.onRoot().captureRoboImage("build/shots/scan-bill.png")
        rule.onNodeWithText("ثبت").performClick()
        assertEquals("9174639504124", state.unit("u5")!!.ids[BillType.POWER])
        val b = Engine.current(state, "u5", BillType.POWER)!!; assertEquals(129_000L, b.amount); assertEquals("12908190", b.payId)
        // دوباره اسکن کردن همان قبض، قبض تکراری نمی‌سازد
        assertEquals(state.bills.size, Engine.saveScannedBill(state, "u5", BillType.POWER, "9174639504124", "12908190", 129_000, now).bills.size); assertEquals(s0.bills.size + 1, state.bills.size)
    }

    @Test fun scanInsideBillWithOnlyPhoneNumber() {
        rule.setContent { GhabzTheme(false) { androidx.compose.material3.Surface { BillScanScreen(state, state.unit("u5")!!, BillType.PHONE, nav, scanned("02122334455")) } } }
        rule.onNodeWithText("ثبت").performClick(); assertEquals("02122334455", state.unit("u5")!!.ids[BillType.PHONE]); assertNull(Engine.current(state, "u5", BillType.PHONE))
    }

    @Test fun billPageHasScanAndOneManualEntry() {
        shot("slot2") { "slot:u3:POWER" }
        rule.onNodeWithContentDescription("اسکن برق از روی عکس").assertHasClickAction(); rule.onAllNodesWithText("ثبت دستی قبض").assertCountEquals(1); rule.onNodeWithContentDescription("ثبت دستی قبض").assertDoesNotExist()
    }

    @Test fun idBoxChecksAndSaves() {
        var closed = false
        rule.setContent { GhabzTheme(false) { androidx.compose.material3.Surface { IdBox(state, state.unit("u3")!!, IdKind.PHONE, nav) { closed = true } } } }
        rule.onNodeWithText("شناسهٔ تلفن واحد ۳").assertExists(); rule.onNodeWithText("شناسه آب").assertDoesNotExist(); rule.onRoot().captureRoboImage("build/shots/id.png")
        rule.onNode(hasSetTextAction()).performTextReplacement(state.unit("u4")!!.ids[BillType.WATER]!!); rule.onNodeWithText("ذخیره").performClick()
        rule.onNodeWithText("این شناسه برای آب واحد ۴ ثبت شده است").assertExists(); assertFalse(closed)
        rule.onNode(hasSetTextAction()).performTextReplacement("۰۲۱۲۲۳۳۴۴۵۵"); rule.onNodeWithText("ذخیره").performClick()
        assertEquals("02122334455", state.unit("u3")!!.ids[BillType.PHONE]); assertTrue(closed)
    }

    @Test fun menuNight() = update("menu-night", true, ir.ghabz.app.out.UpdateState(), true)
    @Test fun swipeOpensMenuFromRight() {
        rule.setContent { GhabzTheme(false) { Home(state, nav, true, today) } }
        rule.onNodeWithText("ویرایش واحدها").assertIsNotDisplayed()
        rule.onRoot().performTouchInput { swipe(centerRight.copy(x = right - 5), centerLeft.copy(x = left + 100), 200) }
        rule.waitForIdle(); rule.onNodeWithText("ویرایش واحدها").assertIsDisplayed()
    }
    @Test fun downloading() { update("downloading", false, ir.ghabz.app.out.UpdateState(release, done = 1_054_000), false); rule.onNodeWithText("نصب").assertDoesNotExist() }
    @Test fun downloaded() { update("downloaded", true, ir.ghabz.app.out.UpdateState(release, done = 1_700_000, ready = true), false); rule.onNodeWithText("نصب").assertHasClickAction() }

    @Test fun units() {
        shot("units") { "units" }
        rule.onNodeWithText("افزودن طبقه").performScrollTo().performClick()
        assertEquals(14, state.units.size)
        rule.onNodeWithContentDescription("افزودن واحد به طبقهٔ 6").performScrollTo().performClick()
        rule.onNodeWithContentDescription("حذف واحد ۱۱").performClick()
        rule.onNodeWithText("حذف").performClick()
        assertEquals(14, state.units.size); assertNull(state.unit("u11"))
    }

    @Test fun themeChoice() {
        shot("settings-night", true) { "settings" }
        rule.onNodeWithText("شب").performClick(); assertEquals(ThemeMode.NIGHT, state.settings.theme)
        rule.onNodeWithText("روز").performClick(); assertEquals(ThemeMode.DAY, state.settings.theme)
    }

    @Test fun backup() = shot("backup") { "backup" }

    @Test @Config(qualifiers = "fa-w320dp-h640dp-xhdpi", fontScale = 1.3f)
    fun homeSmall() { state = Engine.addUnit(Engine.addUnit(state, 6), 6); shot("home-small") { "home" } }

    @Test fun unit() {
        shot("unit") { "unit:u3" }
        rule.onAllNodesWithText("پرداخت شد")[0].performClick()
        assertEquals(Status.PAID, Engine.status(state, Engine.current(state, "u3", BillType.WATER)!!, today))
    }

    @Test fun firstRun() { state = AppState(); shot("first") { "home" } }

    @Test fun scanReview() {
        fun row(k: IdKind?, d: String, ok: Boolean = true) = DraftRow(k, d, ok, null)
        val b = listOf(DraftBlock("u12", listOf(row(IdKind.WATER, "2050327604613"), row(IdKind.POWER, "9174639504124"), row(IdKind.POSTAL, "1234567890"))),
            DraftBlock(null, listOf(row(IdKind.GAS, "21000099999", false))))
        rule.setContent { GhabzTheme(false) { androidx.compose.material3.Surface { ScanScreen(state, null, nav, b) } } }
        rule.onRoot().captureRoboImage("build/shots/scan.png")
        rule.onNodeWithText("انتخاب واحد").performClick()
        rule.onAllNodesWithText("واحد ۳").onLast().performClick()
        rule.onNodeWithText("ثبت شناسه‌ها").performClick()
        assertEquals("9174639504124", state.unit("u12")!!.ids[BillType.POWER]); assertEquals("1234567890", state.unit("u12")!!.postal)
        assertEquals("21000099999", state.unit("u3")!!.ids[BillType.GAS])
    }

    @Test fun scanRejectsSharedId() {
        val b = listOf("u1", "u2").map { DraftBlock(it, listOf(DraftRow(IdKind.WATER, "2050327604613", true, null))) }
        assertTrue(collect(state, b).isFailure)
        assertTrue(collect(state, b.take(1)).isSuccess)
    }

    @Test fun unitDark() = shot("unit-dark", true) { "unit:u3" }
    @Test fun slot() = shot("slot") { "slot:u3:POWER" }
    @Test fun billCommon() = shot("bill-common") { "bill:common-POWER-5" }
    @Test fun inbox() = shot("inbox") { "inbox" }
    @Test fun charges() = shot("charges") { "charges" }
    @Test fun settings() = shot("settings") { "settings" }

    @Test fun assignFromInbox() {
        shot("inbox2") { "inbox" }
        rule.onNodeWithText("انتخاب واحد").performClick()
        rule.onNodeWithText("واحد ۷").performClick()
        rule.onNodeWithText("ثبت").performClick()
        assertTrue(state.inbox.isEmpty())
        assertEquals(450_000L, Engine.current(state, "u7", BillType.GAS)!!.amount)
    }

    @Test fun editRejectsDuplicateId() {
        shot("edit") { "edit:u4" }
        rule.onNodeWithText("شناسه آب").performTextReplacement(state.unit("u3")!!.ids[BillType.WATER]!!)
        rule.onNodeWithText("ذخیره").performClick()
        rule.onNodeWithText("این شناسه برای آب واحد ۳ ثبت شده است").assertExists()
        rule.onNodeWithText("شناسه آب").performTextReplacement("۵۵۵۵۶۶۶۶")
        rule.onNodeWithText("ذخیره").performClick()
        assertEquals("55556666", state.unit("u4")!!.ids[BillType.WATER])
    }

    @Test fun manualBill() {
        shot("form") { "form:u5:WATER:" }
        rule.onNodeWithText("مبلغ").performTextInput("۱۲۳۰۰۰")
        rule.onNodeWithText("مهلت پرداخت (اختیاری)").performTextInput("1405/13/01")
        rule.onNodeWithText("ذخیره").performClick()
        assertNull(Engine.current(state, "u5", BillType.WATER))
        rule.onNodeWithText("مهلت پرداخت (اختیاری)").performTextReplacement("1405/11/01")
        rule.onNodeWithText("ذخیره").performClick()
        assertEquals(1_230_000L, Engine.current(state, "u5", BillType.WATER)!!.amount)
    }

    @Test fun storeRoundTripAndPdf() {
        val c = ApplicationProvider.getApplicationContext<android.content.Context>()
        assertEquals(state, World.of(state).view().let { it.copy(foreignIds = emptyMap()) })
        for (u in listOf(null, "u3")) {
            val pages = ArrayList<android.graphics.Bitmap>()
            Report.draw(c, state, u, today) {
                pages += android.graphics.Bitmap.createBitmap(1190, 1684, android.graphics.Bitmap.Config.ARGB_8888)
                android.graphics.Canvas(pages.last()).apply { drawColor(-1); scale(2f, 2f) }
            }
            java.io.File("build/shots").mkdirs()
            java.io.File("build/shots/pdf-${u ?: "all"}.png").outputStream().use { pages[0].compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
