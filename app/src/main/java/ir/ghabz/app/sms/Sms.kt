package ir.ghabz.app.sms

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Telephony
import ir.ghabz.app.core.*
import ir.ghabz.app.data.Store
import ir.ghabz.app.out.Notify
import kotlin.concurrent.thread

object Sms {
    private const val DAY = 86_400_000L

    fun granted(c: Context) = listOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)
        .all { c.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    fun handle(c: Context, text: String, sender: String?, at: Long) {
        var event: Event? = null
        Store.update { s -> Engine.processSms(s, text, sender, at).also { event = it.second }.first }
        event?.let { Notify.event(c, Store.state.value, it) }
    }

    /**
     * مرور صندوق پیامک از زمان داده‌شده؛ تعداد قبض‌های تازه را برمی‌گرداند.
     * notify فقط برای جبران پیامک‌هایی است که گیرندهٔ زنده از دست داده.
     */
    @Synchronized
    fun scan(c: Context, since: Long, notify: Boolean): Int {
        if (!granted(c)) return 0
        val started = System.currentTimeMillis()
        val rows = ArrayList<Triple<String, String?, Long>>()
        c.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms.BODY, Telephony.Sms.ADDRESS, Telephony.Sms.DATE),
            "${Telephony.Sms.DATE} >= ?", arrayOf(since.toString()), "${Telephony.Sms.DATE} ASC",
        )?.use { q -> while (q.moveToNext()) q.getString(0)?.let { rows += Triple(it, q.getString(1), q.getLong(2)) } }
            ?: return 0
        val events = ArrayList<Event>()
        Store.update { s0 ->
            events.clear()
            var s = s0
            for ((t, a, d) in rows) Engine.processSms(s, t, a, d).let { (n, e) -> s = n; e?.let(events::add) }
            s.copy(lastScan = started)
        }
        if (notify) events.forEach { Notify.event(c, Store.state.value, it) }
        return events.count { it is Event.NewBill }
    }

    fun scanYear(c: Context) = scan(c, System.currentTimeMillis() - 365 * DAY, false)

    fun catchUp(c: Context) {
        val last = Store.state.value.lastScan
        if (last == 0L) scanYear(c) else scan(c, last - DAY, true)
    }

    /** پیامک از شمارهٔ شخصی: ممکن است قبض جعلی باشد */
    fun isPersonal(sender: String?): Boolean =
        sender != null && Regex("""^(?:\+98|0098|98|0)?9\d{9}$""").matches(Fa.normalize(sender).filterNot { it.isWhitespace() || it == '-' })
}

/** فقط می‌خواند؛ پیامک را مصرف یا متوقف نمی‌کند و برای برنامه‌های دیگر هم عادی می‌رسد */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (parts.isEmpty()) return
        val text = parts.joinToString("") { it.displayMessageBody.orEmpty() }
        val sender = parts[0].displayOriginatingAddress
        val pending = goAsync()
        thread {
            try {
                Store.init(context)
                Sms.handle(context, text, sender, System.currentTimeMillis())
            } finally { pending.finish() }
        }
    }
}
