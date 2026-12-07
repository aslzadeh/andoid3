@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package ir.gpos.waiter.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.gpos.waiter.AppViewModel
import ir.gpos.waiter.Locator
import ir.gpos.waiter.Screen
import ir.gpos.waiter.data.*

private fun launch(ctx: Context, i: Intent) { try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { } }

/** باز کردن برنامه‌ی نقشه روی آدرس مشتری؛ اگر موقعیت دستگاه معلوم باشد نقشه از همان‌جا شروع می‌شود. */
private fun navigate(ctx: Context, address: String) {
    val loc = Locator.lastKnown(ctx)
    val q = Uri.encode(address)
    val uri = if (loc != null) "geo:${loc.latitude},${loc.longitude}?q=$q" else "geo:0,0?q=$q"
    launch(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(uri)))
}

@Composable
fun DetailScreen(vm: AppViewModel, id: Int) {
    val ctx = LocalContext.current
    val d = vm.detail?.takeIf { it.id == id }
    val st = LocalStatus.current
    var tableSheet by remember { mutableStateOf(false) }
    var noteFor by remember { mutableStateOf<Int?>(null) }          // -1 = توضیح سفارش، بقیه = شناسه‌ی ردیف
    var delete by remember { mutableStateOf<OrderLine?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                Row(Modifier.statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "بازگشت") }
                    Text("سفارش " + fa(id), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    if (d != null) {
                        val c = when (d.prepStatus) { "Ready" -> st.ready; "Preparing" -> st.warn; "Delivered" -> st.success; else -> MaterialTheme.colorScheme.outline }
                        StatusPill(PREP_LABEL[d.prepStatus] ?: d.prepStatus, c)
                        Spacer(Modifier.width(8.dp))
                    }
                }
                OfflineBanner(!vm.online)
            }
        },
        bottomBar = {
            if (d != null) Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 3.dp) {
                Row(Modifier.navigationBarsPadding().padding(12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("جمع کل", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(toman(d.total), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = MaterialTheme.colorScheme.primary)
                    }
                    Button(onClick = { vm.startAdd(d.id) }, Modifier.height(52.dp)) { Icon(Icons.Rounded.AddShoppingCart, null); Spacer(Modifier.width(8.dp)); Text("افزودن کالا") }
                }
            }
        },
    ) { pad ->
        when {
            vm.detailGone -> EmptyState(Icons.Rounded.TaskAlt, "این سفارش بسته شده است", "احتمالاً در صندوق تسویه شده.", Modifier.padding(pad))
            d == null -> Box(Modifier.padding(pad).fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            else -> LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    AppCard(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(when (d.orderType) { "Delivery" -> Icons.Rounded.DeliveryDining; "Takeaway" -> Icons.Rounded.ShoppingBag; else -> Icons.Rounded.TableRestaurant }, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(d.tableName ?: TYPE_LABEL[d.orderType] ?: "", style = MaterialTheme.typography.titleLarge)
                                Text(listOfNotNull(TYPE_LABEL[d.orderType], d.floor, ago(d.createdAt).ifBlank { null }).joinToString(" · "), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (d.orderType == "DineIn") OutlinedButton(onClick = { tableSheet = true }) { Icon(Icons.Rounded.SwapHoriz, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("جابه‌جایی") }
                        }
                        if (!d.customerName.isNullOrBlank()) {
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                InfoRow(Icons.Rounded.Person, d.customerName + (d.customerPhone?.let { " · " + faDigits(it) } ?: ""), Modifier.weight(1f))
                                val ph = d.customerPhone
                                if (!ph.isNullOrBlank()) FilledTonalIconButton(onClick = { launch(ctx, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + latinDigits(ph)))) }) { Icon(Icons.Rounded.Call, "تماس") }
                            }
                        }
                        if (!d.deliveryAddress.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                InfoRow(Icons.Rounded.Place, d.deliveryAddress, Modifier.weight(1f))
                                FilledTonalIconButton(onClick = { navigate(ctx, d.deliveryAddress) }) { Icon(Icons.Rounded.Directions, "مسیریابی") }
                            }
                        }
                        if (!d.waiterName.isNullOrBlank()) { Spacer(Modifier.height(8.dp)); InfoRow(Icons.Rounded.Badge, "ثبت‌کننده: " + d.waiterName) }
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(onClick = { noteFor = -1 }, Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.StickyNote2, null); Spacer(Modifier.width(8.dp)); Text(d.note ?: "توضیح سفارش", maxLines = 1)
                        }
                    }
                }
                item {
                    AppCard(Modifier.fillMaxWidth()) {
                        Text("وضعیت آماده‌سازی", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (k in listOf("None", "Preparing", "Ready", "Delivered")) FilterChip(
                                selected = d.prepStatus == k, onClick = { if (d.prepStatus != k) vm.setStatus(d.id, k) }, label = { Text(PREP_LABEL[k] ?: k) },
                            )
                        }
                    }
                }
                item { SectionHeader("اقلام (${fa(d.items.sumOf { it.qty })})") }
                items(d.items, key = { it.id }) { l ->
                    AppCard(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(l.name, fontWeight = FontWeight.Bold)
                                Text(toman(l.unitPrice) + " × " + fa(l.qty), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(toman(l.unitPrice * l.qty), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            QtyStepper(l.qty, { if (l.qty <= 1) delete = l else vm.setItemQty(d.id, l.id, l.qty - 1) }, { vm.setItemQty(d.id, l.id, l.qty + 1) }, compact = true)
                            Spacer(Modifier.weight(1f))
                            AssistChip(onClick = { noteFor = l.id }, label = { Text(l.note ?: "توضیح", maxLines = 1, modifier = Modifier.widthIn(max = 160.dp)) }, leadingIcon = { Icon(Icons.Rounded.Edit, null, Modifier.size(16.dp)) })
                        }
                    }
                }
                item { Spacer(Modifier.height(72.dp)) }
            }
        }
    }
    if (tableSheet && d != null) TablePickerSheet(vm.tables, d.tableId, true, { t -> tableSheet = false; vm.moveTable(d.id, t?.id) }, { tableSheet = false })
    delete?.let { l ->
        AlertDialog(
            onDismissRequest = { delete = null }, title = { Text("حذف از سفارش") }, text = { Text("«${l.name}» از این سفارش حذف شود؟") },
            confirmButton = { TextButton(onClick = { delete = null; vm.setItemQty(id, l.id, 0) }) { Text("حذف", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { delete = null }) { Text("انصراف") } },
        )
    }
    noteFor?.let { nid ->
        if (nid == -1) NoteDialog("توضیح سفارش", d?.note ?: "", ORDER_QUICK, { v -> vm.setOrderNote(id, v); noteFor = null }, { noteFor = null })
        else NoteDialog("توضیح کالا", d?.items?.firstOrNull { it.id == nid }?.note ?: "", ITEM_QUICK, { v -> vm.setItemNote(id, nid, v); noteFor = null }, { noteFor = null })
    }
}
