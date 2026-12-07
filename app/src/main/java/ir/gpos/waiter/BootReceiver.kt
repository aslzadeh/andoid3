package ir.gpos.waiter

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import ir.gpos.waiter.data.Prefs

/** بعد از روشن‌شدن دستگاه یا به‌روزرسانی برنامه، اگر گارسون وارد شده بود، سرویس اعلان دوباره بالا می‌آید. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (Prefs.baseUrl(c).isNotEmpty() && Prefs.hasSession(c))
            try { ContextCompat.startForegroundService(c, Intent(c, WaiterService::class.java)) } catch (e: Exception) { }
    }
}
