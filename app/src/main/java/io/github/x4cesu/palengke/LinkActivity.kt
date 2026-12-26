package io.github.x4cesu.palengke

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import io.github.x4cesu.palengke.data.MAX_NAME
import io.github.x4cesu.palengke.data.MarketData
import io.github.x4cesu.palengke.data.Wanted
import io.github.x4cesu.palengke.domain.MAX_QUANTITY
import io.github.x4cesu.palengke.domain.amountText
import io.github.x4cesu.palengke.kit.*
import io.github.x4cesu.palengke.ui.chosenList
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private const val MAX_LINK_ITEMS = 500
private const val MAX_LINK_TEXT = 200_000
private val WANTED = ListSerializer(Wanted.serializer())

/** Null when the text is not a usable list. It comes from another app, so nothing is trusted. */
fun readWanted(text: String?): List<Wanted>? {
    if (text == null || text.length > MAX_LINK_TEXT) return null
    val items = try {
        Json.decodeFromString(WANTED, text)
    } catch (_: IllegalArgumentException) {
        return null
    }
    return items.takeIf { it.size in 1..MAX_LINK_ITEMS && it.all { item -> item.name.isNotBlank() && item.name.length <= MAX_NAME && item.quantity in 1..MAX_QUANTITY } }
}

/** One entry for each food in the pantry. */
fun MarketData.toWanted(): List<Wanted> = stock.take(MAX_LINK_ITEMS).map { Wanted(product(it.productId).name, it.quantity, it.unit, it.expires) }

/** Lets Ulam read the pantry or add missing ingredients. Nothing happens before the user agrees. */
class LinkActivity : ComponentActivity() {
    private val busy = AtomicBoolean(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(Activity.RESULT_CANCELED)
        val adding = intent.action == ADD_ITEMS
        val wanted = if (adding) readWanted(intent.getStringExtra(ITEMS)) else null
        // Known only when the other app waits for an answer.
        if (callingPackage != ULAM || (adding && wanted == null) || (!adding && intent.action != SHARE_PANTRY)) {
            finish()
            return
        }
        enableEdgeToEdge()
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle(null)
            val data by container.data.collectAsStateWithLifecycle()
            val saved = settings ?: return@setContent
            val market = data ?: return@setContent
            val dark = if (saved.theme == ThemeChoice.SYSTEM) isSystemInDarkTheme() else saved.theme == ThemeChoice.DARK
            AppTheme(dark) {
                Surface(Modifier.fillMaxSize(), color = colors.background, contentColor = colors.ink) {
                    Box(Modifier.statusBarsPadding()) {
                        val list = chosenList(market, saved)
                        when {
                            !saved.started || list == null -> Question("Palengke is not set up yet", "Open Palengke once, then try again from Ulam.", emptyList(), null) {}
                            wanted != null -> Question("Add to ${list.name}?", "Ulam is missing these ingredients.", wanted, "Add to list") {
                                container.market.addAll(list.id, wanted)
                                setResult(Activity.RESULT_OK)
                            }
                            market.stock.isEmpty() -> Question("Your pantry is empty", "There is nothing to share with Ulam yet.", emptyList(), null) {}
                            else -> {
                                val pantry = market.toWanted()
                                Question("Share your pantry with Ulam?", "Ulam gets a copy of this list, to find dishes you can cook.", pantry, "Share") {
                                    setResult(Activity.RESULT_OK, Intent().putExtra(ITEMS, Json.encodeToString(WANTED, pantry)))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Question(title: String, text: String, items: List<Wanted>, agree: String?, onAgree: suspend () -> Unit) = SubPage(title, ::finish) {
        Hint(text, Modifier.padding(vertical = 8.dp))
        items.forEach { FactRow(it.name, amountText(it.quantity, it.unit)) }
        if (agree != null) MainButton(agree, Modifier.fillMaxWidth().padding(top = 20.dp)) { answer(onAgree) }
        QuietButton(if (agree == null) "Close" else "Cancel", Modifier.fillMaxWidth().padding(top = 10.dp), onClick = ::finish)
    }

    private fun answer(work: suspend () -> Unit) {
        if (!busy.compareAndSet(false, true)) return
        lifecycleScope.launch {
            try {
                work()
                finish()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Palengke", "Could not answer Ulam", e)
                busy.set(false)
                Toast.makeText(this@LinkActivity, "Something went wrong. Please try again.", Toast.LENGTH_LONG).show()
            }
        }
    }

    companion object {
        const val SHARE_PANTRY = "io.github.x4cesu.palengke.SHARE_PANTRY"
        const val ADD_ITEMS = "io.github.x4cesu.palengke.ADD_ITEMS"
        const val ITEMS = "items"
        const val ULAM = "io.github.x4cesu.ulam"
    }
}
