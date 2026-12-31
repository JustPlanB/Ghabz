package ir.ghabz.app.out

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.*
import ir.ghabz.app.MainActivity
import ir.ghabz.app.R
import ir.ghabz.app.core.*
import ir.ghabz.app.data.Store
import ir.ghabz.app.sms.Sms
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

object Notify {
    private const val BILLS = "bills"
    private const val REMIND = "remind"

    fun channels(c: Context) {
        c.getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(
            NotificationChannel(BILLS, "قبض تازه", NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(REMIND, "یادآوری مهلت پرداخت", NotificationManager.IMPORTANCE_HIGH),
        ))
    }

    /** نام ساختمان فقط وقتی چند ساختمان هست نوشته می‌شود */
    private fun at(w: World, id: String) = if (w.buildings.size > 1) "، " + w.view(id).settings.buildingName else ""

    fun event(c: Context, w: World, building: String, e: Event) {
        val s = w.view(building); val at = at(w, building)
        when (e) {
            is Event.NewBill -> {
                val b = s.bills.find { it.id == e.billId } ?: return
                val u = s.unit(b.unitId) ?: return
                val text = buildString {
                    append(Fa.money(b.amount, s.settings.toman))
                    b.due?.let { append("، مهلت ${Fa.date(it)}") }
                    Engine.anomaly(s, b)?.let { append("\n${Fa.digits("${it.percent}")}٪ بیشتر از معمول") }
                }
                post(c, b.id.hashCode(), BILLS, "قبض ${b.type.fa} ${u.name}$at", text, u.id, building)
            }
            is Event.Paid -> {
                val b = s.bills.find { it.id == e.billId } ?: return
                post(c, b.id.hashCode(), BILLS, "قبض ${b.type.fa} ${s.unit(b.unitId)?.name}$at پرداخت شد", Fa.money(b.amount, s.settings.toman), b.unitId, building)
            }
            is Event.NeedsReview -> post(c, 1, BILLS, "یک پیامک قبض نیاز به بررسی دارد", e.item.reason.fa, "inbox", building)
        }
    }

    fun remind(c: Context, w: World, today: LocalDate) = w.buildings.forEach { x ->
        val s = w.view(x.id)
        for (b in Engine.toRemind(s, today)) {
            val left = b.due!! - today.toEpochDay()
            val whenText = when {
                left == 0L -> "امروز آخرین مهلت است"
                left == 1L -> "فردا آخرین مهلت است"
                left > 0 -> "${Fa.digits("$left")} روز تا پایان مهلت"
                else -> "${Fa.digits("${-left}")} روز از مهلت گذشته"
            }
            post(c, b.id.hashCode(), REMIND, "قبض ${b.type.fa} ${s.unit(b.unitId)?.name}${at(w, x.id)}: $whenText", Fa.money(b.amount, s.settings.toman), b.unitId, x.id)
        }
    }

    @SuppressLint("MissingPermission")
    private fun post(c: Context, id: Int, channel: String, title: String, text: String, target: String, building: String) {
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = Intent(c, MainActivity::class.java).putExtra("open", target).putExtra("building", building).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val n = NotificationCompat.Builder(c, channel).setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(Fa.digits(title)).setContentText(Fa.digits(text)).setStyle(NotificationCompat.BigTextStyle().bigText(Fa.digits(text)))
            .setColor(0xFF52B2EF.toInt()).setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(c, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .build()
        NotificationManagerCompat.from(c).notify(id, n)
    }
}

/** روزی یک بار، حدود ۱۰ صبح: پیامک‌های ازدست‌رفته، شارژ ماه و یادآوری */
class DailyWorker(c: Context, p: WorkerParameters) : Worker(c, p) {
    override fun doWork(): Result {
        Store.init(applicationContext)
        val today = LocalDate.now()
        Sms.catchUp(applicationContext)
        Store.updateWorld { w -> w.each { Engine.issueCharge(it, today) } }
        Notify.remind(applicationContext, Store.world.value, today)
        return Result.success()
    }

    companion object {
        fun schedule(c: Context) {
            val now = LocalDateTime.now()
            var next = now.toLocalDate().atTime(10, 0)
            if (!next.isAfter(now)) next = next.plusDays(1)
            WorkManager.getInstance(c).enqueueUniquePeriodicWork(
                "daily", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<DailyWorker>(1, TimeUnit.DAYS)
                    .setInitialDelay(Duration.between(now, next)).build(),
            )
        }
    }
}
