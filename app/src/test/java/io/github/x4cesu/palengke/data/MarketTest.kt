package io.github.x4cesu.palengke.data

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.x4cesu.palengke.FakeSecrets
import io.github.x4cesu.palengke.domain.Aisle
import io.github.x4cesu.palengke.domain.Measure
import io.github.x4cesu.palengke.kit.AppException
import io.github.x4cesu.palengke.kit.Backups
import io.github.x4cesu.palengke.kit.PlainVault
import io.github.x4cesu.palengke.kit.SettingsRepository
import io.github.x4cesu.palengke.kit.TimeSource
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MarketTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val clock = object : TimeSource {
        var date: Instant = at("2026-12-26T08:00")
        override fun now() = date
        override fun zone(): ZoneId = ZoneId.of("Asia/Manila")
    }
    private val database = Room.inMemoryDatabaseBuilder(context, MarketDatabase::class.java).allowMainThreadQueries().build()
    private val settings by lazy { SettingsRepository(PreferenceDataStoreFactory.create { File(folder.root, "s.preferences_pb") }) }
    private val market by lazy { Market(database, PlainVault(File(folder.root, "files")), clock) }
    private val reminders by lazy { FoodReminders(market, settings, clock) }
    private var list = 0L

    @Before
    fun start() = runBlocking {
        market.ensureList()
        market.ensureList()
        list = market.read().lists.single().id
    }

    @After
    fun close() = database.close()

    private fun at(text: String): Instant = LocalDateTime.parse(text).atZone(ZoneId.of("Asia/Manila")).toInstant()
    private suspend fun add(name: String, quantity: Long, unit: Measure = Measure.KG, price: Long? = null) = market.saveItem(list, 0, name, quantity, unit, price, null)
    private suspend fun items() = market.read().itemsOf(list)

    private suspend fun refused(block: suspend () -> Unit): String {
        try {
            block()
        } catch (e: AppException) {
            return e.message.orEmpty()
        }
        fail("Should be refused")
        return ""
    }

    @Test
    fun `the same item in the same unit is merged, other units stay apart`() = runBlocking {
        add("kamatis", 1000, price = 8000)
        add("KAMATIS ", 500, price = 4000)
        add("Kamatis", 3000, Measure.PC)
        assertEquals(listOf(1500L to 12_000L, 3000L to null), items().map { it.quantity to it.price })
        assertEquals(listOf("Kamatis"), market.read().products.map { it.name })
        market.tick(items().first().id, true)
        add("Kamatis", 1000)
        assertEquals("A ticked item is already bought", 3, items().size)
        val ticked = items().single { it.ticked }
        market.saveItem(list, ticked.id, "Kamatis", 1500, Measure.KG, 13_000, null)
        assertEquals(13_000L, items().single { it.ticked }.price)
        // Back out of the basket it joins the other one, and the missing part gets the known price.
        market.tick(ticked.id, false)
        assertEquals(listOf(2500L to 21_667L, 3000L to null), items().map { it.quantity to it.price }.sortedBy { it.first })
    }

    @Test
    fun `finishing twice adds to the pantry once`() = runBlocking {
        add("Bigas", 5000, price = 26_000)
        add("Sabon", 1000, Measure.PC)
        add("Itlog", 1000, Measure.TRAY)
        items().filter { market.read().product(it.productId).name != "Itlog" }.forEach { market.tick(it.id, true); market.tick(it.id, true) }
        val choices = items().associate { it.id to Finish(market.read().product(it.productId).name == "Bigas", "2027-01-30") }
        market.finish(list, " Aling Nena ", choices)
        assertTrue(refused { market.finish(list, "Aling Nena", choices) }.contains("Nothing is ticked"))
        val data = market.read()
        assertEquals(listOf(5000L to "2027-01-30"), data.stock.map { it.quantity to it.expires })
        assertEquals(listOf("Aling Nena" to 26_000L), data.prices.map { it.store to it.amount })
        assertEquals(1, items().size)
    }

    @Test
    fun `undo takes back only its own change`() = runBlocking {
        add("Bigas", 5000)
        add("Itlog", 1000, Measure.TRAY)
        val undo = market.deleteItem(market.read().items.first().id)
        market.tick(items().single().id, true)
        undo.run()
        assertEquals(listOf(false, true), items().sortedBy { it.id }.map { it.ticked })
        market.tick(items().first { !it.ticked }.id, true)
        val before = market.read()
        market.finish(list, "", items().associate { it.id to Finish(true, null) }).run()
        assertEquals(before, market.read())
    }

    @Test
    fun `totals use the real price, then the newest comparable one`() = runBlocking {
        market.savePrice("Bigas", "SM", 6_000, 1000, Measure.KG, LocalDate.of(2026, 12, 1))
        market.savePrice("Bigas", "Aling Nena", 5_200, 1000, Measure.KG, LocalDate.of(2026, 12, 20))
        add("Bigas", 5000)
        add("Kamatis", 1000, price = 8_000)
        add("Bigas", 2000, Measure.SACK)
        market.tick(items().first { it.price != null }.id, true)
        val totals = market.read().totals(list)
        assertEquals(listOf(8_000L, 34_000L, 1L), listOf(totals.basket, totals.all, totals.withoutPrice.toLong()))
        assertEquals("Aling Nena", market.read().pricesOf(market.read().named("bigas")!!.id).first().store)
    }

    @Test
    fun `low food is found across grams and kilos, and even when it is gone`() = runBlocking {
        market.saveStock(0, "Bigas", 2000, Measure.KG, Aisle.DRY, null, 1000)
        assertTrue(market.read().runningLow().isEmpty())
        // Using another unit on a list must not change what the level means.
        add("Bigas", 500_000, Measure.G)
        assertEquals(Measure.KG, market.read().named("Bigas")!!.unit)
        val row = market.read().stock.single()
        market.saveStock(row.id, "Bigas", 900, Measure.KG, null, null, 1000)
        assertEquals("Bigas", market.read().runningLow().single().name)
        market.usedUp(market.read().stock.single())
        assertEquals("Bigas", market.read().runningLow().single().name)
        market.saveStock(0, "bigas", 5_000, Measure.KG, null, null, null)
        assertEquals("Adding food keeps the level", 1000L, market.read().named("Bigas")!!.low)
        val full = market.read().stock.single()
        market.saveStock(full.id, "Bigas", 5_000, Measure.KG, null, null, null, stopWatching = true)
        assertNull(market.read().named("Bigas")!!.low)
        market.saveStock(full.id, "Bigas", 900, Measure.KG, null, null, 1000)
        market.stopWatching(market.read().named("Bigas")!!)
        assertTrue(market.read().runningLow().isEmpty())
    }

    @Test
    fun `food reminders come two days before and on the day, together`() = runBlocking {
        market.saveStock(0, "Gatas", 1000, Measure.L, null, "2026-12-29", null)
        market.saveStock(0, "Itlog", 6000, Measure.PC, null, "2026-12-29", null)
        market.saveStock(0, "Bigas", 5000, Measure.KG, null, null, null)
        assertEquals(at("2026-12-27T09:00"), reminders.nextAfter(clock.now()))
        clock.date = at("2026-12-27T09:00")
        val notice = reminders.between(at("2026-12-26T08:00"), clock.now()).single()
        assertEquals("2 foods to use soon", notice.title)
        assertTrue(notice.text.contains("Gatas, Itlog"))
        assertEquals(at("2026-12-29T09:00"), reminders.nextAfter(clock.now()))
        market.read().useSoon(clock.today()).forEach { market.usedUp(it) }
        assertEquals(emptySet<String>(), reminders.stillTrue(setOf("food")))
        market.saveStock(0, "Gatas", 1000, Measure.L, null, "2026-12-29", null)
        settings.update { it.with(FOOD_REMINDERS, false) }
        assertNull(reminders.nextAfter(clock.now()))
    }

    @Test
    fun `lists can be deleted but never the last one`() = runBlocking {
        val party = market.saveList(ListRow(name = "Party", budget = 100_000))
        market.saveItem(party, 0, "Spaghetti", 1000, Measure.PACK, null, null)
        val undo = market.deleteList(market.read().lists.last())
        assertEquals(0, market.read().items.size)
        assertTrue(refused { market.deleteList(market.read().lists.single()) }.contains("only list"))
        undo.run()
        assertEquals("Party", market.read().lists.last().name)
        assertEquals(1, market.read().itemsOf(party).size)
        assertTrue(refused { market.saveList(ListRow(name = "  ")) }.contains("name"))
    }

    @Test
    fun `a backup without a password brings everything back`() = runBlocking {
        add("Bigas", 5000, price = 26_000)
        market.saveStock(0, "Gatas", 1000, Measure.L, Aisle.DAIRY, "2026-12-29", 500)
        market.savePrice("Bigas", "SM", 6_000, 1000, Measure.KG, clock.today())
        settings.update { it.copy(started = true) }
        val before = market.read()
        val backups = Backups(context, market, settings, clock, FakeSecrets())
        val file = backups.fileToShare(null).copyTo(File(folder.root, "saved"))
        market.deleteAll()
        market.ensureList()
        assertEquals(false, backups.pick(Uri.fromFile(file)))
        backups.restore(backups.openPicked(null))
        assertEquals(before, market.read())
        assertEquals(before, market.all.first())
    }

    @Test
    fun `impossible data is refused`() {
        val good = """"lists":[{"id":1,"name":"A"}],"products":[{"id":1,"name":"Bigas"}]"""
        fun check(text: String) = market.check(Json.parseToJsonElement("{$text}"), 1)
        check(good)
        listOf(
            """"lists":[]""",
            """"lists":[{"id":1,"name":"A"},{"id":1,"name":"B"}]""",
            """"lists":[{"id":1,"name":" "}]""",
            """"lists":[{"id":1,"name":"A","budget":-1}]""",
            """$good,"items":[{"id":1,"listId":9,"productId":1,"quantity":1,"unit":"KG"}]""",
            """$good,"items":[{"id":1,"listId":1,"productId":1,"quantity":0,"unit":"KG"}]""",
            """$good,"stock":[{"id":1,"productId":1,"quantity":1,"unit":"CUP"}]""",
        ).forEach { text -> assertThrows(text, IllegalArgumentException::class.java) { check(text) } }
        assertThrows(java.time.DateTimeException::class.java) { check("""$good,"stock":[{"id":1,"productId":1,"quantity":1,"unit":"KG","expires":"2026-02-31"}]""") }
    }
}
