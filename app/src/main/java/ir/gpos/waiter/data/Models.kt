package ir.gpos.waiter.data

import org.json.JSONArray
import org.json.JSONObject

private fun JSONObject.str(k: String): String? = if (isNull(k)) null else optString(k).takeIf { it.isNotBlank() }
private fun JSONObject.money(k: String): Long = Math.round(optDouble(k, 0.0))
private fun JSONObject.intOrNull(k: String): Int? = if (isNull(k) || !has(k)) null else optInt(k)
private fun JSONArray?.objs(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
private fun JSONArray?.ints(): Set<Int>? = if (this == null) null else (0 until length()).map { optInt(it) }.toSet()

data class Category(val id: Int, val name: String, val icon: String)
data class PairInfo(val price: Long, val cats: Set<Int>?, val all: Boolean)
data class CompInfo(val cats: Set<Int>?, val need: String)
data class SlotOpt(val id: Int, val name: String, val price: Long)
data class Slot(val label: String, val qty: Int, val opts: List<SlotOpt>)

data class Product(
    val id: Int, val name: String, val price: Long, val categoryId: Int, val image: String?, val desc: String,
    val available: Boolean, val pair: PairInfo?, val comp: CompInfo?, val slots: List<Slot>?, val was: Long?,
) { val isPackage get() = slots != null }

data class Menu(val categories: List<Category>, val products: List<Product>)

fun parseMenu(o: JSONObject): Menu {
    val cats = o.optJSONArray("categories").objs().map { Category(it.optInt("id"), it.optString("name"), it.optString("icon", "")) }
    val prods = o.optJSONArray("products").objs().map { p ->
        val pr = p.optJSONObject("pair")?.let { PairInfo(it.money("price"), it.optJSONArray("cats").ints(), it.optBoolean("all", false)) }
        val co = p.optJSONObject("comp")?.let { CompInfo(it.optJSONArray("cats").ints(), it.optString("need", "")) }
        val slots = p.optJSONObject("pkg")?.optJSONArray("slots").objs().takeIf { p.optJSONObject("pkg") != null }?.map { s ->
            Slot(s.optString("label", ""), s.optInt("q", 1), s.optJSONArray("opts").objs().map { SlotOpt(it.optInt("id"), it.optString("n"), it.money("p")) })
        }
        Product(
            p.optInt("id"), p.optString("name"), p.money("price"), p.optInt("categoryId"), p.str("image"), p.optString("desc", ""),
            p.optBoolean("available", true), pr, co, slots, if (p.isNull("was")) null else p.money("was"),
        )
    }
    return Menu(cats, prods)
}

data class Reserved(val customerName: String, val time: String)
data class TableOrder(val orderId: Int, val since: String, val waiterName: String?, val waiterId: Int?, val prepStatus: String, val customerName: String?, val total: Long, val itemCount: Int)
data class Table(
    val id: Int, val name: String, val floor: String, val capacity: Int, val x: Double, val y: Double, val w: Double, val h: Double,
    val occupied: Boolean, val reserved: Reserved?, val order: TableOrder?,
) {
    val state: TableState get() = when {
        !occupied && reserved != null -> TableState.Reserved
        !occupied -> TableState.Free
        order?.prepStatus == "Ready" -> TableState.Ready
        else -> TableState.Busy
    }
}
enum class TableState { Free, Busy, Ready, Reserved }

fun parseTables(a: JSONArray): List<Table> = a.objs().map { t ->
    Table(
        t.optInt("id"), t.optString("name"), t.optString("floor", ""), t.optInt("capacity"),
        t.optDouble("x"), t.optDouble("y"), t.optDouble("w", 80.0), t.optDouble("h", 80.0),
        t.optBoolean("isOccupied"),
        t.optJSONObject("reserved")?.let { Reserved(it.optString("customerName"), it.optString("time")) },
        t.optJSONObject("order")?.let { o ->
            TableOrder(o.optInt("orderId"), o.optString("since"), o.str("waiterName"), o.intOrNull("waiterId"), o.optString("prepStatus", "None"), o.str("customerName"), o.money("total"), o.optInt("itemCount"))
        },
    )
}

data class OrderSummary(
    val id: Int, val tableName: String?, val createdAt: String, val prepStatus: String, val customerName: String?, val total: Long,
    val itemCount: Int, val orderType: String, val note: String?, val waiterName: String?, val waiterId: Int?, val tableId: Int?,
    val customerPhone: String?, val deliveryAddress: String?, val preview: String?,
)

fun parseOrders(a: JSONArray): List<OrderSummary> = a.objs().map { o ->
    OrderSummary(
        o.optInt("id"), o.str("tableName"), o.optString("createdAt"), o.optString("prepStatus", "None"), o.str("customerName"), o.money("total"),
        o.optInt("itemCount"), o.optString("orderType", "DineIn"), o.str("note"), o.str("waiterName"), o.intOrNull("waiterId"), o.intOrNull("tableId"),
        o.str("customerPhone"), o.str("deliveryAddress"), o.str("preview"),
    )
}

data class OrderLine(val id: Int, val productId: Int, val name: String, val unitPrice: Long, val qty: Int, val note: String?)
data class OrderDetail(
    val id: Int, val tableId: Int?, val tableName: String?, val prepStatus: String, val orderType: String, val customerName: String?,
    val note: String?, val createdAt: String, val deliveryAddress: String?, val customerId: Int?, val customerPhone: String?,
    val waiterName: String?, val waiterId: Int?, val floor: String?, val total: Long, val items: List<OrderLine>,
)

fun parseDetail(o: JSONObject) = OrderDetail(
    o.optInt("id"), o.intOrNull("tableId"), o.str("tableName"), o.optString("prepStatus", "None"), o.optString("orderType", "DineIn"), o.str("customerName"),
    o.str("note"), o.optString("createdAt"), o.str("deliveryAddress"), o.intOrNull("customerId"), o.str("customerPhone"),
    o.str("waiterName"), o.intOrNull("waiterId"), o.str("floor"), o.money("total"),
    o.optJSONArray("items").objs().map { OrderLine(it.optInt("id"), it.optInt("productId"), it.optString("productName"), it.money("unitPrice"), it.optInt("quantity"), it.str("note")) },
)

data class Customer(val id: Int, val name: String, val phone: String?, val address: String?, val visits: Int)
fun parseCustomers(a: JSONArray): List<Customer> = a.objs().map { Customer(it.optInt("id"), it.optString("name"), it.str("phone"), it.str("address"), it.optInt("visits")) }

data class Progress(val name: String, val measure: String, val current: Double, val target: Double, val reached: Boolean)
data class Commission(val enabled: Boolean, val today: Long, val month: Long, val bonus: Long, val progress: List<Progress>)
fun parseCommission(o: JSONObject) = Commission(
    o.optBoolean("enabled"), o.money("today"), o.money("month"), o.money("bonus"),
    o.optJSONArray("progress").objs().map { Progress(it.optString("name"), it.optString("measure"), it.optDouble("current"), it.optDouble("target"), it.optBoolean("reached")) },
)
data class Shift(val state: String, val name: String, val end: String, val start: String, val remainingMin: Int, val overMin: Int, val progress: Float)
fun parseShift(o: JSONObject) = Shift(
    o.optString("state", "none"), o.optString("name", ""), o.optString("end", ""), o.optString("start", ""),
    o.optInt("remainingMin"), o.optInt("overMin"), o.optDouble("progress", 0.0).toFloat(),
)

data class Session(val userId: Int, val name: String, val role: String)

val TYPE_LABEL = mapOf("DineIn" to "داخل سالن", "Takeaway" to "بیرون‌بر", "Delivery" to "ارسالی")
val PREP_LABEL = mapOf("None" to "بدون وضعیت", "Preparing" to "در حال آماده‌سازی", "Ready" to "آماده تحویل", "Delivered" to "تحویل شد")
