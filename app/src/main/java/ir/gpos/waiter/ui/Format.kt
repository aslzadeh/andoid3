@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package ir.gpos.waiter.ui

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val FA = "۰۱۲۳۴۵۶۷۸۹"

fun faDigits(s: String): String {
    val sb = StringBuilder(s.length)
    for (ch in s) sb.append(if (ch in '0'..'9') FA[ch - '0'] else ch)
    return sb.toString()
}
/** ۴۵٬۰۰۰ */
fun fa(n: Long): String {
    val neg = n < 0; val s = Math.abs(n).toString()
    val sb = StringBuilder()
    for ((i, ch) in s.withIndex()) { if (i > 0 && (s.length - i) % 3 == 0) sb.append('٬'); sb.append(ch) }
    return (if (neg) "−" else "") + faDigits(sb.toString())
}
fun fa(n: Int) = faDigits(n.toString())
fun toman(n: Long) = fa(n) + " تومان"

/** ورودی ممکن است ارقام فارسی/عربی داشته باشد؛ همه را به لاتین برمی‌گرداند. */
fun latinDigits(s: String): String {
    val sb = StringBuilder(s.length)
    for (ch in s) sb.append(when (ch) { in '۰'..'۹' -> '0' + (ch - '۰'); in '٠'..'٩' -> '0' + (ch - '٠'); else -> ch })
    return sb.toString()
}

private val parser = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
/** زمان ساخت سفارش (متن ISO سرور) ← میلی‌ثانیه؛ null اگر خوانده نشد. */
fun parseServerTime(iso: String): Long? = try {
    if (iso.length < 19) null else synchronized(parser) { parser.parse(iso.substring(0, 19).replace('T', ' '))?.time }
} catch (e: Exception) { null }

fun minutesSince(iso: String): Int? = parseServerTime(iso)?.let { ((System.currentTimeMillis() - it) / 60000).toInt().coerceAtLeast(0) }
/** «۵ دقیقه پیش» */
fun ago(iso: String): String {
    val m = minutesSince(iso) ?: return ""
    return when {
        m < 1 -> "همین الان"
        m < 60 -> fa(m) + " دقیقه پیش"
        m < 1440 -> fa(m / 60) + " ساعت پیش"
        else -> fa(m / 1440) + " روز پیش"
    }
}
fun clock(iso: String): String = parseServerTime(iso)?.let { faDigits(SimpleDateFormat("HH:mm", Locale.US).format(Date(it))) } ?: ""
