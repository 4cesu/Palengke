package io.github.x4cesu.palengke.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RulesTest {
    @Test
    fun `signs such as a half are read as amounts`() {
        assertEquals(Typed("Baboy", 500, Measure.KG), parseTyped("½ kg Baboy"))
        assertEquals(Typed("Baboy", 1_250, Measure.KG), parseTyped("baboy 1 ¼ kg"))
    }

    @Test
    fun `amounts are read as people write them`() {
        mapOf("2" to 2000L, "0.5" to 500L, "0,25" to 250L, "1/2" to 500L, "1 1/2" to 1500L, " 3 " to 3000L, "1,000" to 1_000_000L, "1/3" to 333L).forEach { (text, amount) -> assertEquals(text, amount, parseQuantity(text)) }
        listOf("", "0", "-1", "1/0", "abc", "1e9", "10001", "0.0001", "1/").forEach { assertNull(it, parseQuantity(it)) }
    }

    @Test
    fun `money keeps every centavo`() {
        assertEquals(123_450L, parseMoney("1,234.50"))
        assertEquals(10L, parseMoney("0.10"))
        listOf("", "-5", "1.234", "ten", "99999999", "85,50", "1,23").forEach { assertNull(it, parseMoney(it)) }
        assertEquals("₱1,234.50", moneyText(123_450, "₱"))
        assertEquals("₱80", moneyText(8_000, "₱"))
        assertEquals("1234.05", plainMoney(123_405))
    }

    @Test
    fun `amounts are written with fractions and plurals`() {
        assertEquals("½ kg", amountText(500, Measure.KG))
        assertEquals("1½ kg", amountText(1500, Measure.KG))
        assertEquals("1 tray", amountText(1000, Measure.TRAY))
        assertEquals("2 pcs", amountText(2000, Measure.PC))
        assertEquals("0.333 kg", amountText(333, Measure.KG))
    }

    @Test
    fun `prices are compared only between units that convert`() {
        // 250 g for 30 pesos is 120 per kilo.
        assertEquals(12_000L, pricePerUnit(3_000, 250_000, Measure.G))
        assertEquals(6_000L, costOf(12_000, 1_000, Measure.KG, 500_000, Measure.G))
        assertNull(costOf(12_000, 1_000, Measure.KG, 1_000, Measure.PC))
        assertNull(costOf(12_000, 1_000, Measure.L, 1_000, Measure.KG))
        assertEquals(MAX_MONEY, costOf(MAX_MONEY, 1_000, Measure.KG, MAX_QUANTITY, Measure.KG))
    }

    @Test
    fun `quick typing finds the amount and unit`() {
        assertEquals(Typed("Bangus", 2000, Measure.KG), parseTyped("2 kg bangus"))
        assertEquals(Typed("Bangus", 2000, Measure.KG), parseTyped("bangus 2 kilo"))
        assertEquals(Typed("Kamatis", 500, Measure.KG), parseTyped("1/2kg  kamatis"))
        assertEquals(Typed("Itlog", 3000, null), parseTyped("3 itlog"))
        assertEquals(Typed("Pancit canton", 6000, Measure.PACK), parseTyped("6 packs pancit canton"))
        assertEquals(Typed("Corned beef"), parseTyped("corned beef"))
        assertEquals(Typed("555 sardinas"), parseTyped("555 sardinas"))
        assertEquals(Typed("Asukal", 1_000_000, Measure.G), parseTyped("1,000 g asukal"))
        assertEquals(Typed("2 kg"), parseTyped("2 kg"))
        assertEquals(Typed(""), parseTyped("  "))
    }

    @Test
    fun `common items have no doubles`() = assertEquals(COMMON.size, COMMON.distinctBy { it.name.lowercase() }.size)
}
