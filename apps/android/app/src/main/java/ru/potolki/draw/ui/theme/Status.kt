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
        "Новый" to (0xFF4E5B71 to 0xFFE6EAF1),
        "Консультация" to (0xFF4E5B71 to 0xFFE6EAF1),
        "Замер" to (0xFF2C3954 to 0xFFDDE5F2),
        "Расчёт" to (0xFF5E4F71 to 0xFFEAE4F0),
        "Договор" to (0xFF3F5B6D to 0xFFE0E9EE),
        "Монтаж" to (0xFF705736 to 0xFFEFE7D9),
        "Завершён" to (0xFF3B6459 to 0xFFE0EBE6),
        "Отменён" to (0xFF733442 to 0xFFF2E2E6),
    )

    /** Text and tint in the dark theme. Tints are containers, so text stays light on dark. */
    val dark: Map<String, Pair<Long, Long>> = linkedMapOf(
        "Новый" to (0xFFC4CFE1 to 0xFF2C3647),
        "Консультация" to (0xFFC4CFE1 to 0xFF2C3647),
        "Замер" to (0xFFDFE8F9 to 0xFF354664),
        "Расчёт" to (0xFFDBCAE8 to 0xFF3C3248),
        "Договор" to (0xFFC2D7E2 to 0xFF2D404D),
        "Монтаж" to (0xFFE3CCA7 to 0xFF423725),
        "Завершён" to (0xFFBFE0D1 to 0xFF293C39),
        "Отменён" to (0xFFF2CDD5 to 0xFF422D3A),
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
