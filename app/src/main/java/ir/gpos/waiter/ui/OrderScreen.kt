@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package ir.gpos.waiter.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.gpos.waiter.AppViewModel
import ir.gpos.waiter.data.*

private fun normFa(s: String) = latinDigits(s).replace('ي', 'ی').replace('ك', 'ک').replace('‌', ' ').lowercase().trim()

@Composable
fun OrderScreen(vm: AppViewModel) {
    val d = vm.draft ?: return
    var cartOpen by remember { mutableStateOf(false) }
    val count = cartCount(vm.cart)
    val total = cartTotal(vm.cart)
    val title = if (d.mode == "add") "افزودن به سفارش " + fa(d.orderId ?: 0) else when (d.type) {
        "Takeaway" -> "سفارش بیرون‌بر"; "Delivery" -> "سفارش ارسالی"
        else -> if (d.table != null) "سفارش ${d.table.name}" else "سفارش داخل سالن"
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                Column {
                    Row(Modifier.statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "بازگشت") }
                        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OfflineBanner(!vm.online)
                }
            },
            bottomBar = {
                if (!wide && count > 0) Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 3.dp) {
                    Row(Modifier.navigationBarsPadding().padding(12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(fa(count) + " قلم", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(toman(total), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        }
                        Button(onClick = { cartOpen = true }, Modifier.height(52.dp)) {
                            Icon(Icons.Rounded.ShoppingCart, null); Spacer(Modifier.width(8.dp)); Text("سبد و ثبت")
                        }
                    }
                }
            },
        ) { pad ->
            Row(Modifier.padding(pad).fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxHeight()) { MenuPane(vm) }
                if (wide) {
                    VerticalDivider()
                    Surface(Modifier.width(400.dp).fillMaxHeight(), color = MaterialTheme.colorScheme.surfaceContainerLow) { CartPane(vm) }
                }
            }
        }
        if (cartOpen && !wide) ModalBottomSheet(
            onDismissRequest = { cartOpen = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) { Box(Modifier.fillMaxHeight(0.92f)) { CartPane(vm) } }
    }
}

// =============================================================== منو
@Composable
private fun MenuPane(vm: AppViewModel) {
    var cat by rememberSaveable { mutableStateOf(0) }
    var q by rememberSaveable { mutableStateOf("") }
    var pkgFor by remember { mutableStateOf<Product?>(null) }
    val menu = vm.menu
    val nq = normFa(q)
    val shown = menu.products.filter { p ->
        (nq.isNotEmpty() || cat == 0 || p.categoryId == cat) && (nq.isEmpty() || normFa(p.name).contains(nq) || normFa(p.desc).contains(nq))
    }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), singleLine = true, shape = MaterialTheme.shapes.large,
            placeholder = { Text("جستجوی کالا…") }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = { if (q.isNotEmpty()) IconButton(onClick = { q = "" }) { Icon(Icons.Rounded.Close, "پاک") } },
        )
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { FilterChip(selected = cat == 0, onClick = { cat = 0 }, label = { Text("همه") }) }
            items(menu.categories, key = { it.id }) { c ->
                FilterChip(selected = cat == c.id, onClick = { cat = c.id }, label = { Text((if (c.icon.isNotBlank()) c.icon + " " else "") + c.name) })
            }
        }
        when {
            !vm.menuLoaded -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            shown.isEmpty() -> EmptyState(Icons.Rounded.SearchOff, "کالایی پیدا نشد")
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(168.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 110.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(shown, key = { it.id }) { p ->
                    val line = vm.cart.firstOrNull { it.p.id == p.id }
                    ProductCard(vm, p, line?.qty ?: 0,
                        onAdd = {
                            if (p.isPackage) pkgFor = p else vm.changeQty(p, 1)
                        },
                        onMinus = { vm.changeQty(p, -1) })
                }
            }
        }
    }
    pkgFor?.let { p ->
        val avail: (Int) -> Boolean = { id -> menu.products.any { it.id == id && it.available } }
        val slots = p.slots.orEmpty()
        val opts = slots.map { s -> s.opts.filter { o -> avail(o.id) } }
        if (opts.any { it.isEmpty() }) { LaunchedEffect(p.id) { pkgFor = null } }
        else if (opts.all { it.size == 1 }) {
            LaunchedEffect(p.id) { vm.addPackage(slots.mapIndexed { i, s -> opts[i][0].id to s.qty }); pkgFor = null }
        } else PackageDialog(p, avail, { picks -> vm.addPackage(picks); pkgFor = null }, { pkgFor = null })
    }
}

@Composable
private fun ProductCard(vm: AppViewModel, p: Product, qty: Int, onAdd: () -> Unit, onMinus: () -> Unit) {
    val st = LocalStatus.current
    val ok = p.available
    val img = p.image?.let { vm.base + it }
    AppCard(Modifier.fillMaxWidth().alpha(if (ok) 1f else 0.5f), onClick = if (ok) onAdd else null, border = if (qty > 0) MaterialTheme.colorScheme.primary else null) {
        Box {
            ProductImage(img, p.name, Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(14.dp)), emoji = if (p.isPackage) "🎁" else null)
            if (qty > 0) Surface(Modifier.align(Alignment.TopStart).padding(6.dp), shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primary) {
                Text(fa(qty), Modifier.padding(horizontal = 9.dp, vertical = 2.dp), color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            if (!ok) Surface(Modifier.align(Alignment.Center), shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.errorContainer) {
                Text("ناموجود", Modifier.padding(horizontal = 10.dp, vertical = 3.dp), color = MaterialTheme.colorScheme.onErrorContainer, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(p.name, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, minLines = 2)
        if (p.desc.isNotBlank()) Text(p.desc, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Column(Modifier.weight(1f)) {
                if (p.was != null) Text(fa(p.was), fontSize = 11.sp, textDecoration = TextDecoration.LineThrough, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(toman(p.price), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
            }
            if (ok) {
                if (qty > 0 && !p.isPackage) QtyStepper(qty, onMinus, onAdd, compact = true)
                else FilledIconButton(onClick = onAdd, Modifier.size(38.dp)) { Icon(Icons.Rounded.Add, "افزودن") }
            }
        }
        if (p.pair != null) Text("✦ همراه غذا " + toman(p.pair.price), fontSize = 11.sp, color = st.success, fontWeight = FontWeight.Bold)
        if (p.comp != null) Text("🔗 فقط همراه " + p.comp.need, fontSize = 11.sp, color = st.warn, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// =============================================================== سبد و مشخصات سفارش
@Composable
fun CartPane(vm: AppViewModel) {
    val d = vm.draft ?: return
    val lines = vm.cart
    val al = pairAlloc(lines)
    val total = cartTotal(lines)
    val st = LocalStatus.current
    var tableSheet by remember { mutableStateOf(false) }
    var custSheet by remember { mutableStateOf(false) }
    var noteFor by remember { mutableStateOf<Int?>(null) }     // شناسه‌ی کالا؛ 0 = توضیح کل سفارش
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (d.mode == "new") item {
                AppCard(Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((k, l) in TYPE_LABEL) FilterChip(selected = d.type == k, onClick = { vm.updateDraft { it.copy(type = k) } }, label = { Text(l) })
                    }
                    if (d.type == "DineIn") {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = { tableSheet = true }, Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.TableRestaurant, null); Spacer(Modifier.width(8.dp)); Text(d.table?.name ?: "انتخاب میز")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { custSheet = true }, Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Person, null); Spacer(Modifier.width(8.dp))
                        Text(d.customer?.let { it.name + (it.phone?.let { p -> " · " + faDigits(p) } ?: "") } ?: "مشتری (اختیاری)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (d.type == "Delivery") {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(d.address, { v -> vm.updateDraft { it.copy(address = v) } }, Modifier.fillMaxWidth(), label = { Text("آدرس تحویل") }, minLines = 2,
                            placeholder = { Text(d.customer?.address ?: "") })
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { noteFor = 0 }, Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.StickyNote2, null); Spacer(Modifier.width(8.dp))
                        Text(d.note.ifBlank { "توضیح سفارش (اختیاری)" }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (lines.isEmpty()) item { EmptyState(Icons.Rounded.ShoppingCart, "سبد خالی است", "از منو کالا اضافه کنید.") }
            items(lines, key = { it.p.id }) { l ->
                val k = al[l.p.id] ?: 0
                AppCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(l.p.name, fontWeight = FontWeight.Bold)
                            val sub = if (k > 0) "${toman(l.p.price)} × ${fa(l.qty - k)} + ✦ ${toman(l.p.pair!!.price)} × ${fa(k)}" else "${toman(l.p.price)} × ${fa(l.qty)}"
                            Text(sub, fontSize = 12.sp, color = if (k > 0) st.success else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(toman(lineTotal(l, k)), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        QtyStepper(l.qty, { vm.changeQty(l.p, -1) }, { vm.changeQty(l.p, 1) }, compact = true)
                        Spacer(Modifier.weight(1f))
                        AssistChip(onClick = { noteFor = l.p.id }, label = { Text(l.note.ifBlank { "توضیح" }, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 140.dp)) },
                            leadingIcon = { Icon(Icons.Rounded.Edit, null, Modifier.size(16.dp)) })
                        IconButton(onClick = { vm.removeLine(l.p.id) }) { Icon(Icons.Rounded.Close, "حذف", tint = MaterialTheme.colorScheme.error) }
                    }
                }
            }
            val hints = lines.filter { it.p.pair != null && (al[it.p.id] ?: 0) < it.qty }
            if (hints.isNotEmpty()) item { HintBox("«" + hints[0].p.name + "» با یک غذا " + toman(hints[0].p.price - hints[0].p.pair!!.price) + " ارزان‌تر می‌شود", st.success) }
            val miss = if (d.mode == "add") emptyList() else missingCompanions(lines)
            if (miss.isNotEmpty()) item { HintBox("«" + miss[0].p.name + "» تنها سفارش داده نمی‌شود؛ همراهش " + miss[0].p.comp!!.need + " هم اضافه کنید.", MaterialTheme.colorScheme.error) }
            if (d.pkg && lines.isNotEmpty()) item { Text("🎁 تخفیف پکیج هنگام ثبت اعمال می‌شود؛ جمع پایین قبل از تخفیف پکیج است.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 3.dp) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("جمع (${fa(cartCount(lines))} قلم)", Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(toman(total), fontWeight = FontWeight.Bold, fontSize = 20.sp, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.height(10.dp))
                Button(onClick = { vm.submit() }, enabled = lines.isNotEmpty() && !vm.submitting, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    if (vm.submitting) { CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary); Spacer(Modifier.width(10.dp)); Text("در حال ثبت…") }
                    else { Icon(Icons.Rounded.Send, null); Spacer(Modifier.width(10.dp)); Text(if (d.mode == "add") "افزودن به سفارش" else "ثبت سفارش و ارسال به آشپزخانه", fontSize = 16.sp) }
                }
            }
        }
    }
    if (tableSheet) TablePickerSheet(vm.tables, d.table?.id, false, { t -> tableSheet = false; vm.updateDraft { it.copy(table = t) } }, { tableSheet = false })
    if (custSheet) CustomerSheet(vm, d.customer, { c ->
        custSheet = false
        val ad = c?.address
        vm.updateDraft { it.copy(customer = c, address = if (ad != null && it.address.isBlank() && it.type == "Delivery") ad else it.address) }
    }, { custSheet = false })
    noteFor?.let { id ->
        if (id == 0) NoteDialog("توضیح سفارش", d.note, ORDER_QUICK, { v -> vm.updateDraft { it.copy(note = v) }; noteFor = null }, { noteFor = null })
        else NoteDialog("توضیح کالا", lines.firstOrNull { it.p.id == id }?.note ?: "", ITEM_QUICK, { v -> vm.setLineNote(id, v); noteFor = null }, { noteFor = null })
    }
}

@Composable
private fun HintBox(text: String, color: androidx.compose.ui.graphics.Color) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = color.copy(alpha = 0.14f), contentColor = color) {
        Text(text, Modifier.padding(12.dp), fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}
