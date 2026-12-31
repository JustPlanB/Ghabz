package ir.ghabz.app.data

import android.content.Context
import android.util.AtomicFile
import ir.ghabz.app.core.AppState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** تنها محل نگهداری داده: یک فایل JSON در حافظهٔ خصوصی برنامه */
object Store {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private var file: AtomicFile? = null
    private val flow = MutableStateFlow(AppState())
    val state: StateFlow<AppState> get() = flow

    /** اگر فایل داده خراب بود: نسخهٔ خراب کنار گذاشته می‌شود و کاربر خبردار می‌شود */
    var loadFailed = false; private set

    @Synchronized
    fun init(context: Context) {
        if (file != null) return
        val f = File(context.applicationContext.filesDir, "ghabz.json")
        val a = AtomicFile(f)
        try {
            flow.value = decode(a.readFully().decodeToString())
        } catch (_: java.io.FileNotFoundException) {
        } catch (_: Exception) {
            loadFailed = true
            runCatching { f.copyTo(File(f.parentFile, "ghabz-bad-${System.currentTimeMillis()}.json")) }
        }
        file = a
    }

    @Synchronized
    fun update(change: (AppState) -> AppState) {
        val next = change(flow.value)
        if (next == flow.value) return
        file?.let { f ->
            val out = f.startWrite()
            try { out.write(encode(next).encodeToByteArray()); f.finishWrite(out) }
            catch (e: Exception) { f.failWrite(out); throw e }
        }
        flow.value = next
    }

    fun encode(s: AppState) = json.encodeToString(s)

    fun decode(text: String): AppState = json.decodeFromString<AppState>(text).numbered().also {
        require(it.version <= 1) { "نسخهٔ این پشتیبان از برنامه تازه‌تر است" }
        require(it.units.map { u -> u.id }.toSet().size == it.units.size) { "فایل پشتیبان معتبر نیست" }
    }
}
