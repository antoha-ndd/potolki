package ru.potolki.draw.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The numeric keypad is the most repeated gesture in the app, so its rules are pinned here rather
 * than left to the composable. Spec §5.
 */
class KeypadStateTest {

    @Test
    fun `a first digit replaces the existing value entirely`() {
        var state = KeypadState.of(existing = "300")
        state = state.press("4")
        assertEquals("4", state.text)
    }

    @Test
    fun `later digits append`() {
        var state = KeypadState.of(existing = "300")
        state = state.press("4").press("0").press("0")
        assertEquals("400", state.text)
    }

    @Test
    fun `an empty field starts in manual mode so nothing is overwritten`() {
        val state = KeypadState.of(existing = null).press("4").press("0")
        assertEquals("40", state.text)
    }

    @Test
    fun `backspace on a fresh field clears instead of deleting a digit`() {
        var state = KeypadState.of(existing = "300")
        state = state.press("\u232B")
        assertEquals("", state.text)
        state = state.press("7")
        assertEquals("7", state.text)
    }

    @Test
    fun `backspace then appends like a normal keypad`() {
        var state = KeypadState.of(existing = null).press("1").press("2").press("3")
        state = state.press("\u232B")
        assertEquals("12", state.text)
        state = state.press("5")
        assertEquals("125", state.text)
    }

    @Test
    fun `only one decimal separator is accepted`() {
        var state = KeypadState.of(existing = null)
        for (key in listOf("1", ".", "5", ".", "2")) state = state.press(key)
        assertEquals("1.52", state.text)
    }

    @Test
    fun `a separator cannot open the field`() {
        val state = KeypadState.of(existing = null).press(".")
        assertEquals("", state.text)
        assertNull(state.value())
    }

    @Test
    fun `a trailing separator does not count as a value`() {
        val state = KeypadState.of(existing = null).press("4").press(".")
        assertEquals("4.", state.text)
        assertNull("висящая точка не число", state.value())
    }

    @Test
    fun `a comma typed on a keyboard reads as a separator`() {
        val state = KeypadState.of(existing = null).press("3").press(",").press("5")
        assertEquals("3.5", state.text)
        assertEquals(3.5, state.value()!!, 0.0001)
    }

    @Test
    fun `the field stops at seven digits`() {
        var state = KeypadState.of(existing = null)
        for (key in "1234567890") state = state.press(key.toString())
        assertEquals("1234567", state.text)
    }

    @Test
    fun `zero is rejected as a length but accepted as an angle`() {
        val zero = KeypadState.of(existing = null).press("0")
        assertNull("ноль не длина", zero.value())
        assertNull("ноль не угол", zero.value(angular = true))
    }

    @Test
    fun `an angle must stay below a full turn`() {
        var state = KeypadState.of(existing = null)
        for (key in "360") state = state.press(key.toString())
        assertNull("360 — уже не угол", state.value(angular = true))
        assertTrue("360 — длина в порядке", state.value(angular = false) != null)
        for (key in "359") state = KeypadState.of(existing = null).press(key.toString()) as KeypadState
        assertTrue(state.value(angular = true) != null)
    }

    @Test
    fun `accept is only possible for a real value`() {
        assertFalse(KeypadState.of(existing = null).canAccept())
        assertFalse(KeypadState.of(existing = "-").canAccept())
        assertTrue(KeypadState.of(existing = null).press("4").press("0").press("0").canAccept())
    }

    @Test
    fun `an angle accepts presets that a length would reject`() {
        val preset = KeypadState.of(existing = null).preset(270.0)
        assertEquals("270", preset.text)
        assertEquals(270.0, preset.value(angular = true)!!, 0.0001)
    }

    @Test
    fun `a preset is written without a trailing zero`() {
        assertEquals("45", KeypadState.of(existing = null).preset(45.0).text)
        assertEquals("11.5", KeypadState.of(existing = null).preset(11.5).text)
    }

    @Test
    fun `a cleared value is distinguishable from an untouched one`() {
        val state = KeypadState.of(existing = "300").clear()
        assertEquals("", state.text)
        assertNull(state.value())
        // After a clear the keypad behaves like a fresh field, not like the value it replaced.
        assertEquals("9", state.press("9").text)
    }
}
