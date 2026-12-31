package ir.ghabz.app

import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import ir.ghabz.app.core.AppState
import ir.ghabz.app.ui.GhabzTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "fa-w400dp-h880dp-xhdpi")
class InsetsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** نوار بالا ۸۰ و دکمه‌های پایین ۹۶ پیکسل: هیچ چیز نباید واردشان شود، در خانه و صفحه‌های داخلی */
    @Test fun staysBetweenSystemBars() {
        var target by androidx.compose.runtime.mutableStateOf<String?>(null)
        rule.setContent { GhabzTheme(false) { Root(AppState(), true, LocalDate.of(2026, 12, 31), target, { target = null }, null, {}, {}, {}, {}) } }
        rule.runOnUiThread {
            val v = rule.activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
            ViewCompat.dispatchApplyWindowInsets(v, WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 80, 0, 0)).setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, 96)).build())
        }
        val h = rule.onRoot().fetchSemanticsNode().size.height
        fun check() = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().map { it.boundsInRoot }.filter { it.height > 0 }.let { b ->
            assertTrue(b.isNotEmpty()); assertTrue("${b.minOf { it.top }}", b.minOf { it.top } >= 80); assertTrue("${b.maxOf { it.bottom }} از $h", b.maxOf { it.bottom } <= h - 96)
        }
        rule.waitForIdle(); check(); rule.onRoot().captureRoboImage("build/shots/bars.png")
        target = "u3"; rule.waitForIdle(); check()
    }
}
