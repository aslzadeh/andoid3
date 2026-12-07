@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package ir.gpos.waiter.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import ir.gpos.waiter.AppViewModel
import ir.gpos.waiter.data.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: AppViewModel) {
    val scope = rememberCoroutineScope()
    val ready = vm.mine.count { it.prepStatus == "Ready" }
    var fabOpen by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 720.dp
        val tabs = listOf(Triple("میزها", Icons.Rounded.TableRestaurant, 0), Triple("سفارش‌ها", Icons.Rounded.ReceiptLong, 1), Triple("پروفایل", Icons.Rounded.Person, 2))
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                Column {
                    Surface(color = MaterialTheme.colorScheme.background) {
                        Row(
                            Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                                Text((vm.session?.name ?: "؟").trim().take(1), color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(vm.session?.name ?: "", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(vm.cafeName.ifBlank { "gPos" }, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (vm.refreshing) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                            else IconButton(onClick = { scope.launch { vm.refreshAll(true) } }) { Icon(Icons.Rounded.Refresh, "تازه‌سازی") }
                        }
                    }
                    OfflineBanner(!vm.online)
                }
            },
            bottomBar = {
                if (!wide) NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    for ((label, icon, idx) in tabs) NavigationBarItem(
                        selected = vm.tab == idx, onClick = { vm.tab = idx },
                        icon = {
                            if (idx == 1 && ready > 0) BadgedBox(badge = { Badge(containerColor = LocalStatus.current.ready) { Text(fa(ready)) } }) { Icon(icon, label) }
                            else Icon(icon, label)
                        },
                        label = { Text(label) },
                    )
                }
            },
            floatingActionButton = {
                if (vm.tab != 2) Box {
                    ExtendedFloatingActionButton(
                        onClick = { fabOpen = true }, containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
                        icon = { Icon(Icons.Rounded.Add, null) }, text = { Text("سفارش جدید") },
                    )
                    DropdownMenu(expanded = fabOpen, onDismissRequest = { fabOpen = false }) {
                        DropdownMenuItem(text = { Text("بیرون‌بر") }, leadingIcon = { Icon(Icons.Rounded.ShoppingBag, null) }, onClick = { fabOpen = false; vm.startNew("Takeaway") })
                        DropdownMenuItem(text = { Text("ارسالی (پیک)") }, leadingIcon = { Icon(Icons.Rounded.DeliveryDining, null) }, onClick = { fabOpen = false; vm.startNew("Delivery") })
                        DropdownMenuItem(text = { Text("داخل سالن (انتخاب میز)") }, leadingIcon = { Icon(Icons.Rounded.TableRestaurant, null) }, onClick = { fabOpen = false; vm.tab = 0 })
                    }
                }
            },
        ) { pad ->
            Row(Modifier.padding(pad).fillMaxSize()) {
                if (wide) NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    Spacer(Modifier.height(8.dp))
                    for ((label, icon, idx) in tabs) NavigationRailItem(
                        selected = vm.tab == idx, onClick = { vm.tab = idx },
                        icon = {
                            if (idx == 1 && ready > 0) BadgedBox(badge = { Badge(containerColor = LocalStatus.current.ready) { Text(fa(ready)) } }) { Icon(icon, label) }
                            else Icon(icon, label)
                        },
                        label = { Text(label) },
                    )
                }
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    when (vm.tab) {
                        0 -> TablesTab(vm)
                        1 -> OrdersTab(vm)
                        else -> ProfileTab(vm)
                    }
                }
            }
        }
    }
}

// =============================================================== میزها
private fun stateColor(s: TableState, st: StatusColors) = when (s) {
    TableState.Free -> st.free; TableState.Busy -> st.busy; TableState.Ready -> st.ready; TableState.Reserved -> st.reserved
}
private fun stateLabel(s: TableState) = when (s) { TableState.Free -> "آزاد"; TableState.Busy -> "اشغال"; TableState.Ready -> "آماده تحویل"; TableState.Reserved -> "رزرو" }

@Composable
private fun TableCell(t: Table, mine: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val st = LocalStatus.current
    val c = stateColor(t.state, st)
    val shape = RoundedCornerShape(18.dp)
    Surface(
        onClick = onClick, modifier = modifier, shape = shape,
        color = c.copy(alpha = 0.13f), contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(if (mine) 2.5.dp else 1.5.dp, if (mine) MaterialTheme.colorScheme.primary else c.copy(alpha = 0.6f)),
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t.name, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (t.capacity > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Chair, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(fa(t.capacity), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column {
                StatusPill(stateLabel(t.state), c)
                val o = t.order
                if (o != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(toman(o.total), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(listOfNotNull(ago(o.since).ifBlank { null }, o.waiterName).joinToString(" · "), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                } else if (t.reserved != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(t.reserved.customerName + if (t.reserved.time.isNotBlank()) " · " + faDigits(t.reserved.time) else "", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun TablesTab(vm: AppViewModel) {
    val st = LocalStatus.current
    var confirm by remember { mutableStateOf<Table?>(null) }
    var selFloor by rememberSaveable { mutableStateOf<String?>(null) }
    val floors = vm.tables.map { it.floor }.distinct()
    val floor = if (selFloor in floors) selFloor else floors.firstOrNull()
    val list = vm.tables.filter { floors.size <= 1 || it.floor == floor }
    val free = vm.tables.count { it.state == TableState.Free }
    val resv = vm.tables.count { it.state == TableState.Reserved }
    val rdy = vm.tables.count { it.state == TableState.Ready }
    val busy = vm.tables.size - free - resv
    val me = vm.session?.userId

    fun tap(t: Table) {
        val o = t.order
        if (t.occupied && o != null) vm.openDetail(o.orderId)
        else if (t.reserved != null) confirm = t
        else vm.startNew("DineIn", t)
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusPill("آزاد: ${fa(free)}", st.free)
                StatusPill("اشغال: ${fa(busy)}", st.busy)
                if (resv > 0) StatusPill("رزرو: ${fa(resv)}", st.reserved)
                if (rdy > 0) StatusPill("آماده تحویل: ${fa(rdy)}", st.ready)
            }
            IconButton(onClick = { vm.setFlag(ir.gpos.waiter.data.Prefs.K_MAP, !vm.mapView) }) {
                Icon(if (vm.mapView) Icons.Rounded.GridView else Icons.Rounded.Map, "تغییر نمایش")
            }
        }
        if (floors.size > 1) LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(floors) { f -> FilterChip(selected = f == floor, onClick = { selFloor = f }, label = { Text(f.ifBlank { "سالن" }) }) }
        }
        when {
            !vm.tablesLoaded -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            vm.tables.isEmpty() -> EmptyState(Icons.Rounded.TableRestaurant, "هنوز میزی تعریف نشده", "از برنامه‌ی صندوق میزها را بسازید، یا از دکمه‌ی «سفارش جدید» بیرون‌بر/ارسالی ثبت کنید.")
            else -> {
                val uniq = list.map { Math.round(it.x).toString() + "," + Math.round(it.y) }.toSet().size
                val canMap = list.isNotEmpty() && uniq >= maxOf(2, Math.ceil(list.size * 0.7).toInt())
                if (vm.mapView && canMap) MapView(list, me, ::tap) else GridView(list, me, ::tap)
            }
        }
    }
    confirm?.let { t ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("میز رزرو شده") },
            text = { Text("این میز برای «${t.reserved?.customerName ?: ""}»" + (t.reserved?.time?.takeIf { it.isNotBlank() }?.let { " ساعت " + faDigits(it) } ?: "") + " رزرو شده است. با این حال سفارش برای این میز ثبت شود؟") },
            confirmButton = { TextButton(onClick = { confirm = null; vm.startNew("DineIn", t) }) { Text("بله، ثبت شود") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("انصراف") } },
        )
    }
}

@Composable
private fun GridView(list: List<Table>, me: Int?, onTap: (Table) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(list, key = { it.id }) { t -> TableCell(t, t.order?.waiterId == me && me != null, Modifier.height(112.dp)) { onTap(t) } }
    }
}

@Composable
private fun MapView(list: List<Table>, me: Int?, onTap: (Table) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val minX = list.minOf { it.x }; val minY = list.minOf { it.y }
        val maxX = list.maxOf { it.x + it.w }; val maxY = list.maxOf { it.y + it.h }
        val minW = maxOf(40.0, list.minOf { it.w }); val minH = maxOf(40.0, list.minOf { it.h })
        val mw = maxWidth.value
        val cw = maxOf(280.0, mw - 30.0)
        var s = minOf(1.6, cw / (maxX - minX + 44))
        s = maxOf(s, 84 / minW, 62 / minH)
        val W = ((maxX - minX) * s + 44).toFloat(); val H = ((maxY - minY) * s + 44).toFloat()
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState())) {
            Box(Modifier.size(width = maxOf(W, mw).dp, height = (H + 96f).dp)) {
                for (t in list) {
                    val w = (t.w * s).toFloat(); val h = (t.h * s).toFloat()
                    // نقشه از چپ به راست رسم می‌شود (مختصات صندوق)؛ جهت RTL برنامه نباید نقشه را آینه کند.
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        TableCell(
                            t, t.order?.waiterId == me && me != null,
                            Modifier.absoluteOffset(x = ((t.x - minX) * s + 22).toFloat().dp, y = ((t.y - minY) * s + 22).toFloat().dp).size(w.dp, h.dp),
                        ) { onTap(t) }
                    }
                }
            }
        }
        }
    }
}

// =============================================================== سفارش‌ها
@Composable
fun OrderCard(o: OrderSummary, onClick: () -> Unit) {
    val st = LocalStatus.current
    val c = when (o.prepStatus) { "Ready" -> st.ready; "Preparing" -> st.warn; "Delivered" -> st.success; else -> MaterialTheme.colorScheme.outline }
    AppCard(Modifier.fillMaxWidth(), onClick = onClick, border = if (o.prepStatus == "Ready") st.ready else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(when (o.orderType) { "Delivery" -> Icons.Rounded.DeliveryDining; "Takeaway" -> Icons.Rounded.ShoppingBag; else -> Icons.Rounded.TableRestaurant }, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text(o.tableName ?: TYPE_LABEL[o.orderType] ?: "", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            StatusPill(PREP_LABEL[o.prepStatus] ?: o.prepStatus, c)
        }
        if (!o.preview.isNullOrBlank()) Text(o.preview + if (o.itemCount > 3) " …" else "", Modifier.padding(top = 6.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("سفارش " + fa(o.id), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!o.customerName.isNullOrBlank()) Text(" · " + o.customerName, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.weight(1f))
            Text(ago(o.createdAt), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(fa(o.itemCount) + " قلم", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text(toman(o.total), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun OrdersTab(vm: AppViewModel) {
    var status by rememberSaveable { mutableStateOf("all") }
    LaunchedEffect(vm.wantAll) { if (vm.wantAll) vm.refreshOrders() }
    val src = if (vm.wantAll) vm.all else vm.mine
    val shown = src.filter { status == "all" || it.prepStatus == status }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !vm.wantAll, onClick = { vm.wantAll = false }, label = { Text("سفارش‌های من") })
            FilterChip(selected = vm.wantAll, onClick = { vm.wantAll = true }, label = { Text("همه‌ی سفارش‌های باز") })
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val opts = listOf("all" to "همه", "Preparing" to "در حال آماده‌سازی", "Ready" to "آماده تحویل", "None" to "بدون وضعیت", "Delivered" to "تحویل شد")
            items(opts) { (k, l) -> FilterChip(selected = status == k, onClick = { status = k }, label = { Text(l) }) }
        }
        when {
            !vm.ordersLoaded -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            shown.isEmpty() -> EmptyState(Icons.Rounded.ReceiptLong, "سفارش بازی نیست", "با دکمه‌ی «سفارش جدید» یا انتخاب یک میز شروع کنید.")
            else -> LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(shown, key = { it.id }) { o -> OrderCard(o) { vm.openDetail(o.id) } }
            }
        }
    }
}
