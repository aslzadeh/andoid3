package ir.gpos.waiter.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** رمزنگاری کد پرسنلی با کلید Android Keystore (کلید از دستگاه بیرون نمی‌رود). */
object Secure {
    private const val ALIAS = "gpos_waiter_pin"
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return g.generateKey()
    }
    fun enc(s: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key())
        return Base64.encodeToString(c.iv + c.doFinal(s.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }
    fun dec(s: String): String = try {
        val b = Base64.decode(s, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b.copyOfRange(0, 12)))
        String(c.doFinal(b.copyOfRange(12, b.size)), Charsets.UTF_8)
    } catch (e: Exception) { "" }
}

/** تنظیمات و نشست ذخیره‌شده روی همین دستگاه. */
object Prefs {
    private fun sp(c: Context) = c.applicationContext.getSharedPreferences("gpos_waiter", Context.MODE_PRIVATE)

    fun baseUrl(c: Context): String = sp(c).getString("base", "") ?: ""
    fun setBaseUrl(c: Context, base: String) = sp(c).edit().putString("base", base).apply()

    fun token(c: Context): String = sp(c).getString("token", "") ?: ""
    fun setToken(c: Context, t: String) = sp(c).edit().putString("token", t).apply()
    fun userId(c: Context): Int = sp(c).getInt("uid", 0)
    fun userName(c: Context): String = sp(c).getString("uname", "") ?: ""
    fun role(c: Context): String = sp(c).getString("role", "") ?: ""
    fun pin(c: Context): String = Secure.dec(sp(c).getString("pin", "") ?: "")
    fun hasSession(c: Context) = userId(c) > 0 && token(c).isNotEmpty()
    fun session(c: Context): Session? = if (hasSession(c)) Session(userId(c), userName(c), role(c)) else null

    fun lastEvent(c: Context): Long = sp(c).getLong("last_event", -1L)
    fun setLastEvent(c: Context, v: Long) = sp(c).edit().putLong("last_event", v).apply()

    fun saveSession(c: Context, pin: String, s: Session, token: String) =
        sp(c).edit().putString("pin", if (pin.isNotEmpty()) Secure.enc(pin) else sp(c).getString("pin", ""))
            .putInt("uid", s.userId).putString("uname", s.name).putString("role", s.role).putString("token", token)
            .putLong("last_event", -1L).apply()

    fun clearSession(c: Context) =
        sp(c).edit().remove("pin").remove("uid").remove("uname").remove("role").remove("token").remove("last_event").apply()

    // ---- تنظیمات ظاهری و رفتاری
    fun flag(c: Context, k: String, def: Boolean) = sp(c).getBoolean(k, def)
    fun setFlag(c: Context, k: String, v: Boolean) = sp(c).edit().putBoolean(k, v).apply()
    const val K_SOUND = "sound"
    const val K_VIBRATE = "vibrate"
    const val K_AWAKE = "keep_awake"
    const val K_LOCK = "lock_alerts"
    const val K_MAP = "map_view"
    const val K_ONBOARDED = "onboarded"
    /** 0 = مطابق سیستم، 1 = روشن، 2 = تیره */
    fun themeMode(c: Context): Int = sp(c).getInt("theme", 0)
    fun setThemeMode(c: Context, v: Int) = sp(c).edit().putInt("theme", v).apply()

    /** «192.168.1.10» یا «192.168.1.10:5080» یا آدرس کامل ← «http://192.168.1.10:5080» */
    fun normalizeBase(raw: String): String {
        var s = raw.trim().trimEnd('/')
        if (s.isEmpty()) return ""
        if (!s.startsWith("http://") && !s.startsWith("https://")) s = "http://$s"
        val hostPart = s.substringAfter("://")
        if (!hostPart.contains(':') && !hostPart.contains('/')) s += ":5080"
        return s
    }
}
