package ru.potolki.draw.ui.theme

internal enum class ThemeMode(val storageKey: String, val label: String) {
    System("system", "Как в системе"),
    Light("light", "Светлая"),
    Dark("dark", "Тёмная");

    fun isDark(systemDark: Boolean): Boolean = when (this) {
        System -> systemDark
        Light -> false
        Dark -> true
    }

    companion object {
        fun fromStorage(value: String?): ThemeMode = entries.firstOrNull { it.storageKey == value } ?: System
    }
}
