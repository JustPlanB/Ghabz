package ir.ghabz.app

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ir.ghabz.app.out.Updater
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class UpdaterTest {
    private val web = MockWebServer()
    private val base get() = web.url("/").toString()
    private val c get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val apk = ByteArray(200_000) { it.toByte() }
    private val sha = MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) }
    private fun latest(code: Int, h: String = sha) = MockResponse().setBody("""{"version":"9.0.0","code":$code,"size":${apk.size},"sha256":"$h","notes":["یک","دو"]}""")

    @Before fun up() { web.start(); Updater.reset() }
    @After fun down() { web.shutdown(); Updater.reset() }

    @Test fun findsDownloadsAndVerifies() {
        web.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "/real.json")); web.enqueue(latest(5)); web.enqueue(MockResponse().setBody(Buffer().write(apk)))
        assertTrue(Updater.check(true, base, 4)); assertEquals(listOf("یک", "دو"), Updater.state.value.release!!.notes)
        Updater.download(c, base)
        val s = Updater.state.value; assertTrue(s.ready); assertEquals(100, s.percent)
        assertArrayEquals(apk, File(c.cacheDir, "update/ghabz.apk").readBytes())
        // فقط خواندن؛ هیچ بدنه یا دادهٔ کاربر فرستاده نمی‌شود
        repeat(web.requestCount) { web.takeRequest().let { r -> assertEquals("GET", r.method); assertEquals(0, r.bodySize); assertEquals("Ghabz", r.getHeader("User-Agent")) } }
    }

    @Test fun sameVersionIsNotAnUpdate() { web.enqueue(latest(4)); assertTrue(Updater.check(true, base, 4)); assertNull(Updater.state.value.release) }

    @Test fun damagedFileIsRejectedAndCanRetry() {
        web.enqueue(latest(5, "00")); web.enqueue(MockResponse().setBody(Buffer().write(apk)))
        Updater.check(true, base, 4); Updater.download(c, base)
        val s = Updater.state.value; assertTrue(s.failed); assertFalse(s.ready); assertNull(s.done); assertFalse(File(c.cacheDir, "update/ghabz.apk").exists())
    }

    @Test fun offlineOrMissing() {
        web.enqueue(MockResponse().setResponseCode(404)); assertFalse(Updater.check(true, base, 4)); assertFalse(Updater.state.value.checking)
    }
}
