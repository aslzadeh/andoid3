@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package ir.gpos.waiter.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.gpos.waiter.AppViewModel
import ir.gpos.waiter.BuildConfig
import ir.gpos.waiter.data.*

@Composable
private fun SwitchRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold)
            if (sub.isNotEmpty()) Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun ProfileTab(vm: AppViewModel) {
    var confirmLogout by remember { mutableStateOf(false) }
    val s = vm.session
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        AppCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(60.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                    Text((s?.name ?: "؟").trim().take(1), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Column(Modifier.weight(1f)) {
                    Text(s?.name ?: "", style = MaterialTheme.typography.titleLarge)
                    Text(s?.role ?: "", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusPill(if (vm.online) "متصل" else "قطع", if (vm.online) LocalStatus.current.success else MaterialTheme.colorScheme.error)
            }
        }

        // ---- شیفت
        val sh = vm.shift
        if (sh != null && sh.state != "none") AppCard(Modifier.fillMaxWidth()) {
            val txt = when (sh.state) {
                "active" -> "شیفت ${sh.name}".trim() + " · پایان ${faDigits(sh.end)} · " + (if (sh.remainingMin >= 60) fa(sh.remainingMin / 60) + " ساعت و " else "") + fa(sh.remainingMin % 60) + " دقیقه مانده"
                "over" -> "شیفت تمام شده · " + fa(sh.overMin) + " دقیقه اضافه‌کاری"
                "notclocked" -> "شیفت ${sh.name} (${faDigits(sh.start)}–${faDigits(sh.end)}) — هنوز ورود نزده‌اید"
                else -> "شیفت بعدی ${sh.name}: ${faDigits(sh.start)} تا ${faDigits(sh.end)}"
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Schedule, null, tint = MaterialTheme.colorScheme.primary)
                Text(txt, fontWeight = FontWeight.Bold)
            }
            if (sh.state == "active" || sh.state == "over") { Spacer(Modifier.height(10.dp)); LinearProgressIndicator(progress = { sh.progress.coerceIn(0f, 1f) }, Modifier.fillMaxWidth().height(8.dp).clip(CircleShape)) }
        }

        // ---- پورسانت
        val cm = vm.commission
        if (cm != null && cm.enabled) AppCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Paid, null, tint = MaterialTheme.colorScheme.primary)
                Text("پورسانت من", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("امروز", toman(cm.today), Modifier.weight(1f))
                Stat("این ماه", toman(cm.month), Modifier.weight(1f))
                if (cm.bonus > 0) Stat("پاداش", toman(cm.bonus), Modifier.weight(1f))
            }
            for (p in cm.progress) {
                Spacer(Modifier.height(10.dp))
                Row { Text(p.name, Modifier.weight(1f), fontSize = 13.sp); Text(if (p.reached) "✓ رسیده" else fa(Math.round(p.current)) + " از " + fa(Math.round(p.target)), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                LinearProgressIndicator(progress = { if (p.target <= 0) 1f else (p.current / p.target).toFloat().coerceIn(0f, 1f) }, Modifier.fillMaxWidth().padding(top = 4.dp).height(6.dp).clip(CircleShape))
            }
        }

        // ---- ظاهر
        AppCard(Modifier.fillMaxWidth()) {
            Text("ظاهر برنامه", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((k, l) in listOf(0 to "مطابق سیستم", 1 to "روشن", 2 to "تیره")) FilterChip(selected = vm.theme == k, onClick = { vm.changeTheme(k) }, label = { Text(l) })
            }
            SwitchRow(Icons.Rounded.Map, "نقشه‌ی سالن", "نمایش میزها به شکل چیدمان واقعی", vm.mapView) { vm.setFlag(Prefs.K_MAP, it) }
            SwitchRow(Icons.Rounded.LightMode, "صفحه روشن بماند", "وقتی برنامه باز است صفحه خاموش نشود", vm.keepAwake) { vm.setFlag(Prefs.K_AWAKE, it) }
        }

        // ---- اعلان‌ها
        AppCard(Modifier.fillMaxWidth()) {
            Text("اعلان‌ها", style = MaterialTheme.typography.titleMedium)
            SwitchRow(Icons.Rounded.VolumeUp, "صدا", "هنگام آماده شدن سفارش (وقتی برنامه باز است)", vm.sound) { vm.setFlag(Prefs.K_SOUND, it) }
            SwitchRow(Icons.Rounded.Vibration, "لرزش", "", vm.vibrate) { vm.setFlag(Prefs.K_VIBRATE, it) }
            SwitchRow(Icons.Rounded.ScreenLockPortrait, "نمایش روی صفحه‌ی قفل", "روشن شدن صفحه هنگام آماده شدن سفارش", vm.lockAlerts) { vm.setFlag(Prefs.K_LOCK, it) }
        }

        // ---- مجوزها
        SectionHeader("مجوزهای دستگاه")
        PermissionsPanel(vm)

        // ---- سرور
        AppCard(Modifier.fillMaxWidth()) {
            InfoRow(Icons.Rounded.Dns, vm.base)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.changeServer() }) { Text("تغییر سرور") }
                OutlinedButton(onClick = { confirmLogout = true }, colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                    Icon(Icons.Rounded.Logout, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("خروج")
                }
            }
        }
        Text("gPos گارسون " + BuildConfig.VERSION_NAME, Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(24.dp))
    }
    if (confirmLogout) AlertDialog(
        onDismissRequest = { confirmLogout = false }, title = { Text("خروج از حساب") },
        text = { Text("بعد از خروج اعلان «آماده تحویل» تا ورود دوباره نمی‌رسد.") },
        confirmButton = { TextButton(onClick = { confirmLogout = false; vm.logout() }) { Text("خروج") } },
        dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("انصراف") } },
    )
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(12.dp)) {
            Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
        }
    }
}
