package io.github.x4cesu.palengke.data

import io.github.x4cesu.palengke.domain.costOf
import io.github.x4cesu.palengke.domain.pricePerUnit
import java.time.LocalDate
import kotlinx.serialization.Serializable

/** Food is worth a look from this many days before its date. */
const val SOON_DAYS = 2L

class Totals(val basket: Long, val all: Long, val withoutPrice: Int)

/** Everything the app knows. Answers questions, never changes. */
@Serializable
data class MarketData(
    val lists: List<ListRow> = emptyList(),
    val products: List<ProductRow> = emptyList(),
    val items: List<ItemRow> = emptyList(),
    val stock: List<StockRow> = emptyList(),
    val prices: List<PriceRow> = emptyList(),
) {
    private val productsById by lazy { products.associateBy { it.id } }

    fun product(id: Long): ProductRow = productsById.getValue(id)
    fun named(name: String): ProductRow? = products.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }

    /** Leaves out rows whose list or product is gone. */
    fun clean(): MarketData {
        val listIds = lists.map { it.id }.toSet()
        val known = products.map { it.id }.toSet()
        return copy(
            items = items.filter { it.listId in listIds && it.productId in known },
            stock = stock.filter { it.productId in known }, prices = prices.filter { it.productId in known },
        )
    }

    /** In the order of a walk through the market. */
    fun itemsOf(listId: Long): List<ItemRow> = items.filter { it.listId == listId }.sortedWith(compareBy({ product(it.productId).aisle }, { it.id }))

    /** From the newest known price that can be compared. */
    fun estimate(item: ItemRow): Long? = prices.filter { it.productId == item.productId && it.unit.kind == item.unit.kind }
        .maxWithOrNull(compareBy({ it.day }, { it.id }))?.let { costOf(it.amount, it.quantity, it.unit, item.quantity, item.unit) }

    fun totals(listId: Long): Totals {
        val costs = itemsOf(listId).map { it to (it.price ?: estimate(it)) }
        return Totals(costs.filter { it.first.ticked }.sumOf { it.second ?: 0 }, costs.sumOf { it.second ?: 0 }, costs.count { it.second == null })
    }

    /** Food past its date comes first. */
    fun useSoon(today: LocalDate): List<StockRow> =
        stock.filter { row -> row.expiresOn?.let { it <= today.plusDays(SOON_DAYS) } == true }.sortedBy { it.expires }

    /** Counts only amounts that can be compared with the level the user set. */
    fun runningLow(): List<ProductRow> = products.filter { product ->
        val low = product.low ?: return@filter false
        stock.filter { it.productId == product.id && it.unit.kind == product.unit.kind }.sumOf { it.quantity * it.unit.factor } <= low * product.unit.factor
    }.sortedBy { it.name.lowercase() }

    fun isListed(productId: Long, listId: Long) = items.any { it.productId == productId && it.listId == listId }

    /** Cheapest first within each kind of unit. */
    fun pricesOf(productId: Long): List<PriceRow> = prices.filter { it.productId == productId }
        .sortedWith(compareBy({ it.unit.kind }, { pricePerUnit(it.amount, it.quantity, it.unit) }, { -it.id }))

    fun stores(): List<String> = prices.sortedByDescending { it.id }.map { it.store }.filter(String::isNotEmpty).distinctBy { it.lowercase() }
}
