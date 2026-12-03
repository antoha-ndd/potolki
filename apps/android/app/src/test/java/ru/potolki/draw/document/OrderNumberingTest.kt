package ru.potolki.draw.document

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OrderNumberingTest {
    @Test
    fun samePrefixAndSequenceAreDistinctAcrossTablets() {
        val first = OrderNumbering("123456ABCDEF", "МОНТАЖ", 42).newOrder()!!
        val second = OrderNumbering("ABCDEF123456", "МОНТАЖ", 42).newOrder()!!
        assertEquals("МОНТАЖ-123456ABCDEF-0042", first.numberLabel)
        assertNotEquals(first.numberLabel, second.numberLabel)

        val restored = ProjectJson.decode(ProjectJson.encode(Project(listOf(first, second))))
        assertEquals(listOf(first, second), restored.orders)
        assertEquals(listOf(first), OrderQuery(text = first.numberLabel).apply(restored.orders))
    }

    @Test
    fun changingSettingsNeverReusesAnIssuedSequence() {
        val numbering = OrderNumbering("123456ABCDEF", "ЮГ", 100)
        assertNull(numbering.configure("Север", "99"))
        assertNull(numbering.configure("С-1", "100"))
        assertNull(numbering.configure("Север", "2147483648"))
        assertEquals("СЕВЕР-123456ABCDEF-0105", numbering.configure(" север ", "105")?.newOrder()?.numberLabel)
        assertEquals("123456ABCDEF-0100", numbering.configure("", "100")?.newOrder()?.numberLabel)
        assertNull(numbering.copy(nextNumber = MAX_ORDER_NUMBER.toLong() + 1).newOrder())
    }

    @Test
    fun legacyImportKeepsExistingNumbersAndFillsOnlyMissingOnes() {
        val orders = listOf(Order(number = 7), Order(), Order(number = 10))
        val restored = ProjectJson.decode(ProjectJson.encode(Project(orders)))
        assertEquals(listOf(7, 1, 10), restored.orders.map { it.number })
    }
}
