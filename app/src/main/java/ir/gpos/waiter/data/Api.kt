package ir.gpos.waiter.data

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class UnauthorizedException : Exception("نشست منقضی شده")
/** قطع بودن شبکه/سرور (فرق دارد با خطای منطقی که سرور برمی‌گرداند). */
class NetException(msg: String) : IOException(msg)
class ApiException(val code: Int, msg: String) : Exception(msg)

/** ارتباط با سرور تبلت گارسون (همان APIهای نسخه‌ی وب). همه‌ی تابع‌ها مسدودکننده‌اند؛ باید روی رشته‌ی پس‌زمینه صدا زده شوند. */
object Api {
    private fun http(method: String, url: String, token: String?, body: String?, rid: String? = null, timeout: Int = 6000): String {
        val con = try { URL(url).openConnection() as HttpURLConnection } catch (e: Exception) { throw NetException("آدرس نامعتبر") }
        try {
            con.requestMethod = method
            con.connectTimeout = timeout
            con.readTimeout = timeout + 4000
            con.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            con.setRequestProperty("Accept", "application/json")
            if (!token.isNullOrEmpty()) con.setRequestProperty("X-Staff-Token", token)
            if (!rid.isNullOrEmpty()) con.setRequestProperty("X-Req-Id", rid)
            if (body != null) { con.doOutput = true; con.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) } }
            val code = con.responseCode
            if (code == 401) throw UnauthorizedException()
            val stream = if (code in 200..299) con.inputStream else (con.errorStream ?: con.inputStream)
            val txt = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val msg = try { JSONObject(txt).let { it.optString("message", "").ifBlank { it.optString("error", "") } } } catch (e: Exception) { "" }
                throw ApiException(code, msg.ifBlank { "خطای سرور ($code)" })
            }
            return txt
        } catch (e: UnauthorizedException) { throw e
        } catch (e: ApiException) { throw e
        } catch (e: IOException) { throw NetException(e.message ?: "قطع ارتباط")
        } finally { try { con.disconnect() } catch (e: Exception) { } }
    }

    private fun obj(m: String, base: String, path: String, tok: String?, body: JSONObject? = null, rid: String? = null) =
        JSONObject(http(m, base + path, tok, body?.toString(), rid))
    private fun arr(base: String, path: String, tok: String?) = JSONArray(JSONTokener(http("GET", base + path, tok, null)))

    /** آیا این آدرس یک سرور gPos است؟ */
    fun ping(base: String, timeout: Int = 1500): Boolean = try {
        JSONObject(http("GET", "$base/api/ping", null, null, null, timeout)).optBoolean("ok", false)
    } catch (e: Exception) { false }

    /** نتیجه: (userId,name,role,token) یا پیام خطا. */
    class LoginResult(val session: Session?, val token: String, val message: String)
    fun login(base: String, pin: String): LoginResult {
        val o = JSONObject(try { http("POST", "$base/api/login", null, JSONObject().put("pin", pin).toString()) }
        catch (e: ApiException) { return LoginResult(null, "", e.message ?: "خطا") })
        return if (o.optBoolean("success", false)) LoginResult(Session(o.optInt("userId"), o.optString("name"), o.optString("role")), o.optString("token"), "")
        else LoginResult(null, "", o.optString("message", "ورود ناموفق"))
    }

    fun info(base: String): JSONObject = obj("GET", base, "/api/public/info", null)
    fun menu(base: String, t: String) = parseMenu(obj("GET", base, "/api/menu", t))
    fun tables(base: String, t: String) = parseTables(arr(base, "/api/tables", t))
    fun orders(base: String, t: String, uid: Int, all: Boolean) = parseOrders(arr(base, "/api/orders/mine?waiterUserId=$uid&all=${if (all) 1 else 0}", t))
    fun detail(base: String, t: String, id: Int) = parseDetail(obj("GET", base, "/api/orders/$id", t))
    fun commission(base: String, t: String) = parseCommission(obj("GET", base, "/api/commission/mine", t))
    fun shift(base: String, t: String) = parseShift(obj("GET", base, "/api/shift/mine", t))
    fun customers(base: String, t: String, q: String) = parseCustomers(arr(base, "/api/customers/search?q=" + java.net.URLEncoder.encode(q, "UTF-8"), t))

    class Result(val ok: Boolean, val message: String, val orderId: Int = 0)
    private fun res(o: JSONObject) = Result(o.optBoolean("success", false), o.optString("message", ""), o.optInt("orderId"))

    fun createCustomer(base: String, t: String, name: String, phone: String, address: String): Int {
        val o = obj("POST", base, "/api/customers", t, JSONObject().put("name", name).put("phone", phone.ifBlank { null }).put("address", address.ifBlank { null }))
        if (!o.optBoolean("success", false)) throw ApiException(400, o.optString("message", "ثبت مشتری ناموفق"))
        return o.optInt("customerId")
    }

    class Line(val productId: Int, val qty: Int, val note: String?)
    private fun items(l: List<Line>) = JSONArray().also { a -> l.forEach { a.put(JSONObject().put("productId", it.productId).put("quantity", it.qty).put("note", it.note)) } }

    fun createOrder(base: String, t: String, rid: String, uid: Int, wname: String, tableId: Int?, type: String, customerId: Int?, lines: List<Line>, pkg: Boolean, note: String?, address: String?): Result =
        res(obj("POST", base, "/api/orders", t, JSONObject().put("waiterUserId", uid).put("waiterName", wname).put("tableId", tableId)
            .put("orderType", type).put("customerId", customerId).put("items", items(lines)).put("pkg", pkg).put("note", note).put("deliveryAddress", address), rid))

    fun addItems(base: String, t: String, rid: String, orderId: Int, lines: List<Line>, pkg: Boolean): Result =
        res(obj("POST", base, "/api/orders/$orderId/items/batch", t, JSONObject().put("items", items(lines)).put("pkg", pkg), rid))

    fun setQty(base: String, t: String, itemId: Int, qty: Int) = obj("PUT", base, "/api/orders/items/$itemId", t, JSONObject().put("quantity", qty)).optBoolean("success", false)
    fun setItemNote(base: String, t: String, itemId: Int, note: String) = obj("PUT", base, "/api/orders/items/$itemId/note", t, JSONObject().put("note", note)).optBoolean("success", false)
    fun setOrderNote(base: String, t: String, id: Int, note: String) = obj("PUT", base, "/api/orders/$id/note", t, JSONObject().put("note", note)).optBoolean("success", false)
    fun setStatus(base: String, t: String, id: Int, status: String) = obj("PUT", base, "/api/orders/$id/status", t, JSONObject().put("prepStatus", status)).optBoolean("success", false)
    fun setTable(base: String, t: String, id: Int, tableId: Int?): Result = res(obj("PUT", base, "/api/orders/$id/table", t, JSONObject().put("tableId", tableId)))

    class Events(val last: Long, val list: List<JSONObject>)
    fun events(base: String, token: String, after: Long): Events {
        val o = obj("GET", base, "/api/kds/events?after=$after", token)
        val arr = o.optJSONArray("events") ?: JSONArray()
        return Events(o.optLong("last", after), (0 until arr.length()).mapNotNull { arr.optJSONObject(it) })
    }

    fun logout(base: String, token: String) { try { http("POST", "$base/api/staff/logout", token, "{}") } catch (e: Exception) { } }
}
