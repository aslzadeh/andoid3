@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package ir.gpos.waiter.ui

import ir.gpos.waiter.data.Product

data class CartLine(val p: Product, val qty: Int, val note: String = "")

/** «قیمت همراه»: همان منطق نسخه‌ی وب/صندوق. سرور هنگام ثبت دوباره و نهایی حساب می‌کند؛ این فقط نمایش لحظه‌ای است. */
fun pairAlloc(lines: List<CartLine>): Map<Int, Int> {
    val res = HashMap<Int, Int>()
    for (i in lines) {
        val pr = i.p.pair ?: continue
        var mains = 0
        for (m in lines) if (m.p.pair == null && m.p.id != i.p.id && (pr.cats == null || pr.cats.contains(m.p.categoryId))) mains += m.qty
        res[i.p.id] = if (mains <= 0) 0 else if (pr.all) i.qty else minOf(i.qty, mains)
    }
    return res
}

fun lineTotal(l: CartLine, k: Int): Long {
    val pr = l.p.pair
    return if (pr != null && k > 0) (l.qty - k).toLong() * l.p.price + k.toLong() * pr.price else l.qty.toLong() * l.p.price
}

fun cartCount(lines: List<CartLine>) = lines.sumOf { it.qty }
fun cartTotal(lines: List<CartLine>): Long { val al = pairAlloc(lines); return lines.sumOf { lineTotal(it, al[it.p.id] ?: 0) } }

/** کالاهایی که «فقط همراه» دارند ولی همراهشان در سبد نیست. */
fun missingCompanions(lines: List<CartLine>): List<CartLine> =
    lines.filter { l -> l.p.comp != null && lines.none { m -> m.p.comp == null && m.p.id != l.p.id && (l.p.comp.cats == null || l.p.comp.cats.contains(m.p.categoryId)) } }
