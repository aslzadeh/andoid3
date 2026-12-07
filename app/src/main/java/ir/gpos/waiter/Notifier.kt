package ir.gpos.waiter

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import ir.gpos.waiter.data.Prefs

object Notifier {
    const val CH_READY = "ready_v2"
    const val CH_SERVICE = "service_v1"
    const val SERVICE_ID = 1
    private val readyIds = java.util.Collections.synchronizedSet(HashSet<Int>())

    fun ensureChannels(c: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = c.getSystemService(NotificationManager::class.java)
        val snd = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        nm.createNotificationChannel(NotificationChannel(CH_READY, "آماده تحویل", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "وقتی سفارش شما از آشپزخانه/بار آماده شد"
            enableVibration(true); vibrationPattern = longArrayOf(0, 250, 120, 250, 120, 400)
            setSound(snd, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            setShowBadge(true)
        })
        nm.createNotificationChannel(NotificationChannel(CH_SERVICE, "اتصال به سرور", NotificationManager.IMPORTANCE_LOW).apply {
            description = "نشان می‌دهد برنامه برای دریافت اعلان‌ها به سرور وصل است"
            setShowBadge(false)
        })
    }

    private fun open(c: Context, orderId: Int): PendingIntent {
        val i = Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(MainActivity.EXTRA_ORDER, orderId)
        return PendingIntent.getActivity(c, orderId, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun service(c: Context, text: String) = NotificationCompat.Builder(c, CH_SERVICE)
        .setSmallIcon(R.drawable.ic_stat).setContentTitle("gPos گارسون").setContentText(text)
        .setOngoing(true).setPriority(NotificationCompat.PRIORITY_LOW).setContentIntent(open(c, 0)).build()

    fun updateService(c: Context, text: String) =
        c.getSystemService(NotificationManager::class.java).notify(SERVICE_ID, service(c, text))

    fun ready(c: Context, orderId: Int, where: String, station: String?) {
        readyIds.add(orderId)
        val pi = open(c, orderId)
        val b = NotificationCompat.Builder(c, CH_READY)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("✓ آماده تحویل — $where")
            .setContentText("سفارش $orderId" + if (!station.isNullOrBlank()) " · $station" else "")
            .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true).setContentIntent(pi)
            .addAction(0, "باز کردن سفارش", pi)
        val nm = c.getSystemService(NotificationManager::class.java)
        // نمایش روی صفحه‌ی قفل (اگر گارسون در تنظیمات خاموش نکرده و اندروید ۱۴ اجازه‌اش را داده باشد)
        val canFull = Prefs.flag(c, Prefs.K_LOCK, true) && (Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent())
        if (canFull) b.setFullScreenIntent(pi, true)
        nm.notify(1000 + orderId, b.build())
    }

    fun cancelReady(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        synchronized(readyIds) { readyIds.forEach { nm.cancel(1000 + it) }; readyIds.clear() }
    }

    private var tone: Ringtone? = null
    /** صدا و لرزش وقتی برنامه روی صفحه است (اعلان سیستمی در این حالت ساکت است). */
    fun inAppAlert(c: Context) {
        try {
            if (Prefs.flag(c, Prefs.K_SOUND, true)) {
                tone?.stop()
                tone = RingtoneManager.getRingtone(c, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.also { it.play() }
            }
            if (Prefs.flag(c, Prefs.K_VIBRATE, true)) buzz(c, longArrayOf(0, 200, 100, 200, 100, 350))
        } catch (e: Exception) { }
    }

    @Suppress("DEPRECATION")
    fun buzz(c: Context, pattern: LongArray) {
        try {
            val v: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
                (c.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                c.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (v == null || !v.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(pattern, -1))
            else v.vibrate(pattern, -1)
        } catch (e: Exception) { }
    }
}
