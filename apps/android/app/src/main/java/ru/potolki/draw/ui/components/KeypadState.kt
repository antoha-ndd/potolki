package ru.potolki.draw.ui.components

import java.math.BigDecimal

/**
 * The rules of the numeric keypad, kept out of the composable so they can be tested on the JVM.
 * Spec §5: a first digit replaces the shown value, later digits append, one separator only, and a
 * value is real only when it is finite and positive (and, for an angle, below a full turn).
 */
data class KeypadState(
    val text: String,
    /** True while the shown value came from the drawing and the first digit replaces it. */
    val fresh: Boolean,
) {

    companion object {
        /** How many significant characters a measurement may carry; a room is never 10 000 m. */
        const val MAX_DIGITS = 7

        private const val BACKSPACE = "\u232B"

        /** Seeds the keypad from the value already measured, if any. */
        fun of(existing: String?): KeypadState {
            val clean = existing?.replace(',', '.')?.trim().orEmpty()
            return if (clean.isEmpty()) KeypadState("", fresh = false) else KeypadState(clean, fresh = true)
        }

        fun empty(): KeypadState = KeypadState("", fresh = false)
    }

    /** Every key press goes through here: digits, `.`/`,`, backspace. Other keys are ignored. */
    fun press(key: String): KeypadState {
        if (key == BACKSPACE) {
            // On a field still holding the drawing's value backspace means «нет размера»; once the
            // surveyor typed, it deletes one character like any keypad.
            if (fresh) return KeypadState("", fresh = false)
            return KeypadState(text.dropLast(1), fresh = false)
        }
        if (key == "." || key == ",") {
            if (text.contains('.')) return this
            // A separator cannot open a number; «.» alone is not a length.
            if (text.isEmpty()) return this
            return copy(text = text + ".", fresh = false)
        }
        if (key.length != 1 || !key[0].isDigit()) return this
        val next = if (fresh) key else text + key
        if (next.count { it.isDigit() } > MAX_DIGITS) return this
        return KeypadState(next, fresh = false)
    }

    /** Writes a value chosen from a preset; presets always apply to the shown target. */
    fun preset(value: Double): KeypadState = KeypadState(format(value), fresh = false)

    /** Empties the field without falling back to the value it replaced. */
    fun clear(): KeypadState = KeypadState("", fresh = false)

    /**
     * The value the field stands for, or null while it is not yet a number: empty, a lone
     * separator, a trailing separator, zero or negative, or an angle of a full turn and beyond.
     */
    fun value(angular: Boolean = false): Double? {
        if (text.isEmpty()) return null
        if (text.last() == '.') return null
        val number = text.toDoubleOrNull() ?: return null
        if (!number.isFinite() || number <= 0.0) return null
        if (angular && number >= 360.0) return null
        return number
    }

    fun canAccept(angular: Boolean = false): Boolean = value(angular) != null

    private fun format(value: Double): String =
        BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
}
