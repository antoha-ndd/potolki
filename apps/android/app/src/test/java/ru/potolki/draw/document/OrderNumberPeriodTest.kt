package ru.potolki.draw.document

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class OrderNumberPeriodTest {
    private val lastDay = LocalDate.of(2026, 12, 31)
    private val firstDay = LocalDate.of(2027, 1, 1)

    @Test fun noDateComponentKeepsTheCounterAcrossYears() {
        val format = OrderNumberFormat(period = NumberPeriod.MONTH)
        assertEquals(NumberPeriod.CONTINUOUS, format.effectivePeriod)
        assertEquals(format.effectivePeriodKey(lastDay), format.effectivePeriodKey(firstDay))
    }

    @Test fun yearComponentStartsANewPeriodInJanuary() {
        val format = OrderNumberFormat(components = listOf(NumberComponent.TABLET, NumberComponent.YEAR, NumberComponent.SEQUENCE))
        assertEquals(NumberPeriod.YEAR, format.effectivePeriod)
        assertEquals("2026", format.effectivePeriodKey(lastDay))
        assertEquals("2027", format.effectivePeriodKey(firstDay))
        assertEquals(format.effectivePeriodKey(LocalDate.of(2026, 1, 1)), format.effectivePeriodKey(lastDay))
    }

    @Test fun monthComponentStartsANewPeriodEvenWhenYearIsAbsent() {
        val format = OrderNumberFormat(components = listOf(NumberComponent.TABLET, NumberComponent.MONTH, NumberComponent.SEQUENCE))
        assertEquals(NumberPeriod.MONTH, format.effectivePeriod)
        assertEquals("2026-12", format.effectivePeriodKey(lastDay))
        assertEquals("2027-01", format.effectivePeriodKey(firstDay))
        assertEquals("2026-11", format.effectivePeriodKey(LocalDate.of(2026, 11, 1)))
        assertEquals(NumberPeriod.MONTH, format.copy(components = format.components + NumberComponent.YEAR).effectivePeriod)
    }
}
