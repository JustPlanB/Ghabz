package ir.ghabz.app

import android.content.Intent
import android.os.Looper
import android.provider.Telephony
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ir.ghabz.app.core.*
import ir.ghabz.app.data.Store
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class SmsReceiverTest {
    /** PDU دریافتی با متن فارسی (UCS-2) از شمارهٔ 98200010 */
    private fun pdu(text: String): ByteArray {
        val ud = text.toByteArray(Charsets.UTF_16BE)
        require(ud.size <= 140)
        // SMSC، نوع، فرستنده، PID/DCS، زمان
        val fixed = listOf(0x00, 0x04, 0x08, 0x91, 0x89, 0x02, 0x00, 0x01, 0x00, 0x08, 0x62, 0x21, 0x13, 0x21, 0x00, 0x00, 0x41)
        return (fixed + ud.size).map { it.toByte() }.toByteArray() + ud
    }

    @Test fun multipartPersianSmsBecomesBill() {
        val c = ApplicationProvider.getApplicationContext<android.app.Application>()
        Store.init(c)
        Store.update { s -> Engine.saveUnit(s, s.unit("u3")!!.copy(ids = mapOf(BillType.POWER to "9174639504124"))) }
        val parts = arrayOf("مشترک گرامی قبض برق\nشناسه قبض: ۹۱۷۴۶۳۹", "۵۰۴۱۲۴\nمبلغ قابل پرداخت: ۱۲۹,۰۰۰ ریال\nمهلت ۱۴۰۵/۱۰/۲۵")
        c.sendBroadcast(Intent(Telephony.Sms.Intents.SMS_RECEIVED_ACTION).setPackage(c.packageName)
            .putExtra("pdus", parts.map(::pdu).toTypedArray<Any>()).putExtra("format", "3gpp"))
        val end = System.currentTimeMillis() + 10_000
        while (Store.state.value.bills.isEmpty() && System.currentTimeMillis() < end) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(20) }
        val b = Store.state.value.bills.single()
        assertEquals("u3", b.unitId); assertEquals(129_000L, b.amount); assertEquals("+98200010", b.sender)
        assertTrue(java.io.File(c.filesDir, "ghabz.json").readText().contains("9174639504124"))
    }
}
