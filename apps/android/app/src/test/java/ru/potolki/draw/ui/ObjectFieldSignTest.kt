package ru.potolki.draw.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ObjectFieldSignTest {
    @Test fun changesSignWithoutRoundingOrCompletingTheEntry() {
        assertEquals("-12,50", toggleObjectFieldSign("12,50"))
        assertEquals("12,50", toggleObjectFieldSign("-12,50"))
        assertEquals("-0.", toggleObjectFieldSign("0."))
        assertEquals("-5", toggleObjectFieldSign("+5"))
    }

    @Test fun canStartAndCancelANegativeEntry() {
        assertEquals("-", toggleObjectFieldSign(""))
        assertEquals("", toggleObjectFieldSign("-"))
    }
}
