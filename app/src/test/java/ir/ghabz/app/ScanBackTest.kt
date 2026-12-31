package ir.ghabz.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import ir.ghabz.app.core.*
import ir.ghabz.app.data.Store
import ir.ghabz.app.ui.GhabzTheme
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "fa-w400dp-h1800dp-xhdpi")
class ScanBackTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** ویرایش واحد ← اسکن ← ثبت ← برگشت: شناسه باید در خانه‌اش دیده شود و ذخیرهٔ دوباره پاکش نکند */
    @Test fun scannedIdSurvivesReturningToEditPage() {
        Store.update { AppState() }
        rule.setContent { val s by Store.state.collectAsState(); GhabzTheme(false) { Root(s, false, LocalDate.of(2026, 12, 31), null, {}, null, {}, {}, {}, {}) } }
        rule.onNodeWithContentDescription("واحد ۳").performClick(); rule.waitForIdle()
        rule.onNodeWithContentDescription("ویرایش واحد و شناسه‌ها").performClick(); rule.waitForIdle()
        rule.onNodeWithText("نام ساکن (اختیاری)").performTextInput("رضایی")
        rule.onNodeWithText("خواندن از روی عکس").performClick(); rule.waitForIdle()
        rule.runOnUiThread { Store.update { Engine.applyScan(it, mapOf("u3" to mapOf(IdKind.PHONE to "02122334455", IdKind.POSTAL to "1234567890"))) } }
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle()
        rule.onNodeWithText("02122334455").assertExists(); rule.onNodeWithText("1234567890").assertExists()
        rule.onNodeWithText("رضایی").assertExists() // نوشته‌های ذخیره‌نشدهٔ دیگر هم می‌ماند
        rule.onNodeWithText("ذخیره").performClick(); rule.waitForIdle()
        assertEquals("02122334455", Store.state.value.unit("u3")!!.ids[BillType.PHONE])
    }
}
