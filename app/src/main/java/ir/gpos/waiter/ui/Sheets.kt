@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package ir.gpos.waiter.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.gpos.waiter.AppViewModel
import ir.gpos.waiter.data.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val ITEM_QUICK = listOf("بدون شکر", "شیرین کم", "شیرین زیاد", "گرم", "خنک", "بدون یخ", "دبل", "بدون خامه", "شیر جدا")
val ORDER_QUICK = listOf("عجله دارند", "بسته‌بندی شود", "سالاد/سس جدا", "مناسبت ویژه", "همه با هم سرو شود")

@Composable
fun BigSheet(onDismiss: () -> Unit, title: String, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp).navigationBarsPadding().imePadding()) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 12.dp))
            content()
        }
    }
}

// =============================================================== انتخاب میز
@Composable
fun TablePickerSheet(tables: List<Table>, currentTableId: Int?, allowNone: Boolean, onPick: (Table?) -> Unit, onDismiss: () -> Unit) {
    val floors = tables.map { it.floor }.distinct()
    var floor by remember { mutableStateOf(tables.firstOrNull { it.id == currentTableId }?.floor ?: floors.firstOrNull()) }
    val st = LocalStatus.current
    BigSheet(onDismiss, "انتخاب میز") {
        if (floors.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 10.dp)) {
            for (f in floors) FilterChip(selected = f == floor, onClick = { floor = f }, label = { Text(f.ifBlank { "سالن" }) })
        }
        LazyVerticalGrid(GridCells.Adaptive(110.dp), Modifier.heightIn(max = 460.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(tables.filter { floors.size <= 1 || it.floor == floor }, key = { it.id }) { t ->
                val busy = t.occupied && t.id != currentTableId
                val c = when { busy -> st.busy; t.reserved != null -> st.reserved; else -> st.free }
                OutlinedCard(
                    onClick = { if (!busy) onPick(t) }, enabled = !busy,
                    border = androidx.compose.foundation.BorderStroke(if (t.id == currentTableId) 2.5.dp else 1.dp, if (t.id == currentTableId) MaterialTheme.colorScheme.primary else c.copy(alpha = 0.6f)),
                ) {
                    Column(Modifier.padding(10.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(t.name, fontWeight = FontWeight.Bold)
                        Text(if (busy) "اشغال" else if (t.reserved != null) "رزرو" else "آزاد", color = c, fontSize = 12.sp)
                    }
                }
            }
        }
        if (allowNone) TextButton(onClick = { onPick(null) }, Modifier.padding(top = 8.dp)) { Text("بدون میز (بیرون‌بر/ارسالی)") }
    }
}

// =============================================================== انتخاب مشتری
@Composable
fun CustomerSheet(vm: AppViewModel, current: Customer?, onPick: (Customer?) -> Unit, onDismiss: () -> Unit) {
    var q by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Customer>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var creating by remember { mutableStateOf(false) }
    var nName by remember { mutableStateOf("") }
    var nPhone by remember { mutableStateOf("") }
    var nAddr by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(q) { loading = true; delay(300); results = vm.searchCustomers(latinDigits(q).trim()); loading = false }
    BigSheet(onDismiss, "مشتری") {
        if (!creating) {
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("جستجو با نام یا شماره تماس…") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) }, shape = MaterialTheme.shapes.large)
            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { creating = true; nName = if (q.any { it.isLetter() }) q else ""; nPhone = if (q.any { it.isDigit() }) q else "" }) {
                    Icon(Icons.Rounded.PersonAdd, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("مشتری جدید")
                }
                if (current != null) OutlinedButton(onClick = { onPick(null) }) { Text("بدون مشتری") }
            }
            if (loading && results.isEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())
            LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(results, key = { it.id }) { c ->
                    AppCard(Modifier.fillMaxWidth(), onClick = { onPick(c) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(c.name, fontWeight = FontWeight.Bold)
                                if (!c.phone.isNullOrBlank()) Text(faDigits(c.phone), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (!c.address.isNullOrBlank()) Text(c.address, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                            if (c.visits > 0) StatusPill(fa(c.visits) + " بار", MaterialTheme.colorScheme.secondary)
                        }
                    }
                }
            }
        } else {
            OutlinedTextField(nName, { nName = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("نام و نام خانوادگی") })
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(nPhone, { nPhone = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("شماره تماس") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(nAddr, { nAddr = it }, Modifier.fillMaxWidth(), label = { Text("آدرس (برای ارسالی)") }, minLines = 2)
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    if (nName.isBlank()) return@Button
                    scope.launch { vm.createCustomer(nName.trim(), latinDigits(nPhone).trim(), nAddr.trim())?.let { onPick(it) } }
                }) { Text("ثبت و انتخاب") }
                TextButton(onClick = { creating = false }) { Text("برگشت") }
            }
        }
    }
}

// =============================================================== توضیح (کالا یا سفارش)
@Composable
fun NoteDialog(title: String, initial: String, quick: List<String>, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var v by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(v, { v = it }, Modifier.fillMaxWidth(), minLines = 2, placeholder = { Text("توضیح…") })
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (qk in quick) AssistChip(onClick = { v = if (v.isBlank()) qk else "$v، $qk" }, label = { Text(qk) })
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(v.trim()) }) { Text("ذخیره") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } },
    )
}

// =============================================================== انتخاب اقلام پکیج
@Composable
fun PackageDialog(p: Product, available: (Int) -> Boolean, onAdd: (List<Pair<Int, Int>>) -> Unit, onDismiss: () -> Unit) {
    val slots = p.slots ?: return
    val opts = slots.map { s -> s.opts.filter { available(it.id) } }
    val sel = remember { mutableStateListOf<Int?>().also { l -> opts.forEach { o -> l.add(if (o.size == 1) o[0].id else null) } } }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(p.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(toman(p.price) + (p.was?.let { "   (بدون پکیج " + toman(it) + ")" } ?: ""), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                slots.forEachIndexed { i, s ->
                    Text((s.label.ifBlank { "انتخاب کنید" }) + if (s.qty > 1) " × " + fa(s.qty) else "", fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (o in opts[i]) FilterChip(selected = sel[i] == o.id, onClick = { sel[i] = o.id }, label = { Text(o.name) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = sel.all { it != null }, onClick = { onAdd(slots.mapIndexed { i, s -> sel[i]!! to s.qty }) }) { Text("افزودن به سبد") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } },
    )
}
