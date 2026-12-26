package io.github.x4cesu.palengke.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.github.x4cesu.palengke.currency
import io.github.x4cesu.palengke.data.ItemRow
import io.github.x4cesu.palengke.data.ListRow
import io.github.x4cesu.palengke.data.MarketData
import io.github.x4cesu.palengke.domain.amountText
import io.github.x4cesu.palengke.domain.moneyText
import io.github.x4cesu.palengke.kit.*

/** A tablet shows the pantry beside the receipt. */
@Composable
fun ListScreen(data: MarketData, list: ListRow) {
    if (!LocalWide.current) {
        ListPane(data, list)
        return
    }
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) { ListPane(data, list) }
        Box(Modifier.weight(1f).fillMaxHeight().background(colors.bar)) { PantryPane(data, list, "At home") }
    }
}

@Composable
private fun ListPane(data: MarketData, list: ListRow) {
    val app = LocalApp.current
    val context = LocalContext.current
    val sign = LocalSettings.current.currency
    val items = data.itemsOf(list.id)
    TabPage(list.name, action = {
        if (items.isNotEmpty()) RoundIcon(AppIcons.Share, "Share this list") { share(context, data, list, sign) }
        RoundIcon(AppIcons.Sparkle, "Ask AI for a list") { app.open("ai") }
        RoundIcon(AppIcons.Folder, "Your lists") { app.open("lists") }
    }) {
        BackupHint(data.products.isNotEmpty())
        UpdateCard(Modifier.padding(vertical = 8.dp))
        if (items.isEmpty()) {
            EmptyText("Nothing to buy yet. Tap Add item and type something like \"2 kg bangus\".")
            return@TabPage
        }
        Receipt(data, list, items, shopping = false)
        Buttons(items)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Buttons(items: List<ItemRow>, canShop: Boolean = true) {
    val app = LocalApp.current
    val ticked = items.count { it.ticked }
    FlowRow(Modifier.padding(top = 18.dp), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(10.dp)) {
        if (ticked > 0) MainButton("Done shopping") { app.open("finish") }
        if (canShop && ticked < items.size) QuietButton("Shopping mode") { app.open("shop") }
    }
}

/** Large rows that tick anywhere, and the screen stays on. */
@Composable
fun ShopPage(data: MarketData, list: ListRow) {
    val app = LocalApp.current
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    val items = data.itemsOf(list.id)
    SubPage(list.name, app::back) {
        Hint("Tap a row when it is in your basket. The screen stays on.", Modifier.padding(bottom = 12.dp))
        if (items.isEmpty()) EmptyText("This list is empty.") else Receipt(data, list, items, shopping = true)
        Buttons(items, canShop = false)
    }
}

private val TOOTH = 10.dp

/** A strip of paper with a torn end. */
@Composable
private fun Receipt(data: MarketData, list: ListRow, items: List<ItemRow>, shopping: Boolean) {
    val paper = GenericShape { size, _ ->
        val tooth = size.width / 20
        val deep = size.width / 40
        lineTo(size.width, 0f)
        lineTo(size.width, size.height - deep)
        for (step in 1..20) lineTo(size.width - step * tooth, if (step % 2 == 1) size.height else size.height - deep)
        close()
    }
    val totals = data.totals(list.id)
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(paper).background(colors.bar).padding(horizontal = 16.dp).padding(top = 6.dp, bottom = 16.dp + TOOTH)) {
        items.forEach { ReceiptRow(data, it, shopping) }
        TotalRow("In basket", totals.basket, big = true)
        val budget = list.budget
        TotalRow(if (budget == null) "Whole list" else "Whole list, budget ${money(budget)}", totals.all, big = false)
        if (budget != null && totals.all > budget) Hint("${money(totals.all - budget)} over your budget", color = colors.bad)
        if (totals.withoutPrice > 0) Hint(if (totals.withoutPrice == 1) "1 item has no price yet" else "${totals.withoutPrice} items have no price yet")
    }
}

@Composable
private fun TotalRow(label: String, amount: Long, big: Boolean) = Row(
    Modifier.fillMaxWidth().padding(top = if (big) 12.dp else 2.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp),
) {
    Text(label, Modifier.weight(1f).alignByBaseline(), color = if (big) colors.ink else colors.soft)
    Text(money(amount), Modifier.alignByBaseline(), if (big) colors.ink else colors.soft, style = if (big) type.headlineLarge else type.titleLarge)
}

@Composable
private fun ReceiptRow(data: MarketData, item: ItemRow, shopping: Boolean) {
    val app = LocalApp.current
    val product = data.product(item.productId)
    val line = colors.line
    val tick = { on: Boolean -> app.change { app.container.market.tick(item.id, on) } }
    val whole = if (shopping) Modifier.toggleable(item.ticked, role = Role.Checkbox, onValueChange = tick) else Modifier
    Row(
        Modifier.fillMaxWidth().then(whole).heightIn(min = if (shopping) 72.dp else 58.dp).drawBehind {
            drawLine(line, Offset(0f, size.height), Offset(size.width, size.height), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
        }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val box = if (shopping) Modifier else Modifier.toggleable(item.ticked, role = Role.Checkbox, onValueChange = tick).semantics { contentDescription = product.name }
        Box(box.size(48.dp), Alignment.CenterStart) { Tick(item.ticked) }
        val open = if (shopping) Modifier else Modifier.clickable(role = Role.Button, onClickLabel = "Change") { app.open("item", item.id) }
        Row(open.weight(1f).heightIn(min = 48.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    product.name, color = if (item.ticked) colors.soft else colors.ink, style = if (shopping) type.titleLarge else type.titleMedium,
                    textDecoration = if (item.ticked) TextDecoration.LineThrough else null,
                )
                Hint(amountText(item.quantity, item.unit))
            }
            val guess = if (item.price == null) data.estimate(item) else null
            if (item.price != null) {
                Text(money(item.price), style = type.titleMedium)
            } else if (guess != null) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(money(guess), color = colors.soft, style = type.titleMedium)
                    Hint("last price", Modifier, colors.soft)
                }
            } else if (!shopping) {
                Hint("Add price", color = colors.main)
            }
        }
    }
}

@Composable
private fun Tick(on: Boolean) {
    val shape = RoundedCornerShape(8.dp)
    Box(Modifier.size(28.dp).background(if (on) colors.main else Color.Transparent, shape).border(2.5.dp, if (on) colors.main else colors.soft, shape), Alignment.Center) {
        if (on) Icon(AppIcons.Check, null, Modifier.size(18.dp), tint = colors.onMain)
    }
}

private fun share(context: Context, data: MarketData, list: ListRow, sign: String) {
    val lines = data.itemsOf(list.id).map { item ->
        val price = item.price?.let { ", " + moneyText(it, sign) }.orEmpty()
        "${if (item.ticked) "[x]" else "[ ]"} ${data.product(item.productId).name}, ${amountText(item.quantity, item.unit)}$price"
    }
    val text = (listOf(list.name) + lines + "Total: ${moneyText(data.totals(list.id).all, sign)}").joinToString("\n")
    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share list"))
}

@Composable
fun ListsPage(data: MarketData, current: ListRow) {
    val app = LocalApp.current
    SubPage("Your lists", app::back) {
        data.lists.forEach { list ->
            val left = data.itemsOf(list.id).count { !it.ticked }
            val detail = (if (list.id == current.id) "Open now, " else "") + if (left == 1) "1 item to buy" else "$left items to buy"
            ItemRow(list.name, detail, onClick = { app.set { it.with(CURRENT_LIST, list.id) }; app.home() }) {
                RoundIcon(AppIcons.Edit, "Change ${list.name}") { app.open("list-edit", list.id) }
            }
            Line()
        }
        MainButton("New list", Modifier.padding(top = 20.dp)) { app.open("list-edit") }
    }
}
