package ir.gpos.waiter

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.wifi.WifiManager
import androidx.core.content.ContextCompat

/** موقعیت مکانی و نام وای‌فای (بدون سرویس‌های گوگل). */
object Locator {
    fun hasLocation(c: Context) =
        ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** آخرین موقعیت شناخته‌شده‌ی دستگاه؛ null اگر مجوز یا موقعیتی نباشد. */
    @SuppressLint("MissingPermission")
    fun lastKnown(c: Context): Location? {
        if (!hasLocation(c)) return null
        return try {
            val lm = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            lm.getProviders(true).mapNotNull { try { lm.getLastKnownLocation(it) } catch (e: Exception) { null } }.maxByOrNull { it.time }
        } catch (e: Exception) { null }
    }

    /** نام وای‌فایی که دستگاه به آن وصل است (نیاز به مجوز موقعیت). */
    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    fun wifiName(c: Context): String? {
        if (!hasLocation(c)) return null
        return try {
            val wm = c.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            wm.connectionInfo?.ssid?.trim('"')?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
        } catch (e: Exception) { null }
    }
}
