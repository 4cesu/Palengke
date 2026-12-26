package io.github.x4cesu.palengke.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.x4cesu.palengke.data.Finish
import io.github.x4cesu.palengke.data.ListRow
import io.github.x4cesu.palengke.data.MarketData
import io.github.x4cesu.palengke.domain.Aisle
import io.github.x4cesu.palengke.domain.Measure
import io.github.x4cesu.palengke.domain.amountText
import io.github.x4cesu.palengke.domain.numberText
import io.github.x4cesu.palengke.domain.parseMoney
import io.github.x4cesu.palengke.domain.parseQuantity
import io.github.x4cesu.palengke.domain.parseTyped
import io.github.x4cesu.palengke.domain.plainMoney
import io.github.x4cesu.palengke.kit.*
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val FOOD_DATES = LocalDate.of(2020, 1, 1)..LocalDate.of(2100, 12, 31)
private const val STORE = "store"

/** What is typed in a form about one item. Saved as text, so it survives rotation and a closed app. */
@Serializable
private data class Draft(
    val name: String = "", val quantity: String = "1", val unit: Measure = Measure.PC, val price: String = "", val aisle: Aisle? = null,
    val expires: String? = null, val low: String = "",
)

@Composable
private fun rememberDraft(start: Draft): MutableState<Draft> {
    val saver = androidx.compose.runtime.saveable.Saver<MutableState<Draft>, String>(
        { Json.encodeToString(Draft.serializer(), it.value) }, { mutableStateOf(Json.decodeFromString(Draft.serializer(), it)) },
    )
    return rememberSaveable(saver = saver) { mutableStateOf(start) }
}

@Composable
private fun AisleRow(data: MarketData, draft: Draft, name: String, onPick: (Aisle) -> Unit) =
    PickRow("Section", Aisle.entries, draft.aisle ?: aisleOf(data, name) ?: Aisle.OTHER, { it.label }, onPick)

@Composable
fun ItemPage(data: MarketData, list: ListRow, id: Long) {
    val app = LocalApp.current
    val item = data.items.firstOrNull { it.id == id }
    val start = remember {
        if (item == null) Draft() else Draft(data.product(item.productId).name, numberText(item.quantity), item.unit, item.price?.let(::plainMoney).orEmpty(), data.product(item.productId).aisle)
    }
    var draft by rememberDraft(start)
    var tried by rememberSaveable { mutableStateOf(false) }
    // A new item can be typed as one line, such as "2 kg bangus".
    val typed = if (id == 0L) parseTyped(draft.name) else parseTyped("").copy(name = draft.name.trim())
    val name = typed.name
    FormPage(if (id == 0L) "Add to ${list.name}" else "Change item", changed = draft != start) {
        if (id != 0L && item == null) {
            EmptyText("This item was deleted.")
            return@FormPage
        }
        TextInput(if (id == 0L) "Item, such as: 2 kg bangus" else "Item", draft.name, Modifier.padding(top = 8.dp)) { text ->
            val new = if (id == 0L) parseTyped(text) else null
            val known = new?.name?.let { suggestions(data, it).firstOrNull { found -> found.name.equals(it, ignoreCase = true) } }
            draft = draft.copy(name = text, quantity = new?.quantity?.let(::numberText) ?: draft.quantity, unit = new?.unit ?: known?.unit ?: draft.unit)
        }
        if (id == 0L) {
            NameSuggestions(data, name) { pick ->
                val unit = typed.unit ?: pick.unit
                draft = draft.copy(name = pick.name, aisle = pick.aisle, unit = unit, quantity = typed.quantity?.let(::numberText) ?: numberText(unit.usual))
            }
        }
        AmountInput(draft.quantity, draft.unit, { draft = draft.copy(quantity = it) }, { draft = draft.copy(unit = it) })
        MoneyInput("Price for all of it (optional)", draft.price, Modifier.padding(top = 12.dp)) { draft = draft.copy(price = it) }
        AisleRow(data, draft, name) { draft = draft.copy(aisle = it) }
        val problem = if (name.isEmpty()) "Type what you want to buy." else amountProblem(draft.quantity) ?: moneyProblem(draft.price)
        Problem(problem.takeIf { tried })
        fun save(onDone: () -> Unit) {
            tried = true
            val quantity = parseQuantity(draft.quantity)
            if (problem != null || quantity == null) return
            app.edit(onDone) { app.container.market.saveItem(list.id, id, name, quantity, draft.unit, parseMoney(draft.price), draft.aisle ?: aisleOf(data, name)) }
        }
        MainButton(if (id == 0L) "Add item" else "Save item", Modifier.fillMaxWidth().padding(top = 12.dp)) { save(app::back) }
        if (id == 0L) {
            QuietButton("Add and type another", Modifier.fillMaxWidth().padding(top = 10.dp)) { save { draft = Draft(); tried = false } }
        } else {
            QuietButton("Delete item", Modifier.padding(top = 28.dp), danger = true) { app.edit(app::back) { app.container.market.deleteItem(id) } }
        }
    }
}

@Composable
fun StockPage(data: MarketData, id: Long) {
    val app = LocalApp.current
    val row = data.stock.firstOrNull { it.id == id }
    val start = remember {
        val product = row?.let { data.product(it.productId) }
        // The level is kept in the product's unit, so it is only shown when that is the unit on screen.
        if (row == null || product == null) Draft() else Draft(product.name, numberText(row.quantity), row.unit, "", product.aisle, row.expires, product.low?.takeIf { product.unit == row.unit }?.let(::numberText).orEmpty())
    }
    var draft by rememberDraft(start)
    var tried by rememberSaveable { mutableStateOf(false) }
    val name = draft.name.trim()
    FormPage(if (id == 0L) "Add food at home" else "Change food", changed = draft != start) {
        if (id != 0L && row == null) {
            EmptyText("This food is no longer in your pantry.")
            return@FormPage
        }
        TextInput("Food", draft.name, Modifier.padding(top = 8.dp)) { draft = draft.copy(name = it) }
        if (id == 0L) NameSuggestions(data, name) { pick -> draft = draft.copy(name = pick.name, aisle = pick.aisle, unit = pick.unit, quantity = numberText(pick.unit.usual)) }
        AmountInput(draft.quantity, draft.unit, { draft = draft.copy(quantity = it) }, { draft = draft.copy(unit = it) })
        if (row != null) {
            Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(10.dp)) {
                val half = (parseQuantity(draft.quantity) ?: row.quantity) / 2
                QuietButton("Half left", enabled = half > 0) { draft = draft.copy(quantity = numberText(half)) }
                QuietButton("Used up") { app.edit(app::back) { app.container.market.usedUp(row) } }
            }
        }
        DateRow("Use before (optional)", draft.expires?.let(LocalDate::parse), FOOD_DATES, app.container.time.today()) { draft = draft.copy(expires = it.toString()) }
        if (draft.expires != null) QuietButton("Remove date") { draft = draft.copy(expires = null) }
        AisleRow(data, draft, name) { draft = draft.copy(aisle = it) }
        NumberInput("Running low at, ${draft.unit.many} (optional)", draft.low, Modifier.padding(top = 12.dp)) { draft = draft.copy(low = it) }
        Hint("At this amount it shows up under Running low, ready to add to your list.", Modifier.padding(top = 6.dp))
        val low = parseQuantity(draft.low)
        val problem = when {
            name.isEmpty() -> "Type the name of the food."
            draft.low.isNotBlank() && low == null -> "Enter the low amount as a number, or leave it empty."
            else -> amountProblem(draft.quantity)
        }
        Problem(problem.takeIf { tried })
        MainButton("Save food", Modifier.fillMaxWidth().padding(top = 12.dp)) {
            tried = true
            val quantity = parseQuantity(draft.quantity)
            if (problem == null && quantity != null) {
                app.edit(app::back) { app.container.market.saveStock(id, name, quantity, draft.unit, draft.aisle ?: aisleOf(data, name), draft.expires, low, stopWatching = start.low.isNotEmpty() && low == null) }
            }
        }
    }
}

/** [productId] fills in the name when it was opened from a product. */
@Composable
fun PriceEditPage(data: MarketData, productId: Long) {
    val app = LocalApp.current
    val start = remember { data.products.firstOrNull { it.id == productId }?.let { Draft(it.name, unit = it.unit) } ?: Draft(unit = Measure.KG) }
    var draft by rememberDraft(start)
    var store by rememberText()
    var day by rememberSaveable { mutableStateOf(app.container.time.today().toString()) }
    var tried by rememberSaveable { mutableStateOf(false) }
    FormPage("Add a price", changed = draft != start || store.isNotEmpty()) {
        TextInput("Item", draft.name, Modifier.padding(top = 8.dp)) { draft = draft.copy(name = it) }
        if (productId == 0L) NameSuggestions(data, draft.name.trim()) { draft = draft.copy(name = it.name, unit = it.unit) }
        MoneyInput("Price", draft.price, Modifier.padding(top = 12.dp)) { draft = draft.copy(price = it) }
        AmountInput(draft.quantity, draft.unit, { draft = draft.copy(quantity = it) }, { draft = draft.copy(unit = it) })
        StoreInput(data, store) { store = it }
        DateRow("Seen on", LocalDate.parse(day), LocalDate.of(2020, 1, 1)..app.container.time.today(), app.container.time.today()) { day = it.toString() }
        val problem = when {
            draft.name.isBlank() -> "Type the name of the item."
            draft.price.isBlank() -> "Enter the price."
            else -> moneyProblem(draft.price) ?: amountProblem(draft.quantity)
        }
        Problem(problem.takeIf { tried })
        MainButton("Save price", Modifier.fillMaxWidth().padding(top = 12.dp)) {
            tried = true
            val amount = parseMoney(draft.price)
            val quantity = parseQuantity(draft.quantity)
            if (problem == null && amount != null && quantity != null) {
                app.edit(app::back) { app.container.market.savePrice(draft.name, store, amount, quantity, draft.unit, LocalDate.parse(day)) }
            }
        }
    }
}

@Composable
fun ListEditPage(data: MarketData, id: Long) {
    val app = LocalApp.current
    val list = data.lists.firstOrNull { it.id == id }
    val oldBudget = list?.budget?.let(::plainMoney).orEmpty()
    var name by rememberText(list?.name.orEmpty())
    var budget by rememberText(oldBudget)
    var tried by rememberSaveable { mutableStateOf(false) }
    FormPage(if (id == 0L) "New list" else "Change list", changed = name != list?.name.orEmpty() || budget != oldBudget) {
        TextInput("Name, such as: Saturday market", name, Modifier.padding(top = 8.dp)) { name = it }
        MoneyInput("Budget (optional)", budget, Modifier.padding(top = 12.dp)) { budget = it }
        val problem = if (name.isBlank()) "Give this list a name." else moneyProblem(budget)
        Problem(problem.takeIf { tried })
        MainButton("Save list", Modifier.fillMaxWidth().padding(top = 12.dp)) {
            tried = true
            if (problem == null) {
                app.change(onDone = if (id == 0L) app::home else app::back) {
                    val saved = app.container.market.saveList(ListRow(id, name, parseMoney(budget)))
                    if (id == 0L) app.container.settings.update { it.with(CURRENT_LIST, saved) }
                }
            }
        }
        if (list != null) QuietButton("Delete list", Modifier.padding(top = 28.dp), danger = true) { app.edit(app::back) { app.container.market.deleteList(list) } }
    }
}

/** Ticked items leave the list. The user chooses which ones to keep track of at home. */
@Composable
fun FinishPage(data: MarketData, list: ListRow) {
    val app = LocalApp.current
    val ticked = data.itemsOf(list.id).filter { it.ticked }
    var store by rememberText(LocalSettings.current.extras[STORE].orEmpty())
    // Things like soap start switched off, because the pantry is about food.
    var switched by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    var dates by rememberSaveable { mutableStateOf(emptyMap<Long, String>()) }
    SubPage("Done shopping", app::back) {
        if (ticked.isEmpty()) {
            EmptyText("Nothing is ticked on this list.")
            return@SubPage
        }
        StoreInput(data, store) { store = it }
        Hint("Prices you entered are remembered for this store.", Modifier.padding(top = 6.dp))
        fun keeps(item: io.github.x4cesu.palengke.data.ItemRow) = (data.product(item.productId).aisle != Aisle.HOME) != (item.id in switched)
        Section("Move to your pantry") {
            ticked.forEach { item ->
                SwitchRow(data.product(item.productId).name, amountText(item.quantity, item.unit), keeps(item)) { switched = if (item.id in switched) switched - item.id else switched + item.id }
                if (keeps(item)) DateRow("Use before (optional)", dates[item.id]?.let(LocalDate::parse), FOOD_DATES, app.container.time.today()) { dates = dates + (item.id to it.toString()) }
                Line()
            }
        }
        Text("Ticked items leave ${list.name}. What you did not tick stays.", Modifier.padding(top = 16.dp), color = colors.soft)
        MainButton("Save shopping", Modifier.fillMaxWidth().padding(top = 16.dp)) {
            val choices = ticked.associate { it.id to Finish(keeps(it), dates[it.id]) }
            app.edit(app::home) {
                app.container.market.finish(list.id, store, choices).also { app.container.settings.update { it.with(STORE, store.trim()) } }
            }
        }
    }
}
