package ir.gpos.waiter

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.ContextCompat
import ir.gpos.waiter.data.Api
import ir.gpos.waiter.data.Prefs
import ir.gpos.waiter.data.UnauthorizedException

/**
 * سرویس پیش‌زمینه: هر ~۳ ثانیه رویدادهای «آماده شد» آشپزخانه را از سرور شبکه‌ی داخلی می‌گیرد
 * و وقتی برنامه جلوی چشم نیست اعلان (با صدا و لرزش) نشان می‌دهد. به گوگل/اینترنت نیازی ندارد.
 */
class WaiterService : Service() {
    @Volatile private var running = false
    private var thread: Thread? = null
    private var cpu: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null

    private val lastAlert = HashMap<Int, Long>()
    private var prevStatus: Map<Int, String>? = null

    companion object {
        fun start(c: Context) = try { ContextCompat.startForegroundService(c, Intent(c, WaiterService::class.java)) } catch (e: Exception) { }
        fun stop(c: Context) { c.stopService(Intent(c, WaiterService::class.java)) }
        private const val OK_TEXT = "متصل به سرور — اعلان «آماده تحویل» فعال است"
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Notifier.ensureChannels(this)
        val n = Notifier.service(this, OK_TEXT)
        if (Build.VERSION.SDK_INT >= 34) startForeground(Notifier.SERVICE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(Notifier.SERVICE_ID, n)
        if (!running) {
            running = true
            cpu = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "gpos:waiter").apply { acquire() }
            wifi = (applicationContext.getSystemService(WIFI_SERVICE) as WifiManager)
                .createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "gpos:waiter").apply { acquire() }
            thread = Thread { loop() }.also { it.isDaemon = true; it.start() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false; thread?.interrupt()
        try { cpu?.release() } catch (e: Exception) { }
        try { wifi?.release() } catch (e: Exception) { }
        super.onDestroy()
    }

    private fun loop() {
        var fails = 0; var lastMine = 0L; var offlineShown = false
        while (running) {
            try {
                if (!Prefs.hasSession(this)) { stopSelf(); return }
                val base = Prefs.baseUrl(this)
                try { pollEvents(base) } catch (e: UnauthorizedException) { relogin(base); continue }
                if (System.currentTimeMillis() - lastMine > 8000) { lastMine = System.currentTimeMillis(); pollMine(base) }
                if (offlineShown) { Notifier.updateService(this, OK_TEXT); offlineShown = false }
                fails = 0
                Thread.sleep(3000)
            } catch (e: InterruptedException) { return }
            catch (e: Exception) {
                fails++
                if (fails == 5 && !offlineShown) { Notifier.updateService(this, "ارتباط با سرور قطع است — در حال تلاش مجدد…"); offlineShown = true }
                try { Thread.sleep((3000L * fails).coerceAtMost(30000L)) } catch (ie: InterruptedException) { return }
            }
        }
    }

    /** توکن (۱۴ ساعته و در حافظه‌ی سرور) منقضی شده یا سرور ریست شده: با PIN ذخیره‌شده توکن تازه می‌گیریم. */
    private fun relogin(base: String) {
        val pin = Prefs.pin(this)
        val r = if (pin.isNotEmpty()) try { Api.login(base, pin) } catch (e: Exception) { null } else null
        if (r?.session != null) Prefs.setToken(this, r.token)
        else { Notifier.updateService(this, "نشست منقضی شد — برنامه را باز کنید و دوباره وارد شوید"); try { Thread.sleep(15000) } catch (e: InterruptedException) { running = false } }
    }

    private fun pollEvents(base: String) {
        val token = Prefs.token(this)
        val stored = Prefs.lastEvent(this)
        val r = Api.events(base, token, stored)
        if (stored < 0) { Prefs.setLastEvent(this, r.last); return }
        Prefs.setLastEvent(this, r.last)
        if (r.list.isEmpty()) return
        val mine = Api.orders(base, token, Prefs.userId(this), false).map { it.id }.toSet()
        val me = Prefs.userName(this).trim()
        for (e in r.list.takeLast(10)) {
            val id = e.optInt("orderId")
            val nm = e.optString("waiterName").replace(" (تبلت گارسون)", "").trim()
            if (id !in mine && !(nm.isNotEmpty() && nm == me)) continue
            val where = when (e.optString("orderType")) {
                "DineIn" -> e.optString("tableName").ifBlank { "سالن" }
                "Delivery" -> "ارسالی"; else -> "بیرون‌بر"
            }
            alert(id, where, e.optString("station"))
        }
    }

    /** مسیر دوم: تغییر وضعیت سفارش به «آماده». */
    private fun pollMine(base: String) {
        val list = Api.orders(base, Prefs.token(this), Prefs.userId(this), false)
        val now = list.associate { it.id to it.prepStatus }
        val prev = prevStatus
        if (prev != null) for (o in list) {
            if (prev[o.id] != null && prev[o.id] != "Ready" && now[o.id] == "Ready")
                alert(o.id, o.tableName ?: if (o.orderType == "Delivery") "ارسالی" else "بیرون‌بر", "")
        }
        prevStatus = now
    }

    private fun alert(orderId: Int, where: String, station: String) {
        val t = System.currentTimeMillis()
        if (AppState.foreground) { lastAlert[orderId] = t; return }               // خود اپ هنگام نمایش اعلان می‌دهد
        if (t - (lastAlert[orderId] ?: 0L) < 25000) return
        lastAlert[orderId] = t
        Notifier.ready(this, orderId, where, station)
    }
}
