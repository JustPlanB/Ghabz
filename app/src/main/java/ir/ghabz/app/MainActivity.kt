package ir.ghabz.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import ir.ghabz.app.core.*
import ir.ghabz.app.data.Store
import ir.ghabz.app.out.UpdateState
import ir.ghabz.app.out.Updater
import ir.ghabz.app.sms.Sms
import ir.ghabz.app.ui.*
import kotlinx.coroutines.*
import java.time.LocalDate
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {
    private var granted by mutableStateOf(false)
    private var today by mutableStateOf(LocalDate.now())
    private var target by mutableStateOf<String?>(null)
    private var note by mutableStateOf<String?>(null)

    private val ask = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = Sms.granted(this)
        if (granted) rescan(true)
        else if (!shouldShowRequestPermissionRationale(Manifest.permission.READ_SMS)) {
            // گوشی دیگر پنجرهٔ اجازه را نشان نمی‌دهد؛ تنها راه، صفحهٔ تنظیمات برنامه است
            note = "اجازهٔ پیامک را از بخش مجوزها روشن کنید"
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
    }

    private fun askSms() = ask.launch(buildList {
        add(Manifest.permission.READ_SMS); add(Manifest.permission.RECEIVE_SMS)
        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray())

    private fun rescan(tell: Boolean) {
        lifecycleScope.launch {
            val n = withContext(Dispatchers.IO) { runCatching { Sms.scanYear(applicationContext) } }
            if (tell) note = n.fold({ if (it > 0) "${Fa.digits("$it")} قبض تازه ثبت شد" else "قبض تازه‌ای پیدا نشد" }, { "خواندن پیامک‌ها انجام نشد" })
        }
    }

    private fun checkUpdate(found: () -> Unit) {
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) { Updater.check(true) }
            when {
                Updater.state.value.release != null -> found()
                ok -> note = "برنامه به‌روز است"
                else -> note = "اتصال به GitHub برقرار نشد. اینترنت را بررسی کنید."
            }
        }
    }

    // دانلود با بستن باکس یا چرخیدن صفحه قطع نمی‌شود
    private fun downloadUpdate() { thread { Updater.download(applicationContext) } }
    private fun installUpdate() { runCatching { Updater.install(this) }.onFailure { note = "نصب‌کنندهٔ اندروید باز نشد" } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) openFrom(intent)
        if (Store.loadFailed) note = "دادهٔ برنامه خوانده نشد. از منو، پشتیبان را بازگردانی کنید."
        setContent {
            val s by Store.state.collectAsStateWithLifecycle()
            val w by Store.world.collectAsStateWithLifecycle()
            val up by Updater.state.collectAsStateWithLifecycle()
            val dark = when (s.settings.theme) { ThemeMode.DAY -> false; ThemeMode.NIGHT -> true; ThemeMode.SYSTEM -> isSystemInDarkTheme() }
            // نوار بالا و دکمه‌های پایین اندروید زمینهٔ ثابت دارند، با تم برنامه هماهنگ‌اند و برنامه واردشان نمی‌شود
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(BARS_DARK) else SystemBarStyle.light(BARS, BARS)
                enableEdgeToEdge(style, style)
            }
            GhabzTheme(dark) {
                Root(s, granted, today, target, { target = null }, note, { note = null }, ::askSms, ::rescan, { note = it }, up, ::checkUpdate, ::downloadUpdate, ::installUpdate, remember(w, today) { w.infos(today) })
            }
        }
    }

    /** اعلان، ساختمان خودش را باز می‌کند */
    private fun openFrom(i: Intent) {
        i.getStringExtra("building")?.let { b -> runCatching { Store.updateWorld { it.switch(b) } } }
        target = i.getStringExtra("open")
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openFrom(intent)
    }

    override fun onResume() {
        super.onResume()
        today = LocalDate.now()
        granted = Sms.granted(this)
        lifecycleScope.launch(Dispatchers.IO) {
            if (Sms.granted(applicationContext)) runCatching { Sms.catchUp(applicationContext) }
            Store.updateWorld { w -> w.each { Engine.issueCharge(it, LocalDate.now()) } }
            Updater.check(false)
        }
    }
}

private const val BARS = 0xFFE6EAF4.toInt()
private const val BARS_DARK = 0xFF10141F.toInt()

@Composable
private fun Modifier.safeDrawingPaddingBars() = windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))

@Composable
fun Root(
    s: AppState, granted: Boolean, today: LocalDate, target: String?, targetDone: () -> Unit, note: String?, noteDone: () -> Unit,
    askSms: () -> Unit, rescan: (Boolean) -> Unit, message: (String) -> Unit,
    up: UpdateState = UpdateState(), checkUpdate: (() -> Unit) -> Unit = {}, downloadUpdate: () -> Unit = {}, installUpdate: () -> Unit = {}, buildings: List<BuildingInfo> = emptyList(),
) {
    var stack by rememberSaveable(stateSaver = listSaver({ it }, { it })) { mutableStateOf(listOf("home")) }
    val holder = rememberSaveableStateHolder()
    val nav = remember {
        Nav({ if (stack.last() != it) stack = stack + it }, { if (stack.size > 1) { holder.removeState("${stack.size}${stack.last()}"); stack = stack.dropLast(1) } },
            { f -> runCatching { Store.update(f) }.onFailure { message("ذخیره نشد؛ حافظهٔ گوشی را بررسی کنید") } }, message, askSms, rescan, checkUpdate, downloadUpdate, installUpdate,
            { f -> runCatching { Store.updateWorld(f) }.onFailure { message("ذخیره نشد؛ حافظهٔ گوشی را بررسی کنید") } })
    }
    LaunchedEffect(target) { if (target != null) { stack = listOf("home", if (target == "inbox") "inbox" else "unit:$target"); targetDone() } }
    BackHandler(stack.size > 1) { nav.back() }
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(note) { if (note != null) { val n = note; noteDone(); snack.currentSnackbarData?.dismiss(); scope.launch { snack.showSnackbar(n) } } }

    Surface(Modifier.fillMaxSize().background(Color(if (LocalDark.current) BARS_DARK else BARS)).safeDrawingPaddingBars(), color = MaterialTheme.colorScheme.background) {
        Box {
            AnimatedContent(stack, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "page", contentKey = { "${it.size}${it.last()}" }) { st ->
                holder.SaveableStateProvider("${st.size}${st.last()}") { Screen(st.last(), s, nav, granted, today, up, buildings) }
            }
            SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
        }
    }
}

@Composable
fun Screen(route: String, s: AppState, nav: Nav, granted: Boolean, today: LocalDate, up: UpdateState = UpdateState(), buildings: List<BuildingInfo> = emptyList()) {
    val a = route.split(":")
    val unit = a.getOrNull(1)?.let(s::unit)
    when (a[0]) {
        "home" -> Home(s, nav, granted, today, up, buildings)
        "units" -> UnitsScreen(s, nav)
        "backup" -> BackupScreen(nav, today)
        "unit" -> if (unit != null) UnitScreen(s, unit, nav, today) else Gone(nav)
        "edit" -> if (unit != null) UnitEditScreen(s, unit, nav, granted) else Gone(nav)
        "slot" -> if (unit != null) SlotScreen(s, unit, BillType.valueOf(a[2]), nav, today) else Gone(nav)
        "bill" -> s.bills.find { it.id == a[1] }?.let { BillScreen(s, it, nav, today) } ?: Gone(nav)
        "form" -> if (unit != null) BillForm(s, unit, BillType.valueOf(a[2]), s.bills.find { it.id == a[3] }, a.getOrNull(4)?.let { i -> s.inbox.find { it.id == i } }, nav) else Gone(nav)
        "scan" -> if (unit != null && a.size > 2) BillScanScreen(s, unit, BillType.valueOf(a[2]), nav) else ScanScreen(s, unit, nav)
        "inbox" -> InboxScreen(s, nav)
        "charges" -> ChargesScreen(s, nav, today)
        "settings" -> SettingsScreen(s, nav, granted)
        "payapp" -> PayAppScreen(s, nav)
    }
}

/** موردی که صفحه‌اش باز بود دیگر وجود ندارد */
@Composable
private fun Gone(nav: Nav) = Page("پیدا نشد", nav) { Text("این مورد حذف شده است.") }
