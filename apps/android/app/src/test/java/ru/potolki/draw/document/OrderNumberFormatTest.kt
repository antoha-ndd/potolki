package ru.potolki.draw.document

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class OrderNumberFormatTest {
    private val date = LocalDate.of(2026, 11, 20)
    private val tablet = NumberComponent.TABLET
    private val year = NumberComponent.YEAR
    private val month = NumberComponent.MONTH
    private val sequence = NumberComponent.SEQUENCE

    @Test fun formatsUserExamples() {
        fun format(parts: List<NumberComponent>, separators: List<String>, width: Int = 1, yearWidth: Int = 4) =
            OrderNumberFormat("16", parts, separators, NumberPeriod.MONTH, width, yearWidth).format(date, 5)
        assertEquals("16/2026/11/5", format(listOf(tablet, year, month, sequence), listOf("/", "/", "/")))
        assertEquals("2026-11-16-0005", format(listOf(year, month, tablet, sequence), listOf("-", "-", "-"), 4))
        assertEquals("16-0005", format(listOf(tablet, sequence), listOf("-"), 4))
        assertEquals("16-5", format(listOf(tablet, sequence), listOf("-")))
        assertEquals("26-16/5", format(listOf(year, tablet, sequence), listOf("-", "/"), yearWidth = 2))
        assertEquals("16-11-5", format(listOf(tablet, month, sequence), listOf("-", "-")))
    }

    @Test fun validatesAndKeepsSeparateCalendarPeriods() {
        val format = OrderNumberFormat("16", listOf(tablet, year, month, sequence), listOf("/", "/", "/"), NumberPeriod.MONTH, 1, 4)
        assertTrue(format.isValid())
        assertFalse(format.copy(tabletCode = "").isValid())
        assertFalse(format.copy(components = listOf(year, sequence), separators = listOf("/")).isValid())
        assertFalse(format.copy(components = listOf(tablet, sequence, sequence), separators = listOf("/", "/")).isValid())
        assertEquals("2026-11", format.periodKey(date))
        assertEquals("2026-12", format.periodKey(date.plusMonths(1)))
        assertEquals("2026", format.copy(period = NumberPeriod.YEAR).periodKey(date))
        assertEquals("all", format.copy(period = NumberPeriod.CONTINUOUS).periodKey(date))
        assertFalse(format.copy(startingNumber = 0).isValid())
    }

    @Test fun savedNumberStaysTheSameWhenOrderDateChanges() {
        val order = Order(number = 5, numberDisplay = "16/2026/11/5", date = date.toString())
        val project = Project(listOf(order))
        val restored = ProjectJson.decode(ProjectJson.encode(project)).current
        assertEquals(order.numberLabel, restored.copy(date = "2027-01-01").numberLabel)
        assertEquals(listOf(restored), OrderQuery(text = "16/2026/11/5").apply(listOf(restored)))
    }
}
