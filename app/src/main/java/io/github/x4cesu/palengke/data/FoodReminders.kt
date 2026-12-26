package io.github.x4cesu.palengke.data

import io.github.x4cesu.palengke.kit.Notice
import io.github.x4cesu.palengke.kit.Page
import io.github.x4cesu.palengke.kit.ReminderSource
import io.github.x4cesu.palengke.kit.Settings
import io.github.x4cesu.palengke.kit.SettingsRepository
import io.github.x4cesu.palengke.kit.TimeSource
import java.time.Instant
import java.time.LocalDate

const val FOOD_REMINDERS = "food_reminders"
private const val TAG = "food"

/** At most one notice a day: two days before a date, and on the date itself. */
class FoodReminders(private val market: Market, private val settings: SettingsRepository, private val time: TimeSource) : ReminderSource {
    private fun moments(data: MarketData, settings: Settings): List<Instant> = data.stock.mapNotNull { it.expiresOn }.distinct()
        .flatMap { listOf(it.minusDays(SOON_DAYS), it) }.distinct().map { it.atTime(settings.reminderTime).atZone(time.zone()).toInstant() }

    override suspend fun between(from: Instant, to: Instant): List<Notice> {
        val saved = settings.current()
        if (!saved.isOn(FOOD_REMINDERS, default = true)) return emptyList()
        val data = market.read()
        if (moments(data, saved).none { it > from && it <= to }) return emptyList()
        val foods = data.useSoon(today(to)).map { data.product(it.productId).name }.distinct()
        if (foods.isEmpty()) return emptyList()
        val title = if (foods.size == 1) "Use ${foods.first()} soon" else "${foods.size} foods to use soon"
        val names = foods.take(4).joinToString(", ") + if (foods.size > 4) " and ${foods.size - 4} more" else ""
        return listOf(Notice(TAG, title, "Check the date: $names", "Food to use soon", Page("pantry")))
    }

    override suspend fun nextAfter(time: Instant): Instant? {
        val saved = settings.current()
        return if (saved.isOn(FOOD_REMINDERS, default = true)) moments(market.read(), saved).filter { it > time }.minOrNull() else null
    }

    override suspend fun stillTrue(tags: Set<String>): Set<String> = if (market.read().useSoon(today(time.now())).isEmpty()) emptySet() else tags

    private fun today(at: Instant): LocalDate = at.atZone(time.zone()).toLocalDate()
}
