package ir.ghabz.app.data

import android.content.Context
import android.util.AtomicFile
import ir.ghabz.app.core.AppState
import ir.ghabz.app.core.World
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.io.File

/** تنها محل نگهداری داده: یک فایل JSON در حافظهٔ خصوصی برنامه */
object Store {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private var file: AtomicFile? = null
    private val all = MutableStateFlow(World())
    private val flow = MutableStateFlow(all.value.view())
    val world: StateFlow<World> get() = all
    /** ساختمانی که الان باز است */
    val state: StateFlow<AppState> get() = flow

    /** اگر فایل داده خراب بود: نسخهٔ خراب کنار گذاشته می‌شود و کاربر خبردار می‌شود */
    var loadFailed = false; private set

    @Synchronized
    fun init(context: Context) {
        if (file != null) return
        val f = File(context.applicationContext.filesDir, "ghabz.json")
        val a = AtomicFile(f)
        try {
            val text = a.readFully().decodeToString()
            all.value = decode(text); flow.value = all.value.view()
            // پیش از اولین ذخیره با ساختار چند ساختمانی، نسخهٔ قبلی کنار گذاشته می‌شود
            val keep = File(f.parentFile, "ghabz-v1.json")
            if (!isWorld(text) && !keep.exists()) keep.writeText(text)
        } catch (_: java.io.FileNotFoundException) {
        } catch (_: Exception) {
            loadFailed = true
            runCatching { f.copyTo(File(f.parentFile, "ghabz-bad-${System.currentTimeMillis()}.json")) }
        }
        file = a
    }

    /** تغییر ساختمان باز */
    fun update(change: (AppState) -> AppState) = updateWorld { it.edit(f = change) }

    @Synchronized
    fun updateWorld(change: (World) -> World) {
        val next = change(all.value)
        if (next == all.value) return
        file?.let { f ->
            val out = f.startWrite()
            try { out.write(encode(next).encodeToByteArray()); f.finishWrite(out) }
            catch (e: Exception) { f.failWrite(out); throw e }
        }
        all.value = next
        flow.value = next.view()
    }

    fun encode(w: World) = json.encodeToString(w)
    private fun isWorld(text: String) = "buildings" in json.parseToJsonElement(text).jsonObject

    /** فایل نسخه‌های تک‌ساختمانی هم پذیرفته می‌شود */
    fun decode(text: String): World {
        val w = if (isWorld(text)) json.decodeFromString<World>(text) else json.decodeFromString<AppState>(text).let {
            require(it.version <= 1) { "نسخهٔ این پشتیبان از برنامه تازه‌تر است" }
            require("units" in json.parseToJsonElement(text).jsonObject) { "فایل پشتیبان معتبر نیست" }
            World.of(it)
        }
        require(w.version <= 2) { "نسخهٔ این پشتیبان از برنامه تازه‌تر است" }
        require(w.buildings.any { it.id == w.current } && w.buildings.map { it.id }.toSet().size == w.buildings.size) { "فایل پشتیبان معتبر نیست" }
        for (b in w.buildings) require(b.state.units.map { it.id }.toSet().size == b.state.units.size) { "فایل پشتیبان معتبر نیست" }
        return w.copy(buildings = w.buildings.map { it.copy(state = it.state.numbered()) })
    }
}
