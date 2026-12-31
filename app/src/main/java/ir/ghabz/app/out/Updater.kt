package ir.ghabz.app.out

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import ir.ghabz.app.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** فایل latest.json هر ریلیز؛ CI آن را می‌سازد */
@Serializable
data class Release(val version: String, val code: Int, val size: Long, val sha256: String, val notes: List<String> = emptyList())

data class UpdateState(
    /** فقط وقتی تازه‌تر از نسخهٔ نصب‌شده باشد */
    val release: Release? = null,
    val checking: Boolean = false,
    /** بایت‌های دریافت‌شده؛ null یعنی دانلودی در کار نیست */
    val done: Long? = null,
    val ready: Boolean = false,
    val failed: Boolean = false,
) {
    val percent get() = release?.let { r -> ((done ?: 0) * 100 / r.size.coerceAtLeast(1)).toInt().coerceIn(0, 100) } ?: 0
}

/**
 * تنها جایی که برنامه از اینترنت استفاده می‌کند: خواندن شمارهٔ آخرین نسخه و دانلود آن از GitHub.
 * هیچ دادهٔ کاربر فرستاده نمی‌شود.
 */
object Updater {
    private const val BASE = "https://github.com/JustPlanB/Ghabz/releases/latest/download/"
    private const val EVERY = 6 * 3_600_000L
    private val json = Json { ignoreUnknownKeys = true }
    private val flow = MutableStateFlow(UpdateState())
    val state: StateFlow<UpdateState> get() = flow
    private var checkedAt = 0L

    private fun open(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000; readTimeout = 20_000; setRequestProperty("User-Agent", "Ghabz"); useCaches = false
        if (responseCode != 200) { disconnect(); error("HTTP $responseCode") }
    }

    /** نتیجه: آیا پاسخ گرفته شد؛ خودِ نسخهٔ تازه در state است */
    fun check(force: Boolean, base: String = BASE, installed: Int = BuildConfig.VERSION_CODE): Boolean {
        synchronized(this) {
            val s = flow.value
            if (s.checking || s.done != null || s.ready) return true
            if (!force && System.currentTimeMillis() - checkedAt < EVERY) return true
            flow.update { it.copy(checking = true, failed = false) }
        }
        val r = runCatching { open(base + "latest.json").run { inputStream.use { json.decodeFromString<Release>(it.readBytes().decodeToString()) } } }
        if (r.isSuccess) checkedAt = System.currentTimeMillis()
        flow.update { it.copy(checking = false, release = r.getOrNull()?.takeIf { x -> x.code > installed } ?: if (r.isSuccess) null else it.release) }
        return r.isSuccess
    }

    private fun file(c: Context) = File(File(c.cacheDir, "update").apply { mkdirs() }, "ghabz.apk")

    fun download(c: Context, base: String = BASE) {
        val r = flow.value.release ?: return
        synchronized(this) {
            if (flow.value.done != null || flow.value.ready) return
            flow.update { it.copy(done = 0, failed = false) }
        }
        val f = file(c)
        val ok = runCatching {
            val sha = MessageDigest.getInstance("SHA-256")
            open(base + "ghabz.apk").inputStream.use { i ->
                f.outputStream().use { o ->
                    val b = ByteArray(16 * 1024); var n = 0L
                    while (true) { val k = i.read(b); if (k < 0) break; o.write(b, 0, k); sha.update(b, 0, k); n += k; flow.update { it.copy(done = n) } }
                }
            }
            // require، نه check: اینجا check نام تابع بررسی نسخه است. فایل ناقص یا دست‌خورده نصب نمی‌شود؛ امضا را هم خود اندروید هنگام نصب می‌سنجد
            require(sha.digest().joinToString("") { "%02x".format(it) } == r.sha256.lowercase())
        }.isSuccess
        if (!ok) f.delete()
        flow.update { it.copy(done = if (ok) r.size else null, ready = ok, failed = !ok) }
    }

    fun install(c: Context) {
        val uri = FileProvider.getUriForFile(c, "${c.packageName}.files", file(c))
        c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    internal fun reset() { flow.value = UpdateState(); checkedAt = 0 }
}
