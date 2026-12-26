package io.github.x4cesu.palengke.domain

import java.math.BigDecimal
import java.math.RoundingMode

/** Units with the same [kind] can be converted. Every other unit only matches itself. */
enum class Measure(val one: String, val many: String, private val group: String? = null, val factor: Long = 1) {
    PC("pc", "pcs"), KG("kg", "kg", "weight", 1000), G("g", "g", "weight"), L("L", "L", "volume", 1000), ML("ml", "ml", "volume"),
    PACK("pack", "packs"), BOTTLE("bottle", "bottles"), CAN("can", "cans"), TRAY("tray", "trays"), TALI("tali", "tali"), SACK("sack", "sacks");

    val kind: String get() = group ?: name

    /** Prices are shown per this unit, so 250 g and 1 kg can be compared. */
    val compareIn: Measure get() = when (this) { G -> KG; ML -> L; else -> this }

    /** A sensible first amount, in thousandths. */
    val usual: Long get() = if (this == G || this == ML) 500_000 else 1_000
}

enum class Aisle(val label: String) {
    PRODUCE("Vegetables and fruit"), MEAT("Meat and fish"), DAIRY("Eggs and dairy"), DRY("Rice and dry goods"),
    SAUCES("Sauces and cans"), BREAD("Bread and snacks"), DRINKS("Drinks"), HOME("Cleaning and home"), OTHER("Other"),
}

/** Quantities are whole thousandths and money is whole centavos, so nothing is lost to rounding. */
const val MAX_QUANTITY = 10_000_000L
const val MAX_MONEY = 1_000_000_000L

private val NUMBER = Regex("""\d{1,9}([.,]\d{1,3})?""")
private val FRACTION = Regex("""(?:(\d{1,4}) )?(\d{1,3})/(\d{1,3})""")
private val MONEY = Regex("""\d{1,9}(\.\d{1,2})?""")

/** 1,000 and 12,500.50, but not 0,250 or 85,50. */
private val THOUSANDS = Regex("""[1-9]\d{0,2}(,\d{3})+(\.\d+)?""")

private fun withoutThousands(text: String) = if (THOUSANDS.matches(text)) text.replace(",", "") else text

/** Reads 2, 0.5, 1/2 and 1 1/2. Null when it is not a usable amount. */
fun parseQuantity(text: String): Long? {
    val clean = withoutThousands(text.trim())
    val value = if (NUMBER.matches(clean)) {
        BigDecimal(clean.replace(',', '.'))
    } else {
        val (whole, top, bottom) = FRACTION.matchEntire(clean)?.destructured ?: return null
        if (bottom.toInt() == 0) return null
        BigDecimal(whole.ifEmpty { "0" }) + BigDecimal(top).divide(BigDecimal(bottom), 3, RoundingMode.HALF_UP)
    }
    return value.movePointRight(3).toLong().takeIf { it in 1..MAX_QUANTITY }
}

fun parseMoney(text: String): Long? {
    val clean = withoutThousands(text.trim())
    if (!MONEY.matches(clean)) return null
    return BigDecimal(clean).movePointRight(2).toLong().takeIf { it <= MAX_MONEY }
}

fun numberText(quantity: Long): String = BigDecimal(quantity).movePointLeft(3).stripTrailingZeros().toPlainString()

fun amountText(quantity: Long, unit: Measure): String {
    val part = when (quantity % 1000) { 250L -> "¼"; 500L -> "½"; 750L -> "¾"; else -> null }
    val number = if (part == null) numberText(quantity) else (quantity / 1000).takeIf { it > 0 }?.toString().orEmpty() + part
    return "$number ${if (quantity <= 1000) unit.one else unit.many}"
}

fun moneyText(centavos: Long, symbol: String): String =
    symbol + "%,d".format(java.util.Locale.US, centavos / 100) + if (centavos % 100 == 0L) "" else ".%02d".format(java.util.Locale.US, centavos % 100)

/** For a text field: no symbol and no commas. */
fun plainMoney(centavos: Long): String = moneyText(centavos, "").replace(",", "")

/** What [wanted] costs when [quantity] costs [amount]. Null when the units cannot be compared, such as kilo and piece. */
fun costOf(amount: Long, quantity: Long, unit: Measure, wanted: Long, wantedUnit: Measure): Long? {
    if (unit.kind != wantedUnit.kind) return null
    val top = BigDecimal(amount) * BigDecimal(wanted) * BigDecimal(wantedUnit.factor)
    return top.divide(BigDecimal(quantity) * BigDecimal(unit.factor), 0, RoundingMode.HALF_UP).min(BigDecimal(MAX_MONEY)).toLong()
}

fun pricePerUnit(amount: Long, quantity: Long, unit: Measure): Long = checkNotNull(costOf(amount, quantity, unit, 1000, unit.compareIn))

data class Typed(val name: String, val quantity: Long? = null, val unit: Measure? = null)

private val WORDS = Measure.entries.flatMap { listOf(it.one.lowercase() to it, it.many.lowercase() to it) }.toMap() + mapOf(
    "kilo" to Measure.KG, "kilos" to Measure.KG, "gram" to Measure.G, "grams" to Measure.G, "liter" to Measure.L, "liters" to Measure.L,
    "litre" to Measure.L, "litres" to Measure.L, "piece" to Measure.PC, "pieces" to Measure.PC, "bundle" to Measure.TALI, "bundles" to Measure.TALI,
)
private const val AMOUNT = """(\d+ \d+/\d+|\d+/\d+|\d+(?:[.,]\d+)?)"""
private val AMOUNT_FIRST = Regex("""$AMOUNT ?([a-zA-Z]+)?(?: (.+))?""")
private val AMOUNT_LAST = Regex("""(.+) $AMOUNT ?([a-zA-Z]+)""")

private val PARTS = listOf("\u00bd" to ".5", "\u00bc" to ".25", "\u00be" to ".75")

/** Understands "2 kg bangus", "3 itlog" and "bangus 2 kg". */
fun parseTyped(text: String): Typed {
    val clean = PARTS.fold(text) { line, (sign, part) -> line.replace(Regex("""(\d*) ?$sign""")) { it.groupValues[1].ifEmpty { "0" } + part + " " } }.trim().replace(Regex("\\s+"), " ")
    AMOUNT_FIRST.matchEntire(clean)?.let { match ->
        val (amount, word, rest) = match.destructured
        val unit = WORDS[word.lowercase()]
        val name = if (unit == null) "$word $rest".trim() else rest
        val quantity = parseQuantity(amount)
        // "555 sardinas" is a brand, not 555 pieces.
        val isAmount = unit != null || (quantity ?: 0) < 100_000
        if (name.isNotEmpty() && quantity != null && isAmount) return Typed(tidyName(name), quantity, unit)
    }
    AMOUNT_LAST.matchEntire(clean)?.let { match ->
        val (name, amount, word) = match.destructured
        val unit = WORDS[word.lowercase()]
        val quantity = parseQuantity(amount)
        if (unit != null && quantity != null) return Typed(tidyName(name), quantity, unit)
    }
    return Typed(tidyName(clean))
}

fun tidyName(name: String): String = name.trim().replaceFirstChar { it.uppercase() }

/** Common market items, so the first list needs little typing. */
class Common(val name: String, val aisle: Aisle, val unit: Measure)

fun commonAisle(name: String): Aisle? = COMMON.firstOrNull { it.name.equals(name, ignoreCase = true) }?.aisle

val COMMON: List<Common> = listOf(
    Aisle.PRODUCE to "Kamatis:KG,Sibuyas:KG,Bawang:KG,Luya:KG,Kangkong:TALI,Pechay:TALI,Sitaw:TALI,Talong:KG,Kalabasa:KG,Ampalaya:KG,Repolyo:KG,Patatas:KG,Carrots:KG,Sayote:KG,Malunggay:TALI,Calamansi:KG,Saging:KG,Mangga:KG",
    Aisle.MEAT to "Baboy:KG,Manok:KG,Baka:KG,Giniling:KG,Bangus:KG,Tilapia:KG,Galunggong:KG,Hipon:KG,Pusit:KG,Tuyo:PACK,Hotdog:PACK,Longganisa:PACK",
    Aisle.DAIRY to "Itlog:TRAY,Gatas:L,Keso:PACK,Mantikilya:PACK",
    Aisle.DRY to "Bigas:KG,Asukal:KG,Asin:PACK,Harina:KG,Monggo:KG,Pancit canton:PACK,Bihon:PACK,Spaghetti:PACK,Paminta:PACK",
    Aisle.SAUCES to "Toyo:BOTTLE,Suka:BOTTLE,Patis:BOTTLE,Mantika:L,Ketchup:BOTTLE,Oyster sauce:BOTTLE,Bagoong:BOTTLE,Sardinas:CAN,Corned beef:CAN,Tuna:CAN,Tomato sauce:PACK",
    Aisle.BREAD to "Tinapay:PACK,Pandesal:PC,Biskwit:PACK",
    Aisle.DRINKS to "Kape:PACK,Tubig:BOTTLE,Juice:PACK,Softdrinks:BOTTLE",
    Aisle.HOME to "Sabon:PC,Shampoo:BOTTLE,Toothpaste:PC,Dishwashing liquid:BOTTLE,Sabong panlaba:PACK,Tissue:PACK,Trash bags:PACK",
).flatMap { (aisle, names) -> names.split(',').map { Common(it.substringBefore(':'), aisle, Measure.valueOf(it.substringAfter(':'))) } }
