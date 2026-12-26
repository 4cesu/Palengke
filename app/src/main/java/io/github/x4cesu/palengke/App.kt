package io.github.x4cesu.palengke

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.x4cesu.palengke.ai.AiSection
import io.github.x4cesu.palengke.ai.KeyPage
import io.github.x4cesu.palengke.ai.KeysPage
import io.github.x4cesu.palengke.data.FOOD_REMINDERS
import io.github.x4cesu.palengke.kit.AppIcons
import io.github.x4cesu.palengke.kit.Line
import io.github.x4cesu.palengke.kit.LocalApp
import io.github.x4cesu.palengke.kit.LocalSettings
import io.github.x4cesu.palengke.kit.Page
import io.github.x4cesu.palengke.kit.PickRow
import io.github.x4cesu.palengke.kit.Section
import io.github.x4cesu.palengke.kit.Settings
import io.github.x4cesu.palengke.kit.SwitchRow
import io.github.x4cesu.palengke.kit.Tab
import io.github.x4cesu.palengke.kit.TimeRow
import io.github.x4cesu.palengke.ui.AiPage
import io.github.x4cesu.palengke.ui.FinishPage
import io.github.x4cesu.palengke.ui.ItemPage
import io.github.x4cesu.palengke.ui.ListEditPage
import io.github.x4cesu.palengke.ui.ListScreen
import io.github.x4cesu.palengke.ui.ListsPage
import io.github.x4cesu.palengke.ui.PantryScreen
import io.github.x4cesu.palengke.ui.PriceEditPage
import io.github.x4cesu.palengke.ui.PricesScreen
import io.github.x4cesu.palengke.ui.ProductPage
import io.github.x4cesu.palengke.ui.ShopPage
import io.github.x4cesu.palengke.ui.StockPage
import io.github.x4cesu.palengke.ui.currentList

val TABS = listOf(
    Tab("list", "List", AppIcons.List, "item", "Add item"),
    Tab("pantry", "Pantry", AppIcons.Box, "stock", "Add food"),
    Tab("prices", "Prices", AppIcons.Tag, "price", "Add price"),
    Tab("more", "More", AppIcons.More),
)

/** Pages a notification may open. */
val LINKABLE = setOf("pantry", "list")

const val SECURE_SCREEN = false
const val BACKUP_NEEDS_PASSWORD = false
const val DELETE_WARNING = "This removes every list, your pantry, all prices and AI keys from this device."

private const val CURRENCY = "currency"
private val CURRENCIES = listOf("₱", "$", "€", "£", "¥", "₩", "₹", "RM", "Rp", "S$", "HK$", "AED ", "SAR ")

val Settings.currency: String get() = extras[CURRENCY] ?: CURRENCIES.first()

@Composable
fun AppPage(page: Page) {
    val app = LocalApp.current
    val loaded by app.container.data.collectAsStateWithLifecycle()
    val data = loaded ?: return
    val list = currentList(data) ?: return
    when (page.route) {
        "pantry" -> PantryScreen(data, list)
        "prices" -> PricesScreen(data)
        "item" -> ItemPage(data, list, page.id)
        "stock" -> StockPage(data, page.id)
        "price" -> PriceEditPage(data, page.id)
        "product" -> ProductPage(data, page.id)
        "lists" -> ListsPage(data, list)
        "list-edit" -> ListEditPage(data, page.id)
        "shop" -> ShopPage(data, list)
        "finish" -> FinishPage(data, list)
        "ai" -> AiPage(data, list)
        "ai_keys" -> KeysPage()
        "ai_key" -> KeyPage(page.id)
        else -> ListScreen(data, list)
    }
}

@Composable
fun MoreExtras() {
    val app = LocalApp.current
    val settings = LocalSettings.current
    val reminders = settings.isOn(FOOD_REMINDERS, default = true)
    AiSection()
    Section("Food reminders") {
        SwitchRow("Food to use soon", "Two days before its date, and on the day", reminders) { on -> app.set { it.with(FOOD_REMINDERS, on) } }
        if (reminders) {
            Line()
            TimeRow("Reminder time", settings.reminderTime) { time -> app.set { it.copy(reminderMinute = time.hour * 60 + time.minute) } }
        }
    }
    Section("Money") {
        PickRow("Currency sign", CURRENCIES, settings.currency, { it.trim() }) { sign -> app.set { it.with(CURRENCY, sign) } }
    }
}
