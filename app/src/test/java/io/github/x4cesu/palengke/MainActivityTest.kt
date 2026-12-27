package io.github.x4cesu.palengke

import android.app.Activity
import android.content.Intent
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import io.github.x4cesu.palengke.domain.Measure
import io.github.x4cesu.palengke.kit.Page
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
abstract class ScreenTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    protected val market get() = rule.activity.container.market
    protected fun data() = runBlocking { market.read() }

    protected fun waitFor(text: String) = try {
        rule.waitUntilAtLeastOneExists(hasText(text, substring = true), 10_000)
    } catch (e: ComposeTimeoutException) {
        val shown = rule.onAllNodes(hasText("", substring = true)).fetchSemanticsNodes().map { node -> node.config.filter { it.key.name in setOf("Text", "EditableText") }.map { it.value } }
        throw AssertionError("\"$text\" is missing. Shown: $shown", e)
    }

    protected fun tap(text: String) {
        val button = (hasText(text) or hasContentDescription(text)) and hasClickAction()
        rule.waitUntilAtLeastOneExists(button, 10_000)
        rule.onAllNodes(button).onFirst().apply { runCatching { performScrollTo() } }.performClick()
    }

    protected fun type(label: String, text: String) {
        val field = hasSetTextAction() and hasText(label, substring = true)
        rule.waitUntilAtLeastOneExists(field, 10_000)
        rule.onAllNodes(field).onFirst().performScrollTo().performTextInput(text)
        rule.waitForIdle()
    }

    protected fun start() {
        tap("Start")
        waitFor("Nothing to buy yet")
    }
}

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 36], qualifiers = "w411dp-h891dp")
class PhoneTest : ScreenTest() {
    @Test
    fun `a notification does not throw away what is being typed`() {
        start()
        tap("More")
        tap("List")
        tap("Add item")
        val field = hasSetTextAction()
        rule.waitUntilAtLeastOneExists(field, 10_000)
        rule.onAllNodes(field).onFirst().performTextInput("Half typed")
        val link = shadowOf(MainActivity.pageIntent(rule.activity, Page("pantry"))).savedIntent
        rule.runOnUiThread { InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(rule.activity, link) }
        waitFor("Save or leave this page first.")
        waitFor("Half typed")
    }

    @Test
    fun `the AI suggests items, which are added only on request`() {
        start()
        val app = rule.activity.application as TestPalengkeApplication
        val answer = { text: String -> 200 to """{"choices":[{"message":{"content":"$text"}}]}""" }
        app.aiAnswers += 200 to """{"data":[{"id":"gemini-9-flash-lite"}]}"""
        app.aiAnswers += answer("OK")
        app.aiAnswers += answer("""{\"items\":[\"1 kg Baboy\",\"- 3 Itlog\",\"Kangkong\"]}""")
        tap("Ask AI for a list")
        tap("Add a key")
        tap("Add a key")
        type("API key", "abc")
        tap("Test and save")
        waitFor("Ready, asked first")
        tap("Back")
        type("What do you need?", "sinigang")
        tap("Ask")
        waitFor("suggestion")
        assertEquals(0, data().items.size)
        tap("Add 3 items")
        rule.waitUntil(10_000) { data().items.size == 3 }
        assertEquals(setOf(Triple("Baboy", 1_000L, "KG"), Triple("Itlog", 3_000L, "PC"), Triple("Kangkong", 1_000L, "TALI")), data().run { items.map { Triple(product(it.productId).name, it.quantity, it.unit.name) }.toSet() })
    }

    @Test
    fun `a whole shopping trip, from the list to the pantry`() {
        start()
        tap("Add item")
        type("Item, such as", "2 kg bangus")
        type("Price for all", "240")
        tap("Add and type another")
        rule.waitUntil(10_000) { data().items.size == 1 }
        // The form clears a moment after the item is stored.
        rule.waitUntil(10_000) { rule.onAllNodes(hasText("2 kg bangus") and hasSetTextAction()).fetchSemanticsNodes().isEmpty() }
        type("Item, such as", "sabon")
        rule.onAllNodes(hasText("Add item") and hasClickAction()).onFirst().performScrollTo().performClick()
        waitFor("1 item has no price yet")
        tap("Shopping mode")
        waitFor("The screen stays on")
        tap("Bangus")
        rule.waitUntil(10_000) { data().items.any { it.ticked } }
        tap("Done shopping")
        waitFor("Move to your pantry")
        tap("Save shopping")
        rule.waitUntil(10_000) { data().stock.isNotEmpty() }
        val data = data()
        assertEquals(listOf("Bangus" to 2000L), data.stock.map { data.product(it.productId).name to it.quantity })
        assertEquals(24_000L, data.prices.single().amount)
        tap("Pantry")
        waitFor("Meat and fish")
        tap("Prices")
        waitFor("Lowest ₱120 per kg")
        tap("More")
        waitFor("Currency sign")
    }

    @Test
    fun `a new list with a budget opens at once`() {
        start()
        tap("Your lists")
        tap("New list")
        type("Name, such as", "Party")
        type("Budget", "100")
        tap("Save list")
        waitFor("Nothing to buy yet")
        runBlocking { market.saveItem(data().lists.last().id, 0, "Spaghetti", 1000, Measure.PACK, 15_000, null) }
        waitFor("₱50 over your budget")
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w1000dp-h700dp")
class TabletTest : ScreenTest() {
    @Test
    fun `the pantry is shown beside the receipt`() {
        start()
        runBlocking { market.saveStock(0, "Bigas", 500, Measure.KG, null, null, 1000) }
        waitFor("Running low")
        tap("Add to list")
        waitFor("On your list")
        waitFor("In basket")
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LinkTest {
    private val app = ApplicationProvider.getApplicationContext<PalengkeApplication>()

    private fun open(action: String, caller: String?, items: String? = null) =
        Robolectric.buildActivity(LinkActivity::class.java, Intent(action).putExtra(LinkActivity.ITEMS, items)).also { shadowOf(it.get()).setCallingPackage(caller) }.create().get()

    @Test
    fun `only Ulam may ask, and nothing is shared without a yes`() {
        assertTrue(open(LinkActivity.SHARE_PANTRY, null).isFinishing)
        assertTrue(open(LinkActivity.SHARE_PANTRY, "com.example.other").isFinishing)
        assertTrue(open("other", LinkActivity.ULAM).isFinishing)
        assertTrue(open(LinkActivity.ADD_ITEMS, LinkActivity.ULAM, "[]").isFinishing)
        val asked = open(LinkActivity.SHARE_PANTRY, LinkActivity.ULAM)
        assertTrue(!asked.isFinishing)
        assertEquals(Activity.RESULT_CANCELED, shadowOf(asked).resultCode)
        assertNull(shadowOf(asked).resultIntent)
    }

    @Test
    fun `items from another app are checked`() {
        assertEquals("Toyo", readWanted("""[{"name":"Toyo","quantity":1000,"unit":"BOTTLE"}]""")!!.single().name)
        listOf(null, "", "{}", "[]", """[{"name":" ","quantity":1,"unit":"KG"}]""", """[{"name":"A","quantity":0,"unit":"KG"}]""", """[{"name":"A","quantity":1,"unit":"CUP"}]""")
            .forEach { assertNull(readWanted(it)) }
        assertTrue(runBlocking { app.container.market.read() }.items.isEmpty())
    }
}
