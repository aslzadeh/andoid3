package ir.gpos.waiter

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ir.gpos.waiter.data.*
import ir.gpos.waiter.ui.CartLine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.util.UUID

sealed interface Screen {
    data object Setup : Screen
    data object Onboard : Screen
    data object Login : Screen
    data object Home : Screen
    data object Order : Screen
    data class Detail(val id: Int) : Screen
}

class UiEvent(val msg: String, val orderId: Int? = null, val error: Boolean = false)

data class Draft(
    val mode: String,                  // "new" | "add"
    val orderId: Int? = null,
    val type: String = "DineIn",
    val table: Table? = null,
    val customer: Customer? = null,
    val address: String = "",
    val note: String = "",
    val pkg: Boolean = false,
    val rid: String = UUID.randomUUID().toString(),
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx: Context get() = getApplication<Application>().applicationContext

    // ---------------- ناوبری
    var stack by mutableStateOf<List<Screen>>(listOf(Screen.Login))
        private set
    val top: Screen get() = stack.last()
    var tab by mutableIntStateOf(0)                   // 0 میزها، 1 سفارش‌ها، 2 پروفایل
    fun push(s: Screen) { stack = stack + s }
    fun replaceTop(s: Screen) { stack = stack.dropLast(1) + s }
    fun reset(s: Screen) { stack = listOf(s) }
    /** true = خودمان برگشتیم؛ false = باید اپ بسته شود. */
    fun back(): Boolean {
        if (stack.size <= 1) return false
        if (top is Screen.Order) { draft = null; cart = emptyList() }
        stack = stack.dropLast(1); return true
    }

    val events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 16)
    private fun say(msg: String, err: Boolean = false, order: Int? = null) { events.tryEmit(UiEvent(msg, order, err)) }
    var successMsg by mutableStateOf<String?>(null)
    var permTick by mutableIntStateOf(0)

    // ---------------- نشست و اتصال
    var base by mutableStateOf(Prefs.baseUrl(app))
        private set
    var session by mutableStateOf<Session?>(Prefs.session(app))
        private set
    private var token = Prefs.token(app)
    var cafeName by mutableStateOf("")
    var online by mutableStateOf(true)
    var loginBusy by mutableStateOf(false)
    var loginError by mutableStateOf("")

    // ---------------- داده‌ها
    var menu by mutableStateOf(Menu(emptyList(), emptyList()))
    var menuLoaded by mutableStateOf(false)
    var tables by mutableStateOf<List<Table>>(emptyList())
    var tablesLoaded by mutableStateOf(false)
    var mine by mutableStateOf<List<OrderSummary>>(emptyList())
    var all by mutableStateOf<List<OrderSummary>>(emptyList())
    var wantAll by mutableStateOf(false)
    var ordersLoaded by mutableStateOf(false)
    var commission by mutableStateOf<Commission?>(null)
    var shift by mutableStateOf<Shift?>(null)
    var refreshing by mutableStateOf(false)

    // ---------------- تنظیمات (آینه‌ی Prefs)
    var sound by mutableStateOf(Prefs.flag(app, Prefs.K_SOUND, true))
    var vibrate by mutableStateOf(Prefs.flag(app, Prefs.K_VIBRATE, true))
    var keepAwake by mutableStateOf(Prefs.flag(app, Prefs.K_AWAKE, true))
    var lockAlerts by mutableStateOf(Prefs.flag(app, Prefs.K_LOCK, true))
    var mapView by mutableStateOf(Prefs.flag(app, Prefs.K_MAP, true))
    var theme by mutableIntStateOf(Prefs.themeMode(app))
    fun setFlag(key: String, v: Boolean) {
        Prefs.setFlag(ctx, key, v)
        when (key) {
            Prefs.K_SOUND -> sound = v
            Prefs.K_VIBRATE -> vibrate = v
            Prefs.K_AWAKE -> keepAwake = v
            Prefs.K_LOCK -> lockAlerts = v
            Prefs.K_MAP -> mapView = v
        }
    }
    fun changeTheme(m: Int) { theme = m; Prefs.setThemeMode(ctx, m) }

    // ---------------- فراخوانی با تمدید خودکار نشست
    private suspend fun <T> call(block: (String, String) -> T): T {
        try {
            val r = withContext(Dispatchers.IO) { block(base, token) }
            online = true; return r
        } catch (e: UnauthorizedException) {
            if (relogin()) {
                val r = withContext(Dispatchers.IO) { block(base, token) }
                online = true; return r
            }
            logout("نشست منقضی شد؛ دوباره وارد شوید.")
            throw e
        } catch (e: NetException) { online = false; throw e }
    }

    private suspend fun relogin(): Boolean {
        val pin = Prefs.pin(ctx)
        if (pin.isEmpty()) return false
        return try {
            val r = withContext(Dispatchers.IO) { Api.login(base, pin) }
            if (r.session != null) { token = r.token; Prefs.setToken(ctx, r.token); true } else false
        } catch (e: Exception) { false }
    }

    private fun fail(e: Throwable, what: String = "") {
        when (e) {
            is CancellationException -> throw e
            is UnauthorizedException -> {}
            is NetException -> say("ارتباط با سرور قطع است" + if (what.isNotEmpty()) " — $what" else "", true)
            else -> say(e.message ?: "خطای ناشناخته", true)
        }
    }

    // ---------------- راه‌اندازی سرور
    var discovering by mutableStateOf(false)
    var setupStatus by mutableStateOf("")
    var foundBase by mutableStateOf("")

    private fun wifiPrefix(): String? {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val lp = cm.getLinkProperties(cm.activeNetwork) ?: return null
        val a = lp.linkAddresses.map { it.address }.firstOrNull { it is Inet4Address && !it.isLoopbackAddress } ?: return null
        return a.hostAddress?.substringBeforeLast('.')
    }

    fun discover() {
        if (discovering) return
        val prefix = wifiPrefix() ?: run { setupStatus = "به وای‌فای وصل نیستید."; return }
        discovering = true; foundBase = ""; setupStatus = "در حال جستجوی $prefix.* …"
        viewModelScope.launch {
            val sem = Semaphore(48)
            val hit = withContext(Dispatchers.IO) {
                coroutineScope {
                    (1..254).map { i -> async { sem.withPermit { val b = "http://$prefix.$i:5080"; if (Api.ping(b, 700)) b else null } } }
                        .awaitAll().firstOrNull { it != null }
                }
            }
            discovering = false
            if (hit != null) { foundBase = hit; setupStatus = "سرور پیدا شد: $hit" }
            else setupStatus = "سرور پیدا نشد. آدرس را دستی وارد کنید (در تنظیمات gPos ← سرور تبلت گارسون)."
        }
    }

    fun saveServer(raw: String) {
        val b = Prefs.normalizeBase(raw)
        if (b.isEmpty()) { setupStatus = "آدرس سرور را وارد کنید."; return }
        setupStatus = "در حال اتصال…"
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { Api.ping(b, 3000) }
            if (!ok) { setupStatus = "به سرور وصل نشد. آدرس را بررسی کنید و مطمئن شوید روی همان وای‌فای هستید."; return@launch }
            Prefs.setBaseUrl(ctx, b); base = b; setupStatus = ""
            loadInfo()
            val first = !Prefs.flag(ctx, Prefs.K_ONBOARDED, false)
            reset(if (first) Screen.Onboard else if (session != null) Screen.Home else Screen.Login)
        }
    }

    fun finishOnboarding() {
        Prefs.setFlag(ctx, Prefs.K_ONBOARDED, true)
        reset(if (session != null) Screen.Home else Screen.Login)
    }
    fun changeServer() { reset(Screen.Setup) }

    private suspend fun loadInfo() {
        try { val o = withContext(Dispatchers.IO) { Api.info(base) }; cafeName = o.optString("name", "") } catch (e: Exception) { }
    }

    // ---------------- ورود و خروج
    fun login(pin: String) {
        if (loginBusy || pin.isEmpty()) return
        loginBusy = true; loginError = ""
        viewModelScope.launch {
            try {
                val r = withContext(Dispatchers.IO) { Api.login(base, pin) }
                if (r.session == null) { loginError = r.message; Notifier.buzz(ctx, longArrayOf(0, 60, 60, 60)); return@launch }
                token = r.token; session = r.session
                Prefs.saveSession(ctx, pin, r.session, r.token)
                online = true
                WaiterService.start(ctx)
                reset(Screen.Home); tab = 0
                loadMenu(); refreshAll()
            } catch (e: Exception) {
                loginError = if (e is NetException) "به سرور وصل نشد. وای‌فای و آدرس سرور را بررسی کنید." else (e.message ?: "خطا")
            } finally { loginBusy = false }
        }
    }

    fun logout(msg: String? = null) {
        val t = token; val b = base
        if (msg == null) viewModelScope.launch(Dispatchers.IO) { Api.logout(b, t) }
        Prefs.clearSession(ctx); token = ""; session = null
        WaiterService.stop(ctx); Notifier.cancelReady(ctx)
        draft = null; cart = emptyList(); mine = emptyList(); all = emptyList(); tables = emptyList()
        tablesLoaded = false; ordersLoaded = false; commission = null; shift = null; detail = null
        loginError = msg ?: ""
        reset(Screen.Login)
    }

    // ---------------- بارگذاری
    suspend fun loadMenu() {
        try { menu = call { b, t -> Api.menu(b, t) }; menuLoaded = true } catch (e: Exception) { fail(e, "منو بارگذاری نشد") }
    }

    private var prevStatus: Map<Int, String>? = null
    private var refreshTick = 0

    suspend fun refreshTables() {
        try { tables = call { b, t -> Api.tables(b, t) }; tablesLoaded = true } catch (e: Exception) { if (e !is NetException) fail(e) }
    }

    suspend fun refreshOrders() {
        val me = session ?: return
        try {
            val m = call { b, t -> Api.orders(b, t, me.userId, false) }
            val now = m.associate { it.id to it.prepStatus }
            val prev = prevStatus
            if (prev != null) for (o in m) if (prev[o.id] != null && prev[o.id] != "Ready" && o.prepStatus == "Ready") {
                val where = o.tableName ?: if (o.orderType == "Delivery") "ارسالی" else "بیرون‌بر"
                Notifier.inAppAlert(ctx)
                say("✓ آماده تحویل — $where", false, o.id)
            }
            prevStatus = now; mine = m; ordersLoaded = true
            if (wantAll) all = call { b, t -> Api.orders(b, t, me.userId, true) }
        } catch (e: Exception) { if (e !is NetException) fail(e) }
    }

    private suspend fun refreshExtras() {
        try { commission = call { b, t -> Api.commission(b, t) } } catch (e: Exception) { if (e !is NetException) { /* اختیاری */ } }
        try { shift = call { b, t -> Api.shift(b, t) } } catch (e: Exception) { }
    }

    suspend fun refreshAll(manual: Boolean = false) {
        if (session == null) return
        if (manual) refreshing = true
        refreshTables(); refreshOrders(); refreshExtras()
        refreshing = false
        if (manual && online) say("به‌روز شد")
    }

    /** حلقه‌ی به‌روزرسانی زنده تا وقتی اپ روی صفحه است (از MainActivity با repeatOnLifecycle صدا زده می‌شود). */
    suspend fun pollLoop() {
        while (true) {
            if (session != null) {
                refreshTick++
                refreshTables(); refreshOrders()
                if (refreshTick % 6 == 0) refreshExtras()
                val t = top
                if (t is Screen.Detail) loadDetail(t.id, silent = true)
                if (refreshTick % 30 == 0) loadMenu()
            }
            delay(4000)
        }
    }

    // ---------------- سفارش جدید و سبد
    var draft by mutableStateOf<Draft?>(null)
        private set
    var cart by mutableStateOf<List<CartLine>>(emptyList())
        private set
    var submitting by mutableStateOf(false)

    fun startNew(type: String, table: Table? = null) {
        draft = Draft(mode = "new", type = type, table = table); cart = emptyList(); push(Screen.Order)
        if (!menuLoaded) viewModelScope.launch { loadMenu() }
    }
    fun startAdd(orderId: Int) {
        draft = Draft(mode = "add", orderId = orderId); cart = emptyList(); push(Screen.Order)
        if (!menuLoaded) viewModelScope.launch { loadMenu() }
    }
    fun updateDraft(f: (Draft) -> Draft) { draft = draft?.let(f) }

    fun changeQty(p: Product, delta: Int) {
        val cur = cart.firstOrNull { it.p.id == p.id }
        cart = if (cur == null) { if (delta > 0) cart + CartLine(p, delta) else cart }
        else {
            val q = cur.qty + delta
            if (q <= 0) cart.filter { it.p.id != p.id } else cart.map { if (it.p.id == p.id) it.copy(qty = q) else it }
        }
    }
    fun setLineNote(pid: Int, note: String) { cart = cart.map { if (it.p.id == pid) it.copy(note = note) else it } }
    fun removeLine(pid: Int) { cart = cart.filter { it.p.id != pid } }

    /** افزودن پکیج: هر (کالا، تعداد) به سبد می‌رود و سفارش «پکیجی» علامت می‌خورد تا سرور تخفیف پکیج را اعمال کند. */
    fun addPackage(picks: List<Pair<Int, Int>>) {
        for ((pid, q) in picks) { val p = menu.products.firstOrNull { it.id == pid } ?: continue; changeQty(p, q) }
        updateDraft { it.copy(pkg = true) }
        say("پکیج با همه‌ی اقلامش به سبد اضافه شد")
    }

    fun submit() {
        val d = draft ?: return
        if (submitting || cart.isEmpty()) return
        val me = session ?: return
        if (d.mode == "new") {
            if (d.type == "DineIn" && d.table == null) { say("اول میز را انتخاب کنید", true); return }
            if (d.type == "Delivery" && (d.address.ifBlank { d.customer?.address ?: "" }).isBlank()) { say("برای سفارش ارسالی آدرس لازم است", true); return }
        }
        submitting = true
        val lines = cart.map { Api.Line(it.p.id, it.qty, it.note.trim().ifEmpty { null }) }
        viewModelScope.launch {
            try {
                if (d.mode == "add") {
                    val r = call { b, t -> Api.addItems(b, t, d.rid, d.orderId!!, lines, d.pkg) }
                    if (!r.ok) { say(r.message.ifBlank { "افزودن انجام نشد" }, true); return@launch }
                    val id = d.orderId!!
                    draft = null; cart = emptyList(); successMsg = "اضافه شد و برای آشپزخانه چاپ شد"
                    replaceTop(Screen.Detail(id)); loadDetail(id); refreshOrders(); refreshTables()
                } else {
                    val addr = d.address.ifBlank { d.customer?.address ?: "" }.trim()
                    val r = call { b, t ->
                        Api.createOrder(b, t, d.rid, me.userId, me.name, d.table?.id, d.type, d.customer?.id, lines, d.pkg,
                            d.note.trim().ifEmpty { null }, if (d.type == "Delivery") addr else null)
                    }
                    if (!r.ok) {
                        say(r.message.ifBlank { "ثبت نشد" }, true); refreshTables()
                        if (r.message.contains("میز")) updateDraft { it.copy(table = null) }
                        return@launch
                    }
                    draft = null; cart = emptyList()
                    successMsg = "سفارش ${ir.gpos.waiter.ui.fa(r.orderId)} ثبت شد"
                    replaceTop(Screen.Detail(r.orderId)); loadDetail(r.orderId); refreshOrders(); refreshTables()
                }
            } catch (e: Exception) {
                if (e is NetException) say("اتصال قطع شد و معلوم نیست سفارش ثبت شد یا نه. دوباره «ثبت» را بزنید؛ سفارش تکراری ساخته نمی‌شود.", true)
                else fail(e)
            } finally { submitting = false }
        }
    }

    // ---------------- جزئیات سفارش
    var detail by mutableStateOf<OrderDetail?>(null)
    var detailLoading by mutableStateOf(false)
    var detailGone by mutableStateOf(false)

    fun openDetail(id: Int) { detail = null; detailGone = false; push(Screen.Detail(id)); viewModelScope.launch { loadDetail(id) } }

    suspend fun loadDetail(id: Int, silent: Boolean = false) {
        if (!silent) detailLoading = true
        try {
            val d = call { b, t -> Api.detail(b, t, id) }
            if ((top as? Screen.Detail)?.id == id) { detail = d; detailGone = false }
        } catch (e: ApiException) {
            if (e.code == 404) { detailGone = true; detail = null } else if (!silent) fail(e)
        } catch (e: Exception) { if (!silent) fail(e) }
        finally { detailLoading = false }
    }

    private fun act(what: String, id: Int, block: (String, String) -> Boolean) {
        viewModelScope.launch {
            try {
                val ok = call(block)
                if (!ok) say("انجام نشد", true)
                loadDetail(id, true); refreshOrders(); refreshTables()
            } catch (e: Exception) { fail(e, what) }
        }
    }
    fun setItemQty(orderId: Int, itemId: Int, q: Int) = act("تغییر تعداد", orderId) { b, t -> Api.setQty(b, t, itemId, q) }
    fun setItemNote(orderId: Int, itemId: Int, note: String) = act("ثبت توضیح", orderId) { b, t -> Api.setItemNote(b, t, itemId, note) }
    fun setOrderNote(orderId: Int, note: String) = act("ثبت توضیح", orderId) { b, t -> Api.setOrderNote(b, t, orderId, note) }
    fun setStatus(orderId: Int, status: String) = act("تغییر وضعیت", orderId) { b, t -> Api.setStatus(b, t, orderId, status) }
    fun moveTable(orderId: Int, tableId: Int?) {
        viewModelScope.launch {
            try {
                val r = call { b, t -> Api.setTable(b, t, orderId, tableId) }
                if (!r.ok) say(r.message.ifBlank { "جابه‌جایی انجام نشد" }, true) else say("میز تغییر کرد")
                loadDetail(orderId, true); refreshOrders(); refreshTables()
            } catch (e: Exception) { fail(e) }
        }
    }

    // ---------------- مشتری
    suspend fun searchCustomers(q: String): List<Customer> = try { call { b, t -> Api.customers(b, t, q) } } catch (e: Exception) { fail(e); emptyList() }
    suspend fun createCustomer(name: String, phone: String, address: String): Customer? = try {
        val id = call { b, t -> Api.createCustomer(b, t, name, phone, address) }
        Customer(id, name, phone.ifBlank { null }, address.ifBlank { null }, 0)
    } catch (e: Exception) { fail(e); null }

    init {
        stack = when {
            base.isEmpty() -> listOf(Screen.Setup)
            session == null -> listOf(Screen.Login)
            else -> listOf(Screen.Home)
        }
        if (base.isNotEmpty()) viewModelScope.launch { loadInfo() }
        if (session != null) { WaiterService.start(ctx); viewModelScope.launch { loadMenu(); refreshAll() } }
    }
}
