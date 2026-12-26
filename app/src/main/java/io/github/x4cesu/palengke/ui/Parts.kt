package io.github.x4cesu.palengke.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.x4cesu.palengke.currency
import io.github.x4cesu.palengke.data.ListRow
import io.github.x4cesu.palengke.data.MarketData
import io.github.x4cesu.palengke.domain.COMMON
import io.github.x4cesu.palengke.domain.Aisle
import io.github.x4cesu.palengke.domain.Measure
import io.github.x4cesu.palengke.domain.commonAisle
import io.github.x4cesu.palengke.domain.moneyText
import io.github.x4cesu.palengke.domain.parseMoney
import io.github.x4cesu.palengke.domain.parseQuantity
import io.github.x4cesu.palengke.kit.*
import java.time.LocalDate
import kotlinx.coroutines.delay

const val CURRENT_LIST = "list"

fun chosenList(data: MarketData, settings: Settings): ListRow? {
    val id = settings.extras[CURRENT_LIST]?.toLongOrNull()
    return data.lists.firstOrNull { it.id == id } ?: data.lists.firstOrNull()
}

@Composable
fun currentList(data: MarketData): ListRow? = chosenList(data, LocalSettings.current)

@Composable
fun money(centavos: Long): String = moneyText(centavos, LocalSettings.current.currency)

/** Changes at midnight while the app stays open. */
@Composable
fun rememberToday(): LocalDate {
    val time = LocalApp.current.container.time
    val today by produceState(time.today()) {
        while (true) {
            value = time.today()
            delay(30_000)
        }
    }
    return today
}

/** A change that can be undone, and that may move the next food reminder. */
fun AppModel.edit(onDone: () -> Unit = {}, block: suspend () -> Undo) = act(onDone) {
    val undo = block()
    container.refresh()
    Undo(undo.message) {
        undo.run()
        container.refresh()
    }
}

@Composable
fun NumberInput(label: String, value: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) = OutlinedTextField(
    value, { onChange(it.take(12)) }, modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(12.dp),
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
)

@Composable
fun MoneyInput(label: String, value: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) =
    NumberInput("$label, ${LocalSettings.current.currency.trim()}", value, modifier, onChange)

@Composable
fun AmountInput(quantity: String, unit: Measure, onQuantity: (String) -> Unit, onUnit: (Measure) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        NumberInput("Amount", quantity, Modifier.weight(1f), onQuantity)
        QuietButton(unit.many, Modifier.padding(top = 6.dp)) { picking = true }
    }
    if (picking) PickDialog("Unit", Measure.entries, unit, { it.many }, { picking = false }, onUnit)
}

fun amountProblem(text: String): String? = if (parseQuantity(text) == null) "Enter an amount such as 2, 0.5 or 1/2." else null

/** An empty price is fine. */
fun moneyProblem(text: String): String? = if (text.isNotBlank() && parseMoney(text) == null) "Enter a price such as 85 or 85.50." else null

class Suggestion(val name: String, val aisle: Aisle, val unit: Measure)

/** The user's own items first, then common market items. */
fun suggestions(data: MarketData, typed: String): List<Suggestion> {
    val own = data.products.asReversed().map { Suggestion(it.name, it.aisle, it.unit) }
    val all = (own + COMMON.map { Suggestion(it.name, it.aisle, it.unit) }).distinctBy { it.name.lowercase() }
    return all.filter { it.name.contains(typed, ignoreCase = true) && !it.name.equals(typed, ignoreCase = true) }.sortedBy { !it.name.startsWith(typed, ignoreCase = true) }.take(6)
}

fun aisleOf(data: MarketData, name: String): Aisle? =
    data.named(name)?.aisle ?: commonAisle(name)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NameSuggestions(data: MarketData, typed: String, onPick: (Suggestion) -> Unit) {
    val found = suggestions(data, typed)
    if (found.isEmpty()) return
    FlowRow(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        found.forEach { Chip(it.name, false) { onPick(it) } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StoreInput(data: MarketData, store: String, onChange: (String) -> Unit) {
    TextInput("Store (optional)", store, Modifier.padding(top = 12.dp), onChange = onChange)
    val others = data.stores().filter { !it.equals(store.trim(), ignoreCase = true) }.take(5)
    if (others.isNotEmpty()) {
        FlowRow(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { others.forEach { Chip(it, false) { onChange(it) } } }
    }
}
