package ru.potolki.draw.ui.theme

import androidx.compose.ui.graphics.Color
import ru.potolki.draw.document.OrderStatus

/**
 * Status pills. A stage is shown as a tinted pill; the palette covers every stage because any one
 * of them can be the current one (spec §3.1).
 *
 * Each row is stage → (text, tint). The values are checked by `ThemeContrastTest`, so a tint can
 * never be picked that hides its own label.
 */
internal object OrderStatusColors {

    /** Text and tint in the light theme, keyed by stage. Empty and unknown stages use «Новый». */
    val light: Map<String, Pair<Long, Long>> = linkedMapOf(
        "Новый" to (0xFF3F4744 to 0xFFE4E8E5),
        "Консультация" to (0xFF3F4744 to 0xFFE4E8E5),
        "Замер" to (0xFF1B4E7A to 0xFFD8E7F5),
        "Расчёт" to (0xFF4A3573 to 0xFFE6DEF6),
        "Договор" to (0xFF00565F to 0xFFCFE7E9),
        "Монтаж" to (0xFF7A3E06 to 0xFFFAE3CB),
        "Завершён" to (0xFF1E5233 to 0xFFD8EDDD),
        "Отменён" to (0xFF8A1F1A to 0xFFF7DAD7),
    )

    /** Text and tint in the dark theme. Tints are containers, so text stays light on dark. */
    val dark: Map<String, Pair<Long, Long>> = linkedMapOf(
        "Новый" to (0xFFDDE3E0 to 0xFF2C3331),
        "Консультация" to (0xFFDDE3E0 to 0xFF2C3331),
        "Замер" to (0xFFCFE1F5 to 0xFF17324B),
        "Расчёт" to (0xFFE0D8F5 to 0xFF2E2649),
        "Договор" to (0xFFB8ECEF to 0xFF084850),
        "Монтаж" to (0xFFF6DCC0 to 0xFF452C10),
        "Завершён" to (0xFFCFEBD6 to 0xFF123621),
        "Отменён" to (0xFFF5CFCB to 0xFF4A130F),
    )

    /** Text and tint for a stage; an unknown or empty stage falls back to the neutral row. */
    fun colors(stage: String, dark: Boolean): Pair<Long, Long> {
        val table = if (dark) this.dark else light
        val key = if (stage.isBlank()) OrderStatus.unset else stage
        return table[key] ?: table.getValue("Новый")
    }

    /** Convenience for the pill composable. */
    fun textColor(stage: String, dark: Boolean): Color = Color(colors(stage, dark).first)

    fun tintColor(stage: String, dark: Boolean): Color = Color(colors(stage, dark).second)
}
