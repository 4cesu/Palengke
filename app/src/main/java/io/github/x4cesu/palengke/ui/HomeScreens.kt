package io.github.x4cesu.palengke.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.x4cesu.palengke.data.ListRow
import io.github.x4cesu.palengke.data.MarketData
import io.github.x4cesu.palengke.data.PriceRow
import io.github.x4cesu.palengke.data.StockRow
import io.github.x4cesu.palengke.data.Wanted
import io.github.x4cesu.palengke.domain.amountText
import io.github.x4cesu.palengke.domain.pricePerUnit
import io.github.x4cesu.palengke.kit.*
import java.time.LocalDate

@Composable
fun PantryScreen(data: MarketData, list: ListRow) = PantryPane(data, list, "Your pantry")

@Composable
fun PantryPane(data: MarketData, list: ListRow, title: String) {
    val app = LocalApp.current
    val today = rememberToday()
    TabPage(title) {
        if (data.stock.any { it.expires != null }) NotificationHint("Reminders are off, so Palengke cannot tell you which food to use soon.")
        val low = data.runningLow()
        if (data.stock.isEmpty() && low.isEmpty()) {
            EmptyText("Food you buy moves here when you finish shopping. You can also add what you have at home now.")
            return@TabPage
        }
        val soon = data.useSoon(today)
        if (soon.isNotEmpty()) Section("Use soon") { soon.forEach { FoodRow(data, it, today) } }
        if (low.isNotEmpty()) {
            Section("Running low") {
                low.forEach { product ->
                    val left = data.stock.filter { it.productId == product.id }
                    ItemRow(product.name, if (left.isEmpty()) "None left" else left.joinToString(", ") { amountText(it.quantity, it.unit) } + " left") {
                        if (data.isListed(product.id, list.id)) {
                            Hint("On your list")
                        } else {
                            MainButton("Add to list") { app.edit { app.container.market.addAll(list.id, listOf(Wanted(product.name, product.unit.usual, product.unit))) } }
                        }
                        if (left.isEmpty()) RoundIcon(AppIcons.Close, "Stop watching ${product.name}") { app.edit { app.container.market.stopWatching(product) } }
                    }
                    Line()
                }
            }
        }
        data.stock.filter { it !in soon }.groupBy { data.product(it.productId).aisle }.toSortedMap().forEach { (aisle, rows) ->
            Section(aisle.label) { rows.sortedBy { data.product(it.productId).name.lowercase() }.forEach { FoodRow(data, it, today) } }
        }
    }
}

@Composable
private fun FoodRow(data: MarketData, row: StockRow, today: LocalDate) {
    val app = LocalApp.current
    val date = row.expiresOn
    val detail = when {
        date == null -> null
        date < today -> "Its date was ${longDate(date)}"
        date == today -> "Its date is today"
        else -> "Use before ${longDate(date)}"
    }
    ItemRow(data.product(row.productId).name, detail, detailColor = if (date != null && date <= today) colors.bad else colors.soft, onClick = { app.open("stock", row.id) }) {
        Text(amountText(row.quantity, row.unit), style = type.titleMedium)
    }
    Line()
}

@Composable
private fun unitPrice(row: PriceRow) = "${money(pricePerUnit(row.amount, row.quantity, row.unit))} per ${row.unit.compareIn.one}"

private fun where(row: PriceRow) = (if (row.store.isEmpty()) "" else "at ${row.store}, ") + longDate(LocalDate.parse(row.day))

@Composable
fun PricesScreen(data: MarketData) {
    val app = LocalApp.current
    var search by rememberSaveable { mutableStateOf("") }
    TabPage("Prices you have seen") {
        val known = data.products.filter { product -> data.prices.any { it.productId == product.id } }
        if (known.isEmpty()) {
            EmptyText("Enter prices on your list, or add one here. Palengke then shows where each item was cheapest.")
            return@TabPage
        }
        TextInput("Search items", search, Modifier.padding(top = 8.dp)) { search = it }
        val found = known.filter { it.name.contains(search.trim(), ignoreCase = true) }.sortedBy { it.name.lowercase() }
        if (found.isEmpty()) EmptyText("No item matches. Try fewer letters.")
        found.forEach { product ->
            val best = data.pricesOf(product.id).first()
            LinkRow(product.name, "Lowest ${unitPrice(best)} ${where(best)}") { app.open("product", product.id) }
            Line()
        }
    }
}

@Composable
fun ProductPage(data: MarketData, id: Long) {
    val app = LocalApp.current
    val product = data.products.firstOrNull { it.id == id }
    SubPage(product?.name ?: "Prices", app::back) {
        val prices = data.pricesOf(id)
        if (product == null || prices.isEmpty()) {
            EmptyText("There are no prices for this item anymore.")
            return@SubPage
        }
        MainButton("Add price", Modifier.padding(vertical = 8.dp)) { app.open("price", id) }
        prices.groupBy { it.unit.kind }.values.forEach { same ->
            val cheapest = same.first()
            same.groupBy { it.store.lowercase() }.values.sortedBy { pricePerUnit(it.first().amount, it.first().quantity, it.first().unit) }.forEach { rows ->
                Section(rows.first().store.ifEmpty { "No store" }) {
                    val last = rows.maxWith(compareBy({ it.day }, { it.id }))
                    if (cheapest in rows && same.distinctBy { it.store.lowercase() }.size > 1) Hint("Cheapest store you have seen", color = colors.main)
                    FactRow("Lowest", "${unitPrice(rows.first())}, ${longDate(LocalDate.parse(rows.first().day))}")
                    FactRow("Last", "${unitPrice(last)}, ${longDate(LocalDate.parse(last.day))}")
                }
            }
        }
        Section("All prices") {
            prices.sortedByDescending { it.day }.forEach { row ->
                ItemRow("${money(row.amount)} for ${amountText(row.quantity, row.unit)}", where(row).replaceFirstChar { it.uppercase() }) {
                    RoundIcon(AppIcons.Trash, "Delete this price") { app.edit { app.container.market.deletePrice(row.id) } }
                }
                Line()
            }
        }
    }
}
