package io.github.x4cesu.palengke.data

import androidx.room.withTransaction
import io.github.x4cesu.palengke.domain.Aisle
import io.github.x4cesu.palengke.domain.MAX_MONEY
import io.github.x4cesu.palengke.domain.MAX_QUANTITY
import io.github.x4cesu.palengke.domain.Measure
import io.github.x4cesu.palengke.domain.commonAisle
import io.github.x4cesu.palengke.domain.costOf
import io.github.x4cesu.palengke.domain.tidyName
import io.github.x4cesu.palengke.kit.AppException
import io.github.x4cesu.palengke.kit.BackupStore
import io.github.x4cesu.palengke.kit.CheckedData
import io.github.x4cesu.palengke.kit.FileVault
import io.github.x4cesu.palengke.kit.Snapshot
import io.github.x4cesu.palengke.kit.TimeSource
import io.github.x4cesu.palengke.kit.Undo
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

const val MAX_NAME = 60
private const val MAX_ROWS = 50_000
private val DATES = LocalDate.of(2000, 1, 1)..LocalDate.of(2200, 1, 1)
private val json = Json { encodeDefaults = true }

/** An item as another app or a form describes it. */
@Serializable
data class Wanted(val name: String, val quantity: Long, val unit: Measure, val expires: String? = null)

class Finish(val toPantry: Boolean, val expires: String?)

/** Every change to lists, pantry and prices. Each one happens completely or not at all. */
class Market(private val database: MarketDatabase, override val vault: FileVault, private val time: TimeSource) : BackupStore {
    private val dao = database.market()

    val all: Flow<MarketData> = combine(dao.lists(), dao.products(), dao.items(), dao.stock(), dao.prices()) { lists, products, items, stock, prices ->
        MarketData(lists, products, items, stock, prices).clean()
    }

    suspend fun read(): MarketData = database.withTransaction {
        MarketData(dao.readLists(), dao.readProducts(), dao.readItems(), dao.readStock(), dao.readPrices()).clean()
    }

    /** Undo puts back only the rows this change touched, so later changes to other rows stay. */
    private suspend fun edit(message: String, change: suspend (MarketData) -> Unit): Undo {
        val (before, after) = database.withTransaction {
            val old = read()
            change(old)
            old to read()
        }
        return Undo(message) {
            database.withTransaction {
                takeBack(before.lists, after.lists, dao::deleteList) { dao.put(it) }
                // New products stay, because something newer may use them.
                takeBack(before.products, after.products, {}) { dao.put(it) }
                takeBack(before.items, after.items, dao::deleteItem) { dao.put(it) }
                takeBack(before.stock, after.stock, dao::deleteStock) { dao.put(it) }
                takeBack(before.prices, after.prices, dao::deletePrice) { dao.put(it) }
            }
        }
    }

    private suspend fun <T : Row> takeBack(before: List<T>, after: List<T>, delete: suspend (Long) -> Unit, put: suspend (T) -> Unit) {
        val old = before.associateBy { it.id }
        after.filter { it.id !in old }.forEach { delete(it.id) }
        (before - after.toSet()).forEach { put(it) }
    }

    /** The first start needs one list. */
    suspend fun ensureList() = database.withTransaction { if (dao.readLists().isEmpty()) dao.put(ListRow(name = "Groceries")) }

    suspend fun saveList(list: ListRow): Long {
        val clean = list.copy(name = checkName(list.name, "Give this list a name."))
        val id = dao.put(clean)
        return if (list.id == 0L) id else list.id
    }

    suspend fun deleteList(list: ListRow): Undo = edit("${list.name} deleted") { old ->
        if (old.lists.size < 2) throw AppException("This is your only list. Make another one first.")
        old.items.filter { it.listId == list.id }.forEach { dao.deleteItem(it.id) }
        dao.deleteList(list.id)
    }

    /** Finds or makes a product. The unit of its low level is kept, because the level would mean something else. */
    private suspend fun productFor(name: String, aisle: Aisle?, unit: Measure): ProductRow {
        val clean = checkName(name, "Give this item a name.")
        val old = read().named(clean)
        val new = old?.copy(aisle = aisle ?: old.aisle, unit = if (old.low == null) unit else old.unit) ?: ProductRow(name = clean, aisle = aisle ?: commonAisle(clean) ?: Aisle.OTHER, unit = unit)
        if (new == old) return new
        val id = dao.put(new)
        return if (old == null) new.copy(id = id) else new
    }

    /** The same product in the same unit becomes one row, unless one of them is already in the basket. */
    private suspend fun addToList(row: ItemRow) {
        val same = if (row.ticked) null else read().items.firstOrNull { it.listId == row.listId && it.productId == row.productId && it.unit == row.unit && !it.ticked && it.id != row.id }
        if (same == null) {
            dao.put(row)
            return
        }
        if (row.id != 0L) dao.deleteItem(row.id)
        // One known price also counts for the part without a price.
        val known = listOf(same, row).firstOrNull { it.price != null }
        fun priceOf(part: ItemRow) = part.price ?: known?.price?.let { costOf(it, known.quantity, known.unit, part.quantity, part.unit) }
        val price = if (known == null) null else ((priceOf(same) ?: 0) + (priceOf(row) ?: 0)).coerceAtMost(MAX_MONEY)
        dao.put(same.copy(quantity = (same.quantity + row.quantity).coerceAtMost(MAX_QUANTITY), price = price))
    }

    suspend fun saveItem(listId: Long, id: Long, name: String, quantity: Long, unit: Measure, price: Long?, aisle: Aisle?): Undo =
        edit(if (id == 0L) "${tidyName(name)} added" else "${tidyName(name)} saved") { old ->
            val was = old.items.firstOrNull { it.id == id }
            if (id != 0L && was == null) throw AppException("This item was deleted.")
            val product = productFor(name, aisle, unit)
            addToList(ItemRow(id, was?.listId ?: listId, product.id, quantity, unit, price, was?.ticked ?: false))
        }

    suspend fun tick(id: Long, on: Boolean) = database.withTransaction {
        dao.readItems().firstOrNull { it.id == id }?.let { addToList(it.copy(ticked = on)) }
    }

    suspend fun deleteItem(id: Long): Undo = edit("Item deleted") { dao.deleteItem(id) }

    suspend fun addAll(listId: Long, wanted: List<Wanted>): Undo = edit(if (wanted.size == 1) "${tidyName(wanted.first().name)} added to the list" else "${wanted.size} items added to the list") {
        wanted.forEach { addToList(ItemRow(listId = listId, productId = productFor(it.name, null, it.unit).id, quantity = it.quantity, unit = it.unit)) }
    }

    /** Takes ticked items off the list, so doing it twice cannot add them to the pantry twice. */
    suspend fun finish(listId: Long, store: String, choices: Map<Long, Finish>): Undo = edit("Shopping saved") { old ->
        val bought = old.itemsOf(listId).filter { it.ticked && it.id in choices }
        if (bought.isEmpty()) throw AppException("Nothing is ticked on this list.")
        bought.forEach { item ->
            val choice = choices.getValue(item.id)
            if (item.price != null) dao.put(PriceRow(productId = item.productId, store = store.trim(), amount = item.price, quantity = item.quantity, unit = item.unit, day = time.today().toString()))
            if (choice.toPantry) addStock(StockRow(productId = item.productId, quantity = item.quantity, unit = item.unit, expires = choice.expires))
            dao.deleteItem(item.id)
        }
    }

    private suspend fun addStock(row: StockRow) {
        val same = read().stock.firstOrNull { it.productId == row.productId && it.unit == row.unit && it.expires == row.expires && it.id != row.id }
        if (same == null) {
            dao.put(row)
            return
        }
        if (row.id != 0L) dao.deleteStock(row.id)
        dao.put(same.copy(quantity = (same.quantity + row.quantity).coerceAtMost(MAX_QUANTITY)))
    }

    /** [low] is in [unit]. Without one the old level stays, unless [stopWatching] is set. */
    suspend fun saveStock(id: Long, name: String, quantity: Long, unit: Measure, aisle: Aisle?, expires: String?, low: Long?, stopWatching: Boolean = false): Undo = edit("${tidyName(name)} saved") { old ->
        if (id != 0L && old.stock.none { it.id == id }) throw AppException("This food was already removed.")
        val product = productFor(name, aisle, unit)
        if (low != null || stopWatching) dao.put(product.copy(unit = unit, low = low))
        addStock(StockRow(id, product.id, quantity, unit, expires))
    }

    suspend fun usedUp(row: StockRow): Undo = edit("${read().product(row.productId).name} used up") { dao.deleteStock(row.id) }

    suspend fun stopWatching(product: ProductRow): Undo = edit("${product.name} is no longer watched") { dao.put(product.copy(low = null)) }

    suspend fun savePrice(name: String, store: String, amount: Long, quantity: Long, unit: Measure, day: LocalDate): Undo = edit("Price saved") {
        val product = productFor(name, null, unit)
        dao.put(PriceRow(productId = product.id, store = store.trim(), amount = amount, quantity = quantity, unit = unit, day = day.toString()))
    }

    suspend fun deletePrice(id: Long): Undo = edit("Price deleted") { dao.deletePrice(id) }

    suspend fun deleteAll() = replace(MarketData())

    private suspend fun replace(data: MarketData) = database.withTransaction {
        dao.readLists().forEach { dao.deleteList(it.id) }
        dao.readProducts().forEach { dao.deleteProduct(it.id) }
        dao.readItems().forEach { dao.deleteItem(it.id) }
        dao.readStock().forEach { dao.deleteStock(it.id) }
        dao.readPrices().forEach { dao.deletePrice(it.id) }
        data.lists.forEach { dao.put(it) }
        data.products.forEach { dao.put(it) }
        data.items.forEach { dao.put(it) }
        data.stock.forEach { dao.put(it) }
        data.prices.forEach { dao.put(it) }
    }

    private fun checkName(name: String, problem: String): String {
        if (name.isBlank()) throw AppException(problem)
        return tidyName(name).take(MAX_NAME)
    }

    // Backup

    override val dataVersion = 1

    override suspend fun snapshot() = Snapshot(json.encodeToJsonElement(MarketData.serializer(), read()), emptySet())

    private class Checked(val data: MarketData) : CheckedData {
        override val files = emptySet<String>()
        override val summary = listOf("Lists", "Items on lists", "Foods in the pantry", "Prices").zip(listOf(data.lists, data.items, data.stock, data.prices).map { it.size.toString() })
    }

    override fun check(data: JsonElement, version: Int): CheckedData {
        val market = json.decodeFromJsonElement(MarketData.serializer(), data)
        val tables = listOf(market.lists, market.products, market.items, market.stock, market.prices)
        tables.forEach { rows -> require(rows.size <= MAX_ROWS && rows.all { it.id > 0 } && rows.distinctBy { it.id }.size == rows.size) }
        require(market.lists.isNotEmpty() && market.clean() == market)
        require((market.lists.map { it.name } + market.products.map { it.name }).all { it.isNotBlank() && it.length <= MAX_NAME })
        require(market.products.distinctBy { it.name.lowercase() }.size == market.products.size)
        val quantities = market.items.map { it.quantity } + market.stock.map { it.quantity } + market.prices.map { it.quantity } + market.products.mapNotNull { it.low }
        require(quantities.all { it in 1..MAX_QUANTITY })
        require((market.lists.mapNotNull { it.budget } + market.items.mapNotNull { it.price } + market.prices.map { it.amount }).all { it in 0..MAX_MONEY })
        require(market.prices.all { it.store.length <= MAX_NAME })
        require((market.stock.mapNotNull { it.expires } + market.prices.map { it.day }).all { LocalDate.parse(it) in DATES })
        return Checked(market)
    }

    override suspend fun replaceAll(data: CheckedData, newNames: Map<String, String>) = replace((data as Checked).data)
}
