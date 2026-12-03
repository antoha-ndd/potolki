package ru.potolki.draw.ui.theme

import org.junit.Assert.*
import org.junit.Test

class ThemeModeTest {
    @Test
    fun storedThemeIsRestoredAndUnknownValuesUseSystem() {
        ThemeMode.entries.forEach { assertEquals(it, ThemeMode.fromStorage(it.storageKey)) }
        assertEquals(ThemeMode.System, ThemeMode.fromStorage(null))
        assertEquals(ThemeMode.System, ThemeMode.fromStorage("unknown"))
    }

    @Test
    fun selectedThemeOverridesSystemOnlyWhenExplicit() {
        assertFalse(ThemeMode.System.isDark(false))
        assertTrue(ThemeMode.System.isDark(true))
        assertFalse(ThemeMode.Light.isDark(true))
        assertTrue(ThemeMode.Dark.isDark(false))
    }
}
