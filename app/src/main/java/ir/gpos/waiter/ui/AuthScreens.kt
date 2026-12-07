@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package ir.gpos.waiter.ui

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import ir.gpos.waiter.AppViewModel
import ir.gpos.waiter.Locator

@Composable
private fun Logo(size: Int = 84) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)))),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Rounded.RestaurantMenu, null, Modifier.size((size * 0.5).dp), tint = MaterialTheme.colorScheme.onPrimary) }
}

// =============================================================== راه‌اندازی سرور
@Composable
fun SetupScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    var addr by rememberSaveable { mutableStateOf(vm.base) }
    val wifi = remember(vm.permTick) { Locator.wifiName(ctx) }
    LaunchedEffect(vm.foundBase) { if (vm.foundBase.isNotEmpty()) addr = vm.foundBase }
    Box(Modifier.fillMaxSize().systemBarsPadding().imePadding(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 520.dp).verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Logo()
            Text("اتصال به سرور gPos", style = MaterialTheme.typography.headlineSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            Text(
                "این دستگاه و کامپیوتر صندوق باید به یک وای‌فای وصل باشند. آدرس را وارد کنید یا جستجوی خودکار را بزنید.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            )
            if (wifi != null) AssistChip(onClick = {}, label = { Text("وای‌فای: $wifi") }, leadingIcon = { Icon(Icons.Rounded.Wifi, null, Modifier.size(18.dp)) })
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                OutlinedTextField(
                    value = addr, onValueChange = { addr = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    label = { Text("Server address") }, placeholder = { Text("192.168.1.10:5080") },
                    textStyle = TextStyle(fontSize = 18.sp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    shape = MaterialTheme.shapes.large,
                )
            }
            if (vm.setupStatus.isNotEmpty()) Text(vm.setupStatus, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { vm.discover() }, enabled = !vm.discovering, modifier = Modifier.weight(1f).height(52.dp)) {
                    if (vm.discovering) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Icon(Icons.Rounded.Search, null)
                    Spacer(Modifier.width(8.dp)); Text("جستجوی خودکار")
                }
                Button(onClick = { vm.saveServer(addr) }, modifier = Modifier.weight(1f).height(52.dp)) {
                    Icon(Icons.Rounded.Check, null); Spacer(Modifier.width(8.dp)); Text("تست و ذخیره")
                }
            }
            if (vm.base.isNotEmpty()) TextButton(onClick = { vm.back().let { if (!it) vm.reset(if (vm.session != null) ir.gpos.waiter.Screen.Home else ir.gpos.waiter.Screen.Login) } }) { Text("انصراف") }
        }
    }
}

// =============================================================== مجوزها
private fun granted(c: Context, p: String) = ContextCompat.checkSelfPermission(c, p) == PackageManager.PERMISSION_GRANTED

private class Perm(val icon: ImageVector, val title: String, val why: String, val ok: Boolean, val action: () -> Unit)

/** مرکز مجوزها: همه‌ی مجوزهایی که اپ برای کار کامل لازم دارد، با وضعیت و دکمه‌ی اجازه. */
@Composable
fun PermissionsPanel(vm: AppViewModel) {
    val ctx = LocalContext.current
    val tick = vm.permTick
    val launcher = rememberActivityResultLauncherForPerms { vm.permTick++ }
    val nm = ctx.getSystemService(NotificationManager::class.java)
    val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
    fun open(i: Intent) { try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { } }

    val list = remember(tick) {
        val l = ArrayList<Perm>()
        val notifOk = if (Build.VERSION.SDK_INT >= 33) granted(ctx, Manifest.permission.POST_NOTIFICATIONS) else nm.areNotificationsEnabled()
        l += Perm(Icons.Rounded.NotificationsActive, "اعلان‌ها", "برای اعلان «سفارش آماده تحویل» با صدا و لرزش", notifOk) {
            if (Build.VERSION.SDK_INT >= 33 && !granted(ctx, Manifest.permission.POST_NOTIFICATIONS)) launcher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            else open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
        }
        l += Perm(Icons.Rounded.LocationOn, "موقعیت مکانی", "نام وای‌فای کافه، پیدا کردن سرور و مسیریابی سفارش‌های ارسالی", Locator.hasLocation(ctx)) {
            launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
        if (Build.VERSION.SDK_INT >= 33) l += Perm(Icons.Rounded.Wifi, "دستگاه‌های نزدیک (وای‌فای)", "جستجوی سریع‌تر سرور در شبکه‌ی کافه", granted(ctx, Manifest.permission.NEARBY_WIFI_DEVICES)) {
            launcher.launch(arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES))
        }
        l += Perm(Icons.Rounded.BatteryChargingFull, "معافیت از بهینه‌سازی باتری", "تا اندروید اتصال به سرور را وقتی صفحه خاموش است نبُرد", pm.isIgnoringBatteryOptimizations(ctx.packageName)) {
            try { ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            catch (e: Exception) { open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        }
        if (Build.VERSION.SDK_INT >= 34) l += Perm(Icons.Rounded.ScreenLockPortrait, "نمایش اعلان روی صفحه‌ی قفل", "روشن شدن صفحه هنگام آماده شدن سفارش", nm.canUseFullScreenIntent()) {
            open(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${ctx.packageName}")))
        }
        l
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (p in list) AppCard(container = MaterialTheme.colorScheme.surfaceContainer) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(if (p.ok) LocalStatus.current.success.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) { Icon(p.icon, null, tint = if (p.ok) LocalStatus.current.success else MaterialTheme.colorScheme.onSurfaceVariant) }
                Column(Modifier.weight(1f)) {
                    Text(p.title, style = MaterialTheme.typography.titleSmall)
                    Text(p.why, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (p.ok) Icon(Icons.Rounded.CheckCircle, "فعال", tint = LocalStatus.current.success)
                else FilledTonalButton(onClick = p.action) { Text("اجازه") }
            }
        }
    }
}

@Composable
private fun rememberActivityResultLauncherForPerms(onDone: () -> Unit) =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onDone() }

@Composable
fun OnboardScreen(vm: AppViewModel) {
    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp).widthIn(max = 640.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Logo(64)
        Text("آماده‌سازی دستگاه", style = MaterialTheme.typography.headlineSmall)
        Text(
            "برای اینکه اعلان‌ها دیر نرسند و همه‌ی امکانات کار کنند، این مجوزها را یک‌بار بدهید. بعداً هم از بخش «پروفایل» قابل تغییر است.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        PermissionsPanel(vm)
        Button(onClick = { vm.finishOnboarding() }, modifier = Modifier.fillMaxWidth().height(54.dp)) { Text("ادامه", fontSize = 16.sp) }
    }
}

// =============================================================== ورود با PIN
@Composable
fun LoginScreen(vm: AppViewModel) {
    var pin by rememberSaveable { mutableStateOf("") }
    val haptic = LocalHapticFeedback.current
    val ctx = LocalContext.current
    fun tap() { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    Box(Modifier.fillMaxSize().systemBarsPadding(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Logo(72)
            Text(if (vm.cafeName.isNotBlank()) vm.cafeName else "gPos", style = MaterialTheme.typography.headlineSmall)
            Text("کد پرسنلی خود را وارد کنید", color = MaterialTheme.colorScheme.onSurfaceVariant)
            PinDots(pin.length, error = vm.loginError.isNotEmpty())
            Text(vm.loginError.ifEmpty { " " }, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center, modifier = Modifier.heightIn(min = 24.dp))
            if (vm.loginBusy) CircularProgressIndicator(Modifier.size(36.dp))
            else PinPad(
                onDigit = { if (pin.length < 10) { pin += it; tap(); vm.loginError = "" } },
                onBackspace = { pin = pin.dropLast(1); tap() },
                onSubmit = { val p = latinDigits(pin); pin = ""; vm.login(p) },
                enabled = !vm.loginBusy,
            )
            TextButton(onClick = { vm.changeServer() }) {
                Icon(Icons.Rounded.Dns, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("تغییر سرور")
            }
        }
    }
}
