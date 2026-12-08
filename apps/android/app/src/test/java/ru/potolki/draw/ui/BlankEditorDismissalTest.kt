package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test

class BlankEditorDismissalTest {
    @Test fun blankTapClosesAnyEditorButDoesNotInterruptSelection() {
        assertTrue(shouldDismissEditorOnBlank(panelOpen = true, selecting = false))
        assertFalse(shouldDismissEditorOnBlank(panelOpen = true, selecting = true))
        assertFalse(shouldDismissEditorOnBlank(panelOpen = false, selecting = false))
    }
}
