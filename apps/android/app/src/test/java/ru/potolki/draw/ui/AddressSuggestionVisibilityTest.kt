package ru.potolki.draw.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressSuggestionVisibilityTest {
    @Test fun suggestionsRequireFocusAndAnEdit() {
        assertFalse(shouldSuggestAddresses(focused = false, edited = true, value = "Калининград", token = "key"))
        assertFalse(shouldSuggestAddresses(focused = true, edited = false, value = "Калининград", token = "key"))
        assertTrue(shouldSuggestAddresses(focused = true, edited = true, value = "Калининград", token = "key"))
    }

    @Test fun suggestionsRequireAQueryAndToken() {
        assertFalse(shouldSuggestAddresses(focused = true, edited = true, value = "   ", token = "key"))
        assertFalse(shouldSuggestAddresses(focused = true, edited = true, value = "Ка", token = "key"))
        assertFalse(shouldSuggestAddresses(focused = true, edited = true, value = "Кал", token = ""))
    }
}
