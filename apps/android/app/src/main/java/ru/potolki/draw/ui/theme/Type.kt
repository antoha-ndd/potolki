package ru.potolki.draw.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import ru.potolki.draw.R

/**
 * Inter, bundled under the SIL Open Font License, plus a scale tuned for a measuring instrument:
 * numbers are large and tabular so a column of values lines up and a size can be read at arm's
 * length (spec §3.2).
 */
internal val InterFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)

/** Tabular figures: digits keep one width, so a table or a readout never shifts while typing. */
private const val TabularFigures = "tnum"

private fun style(
    size: Int,
    lineHeight: Int,
    weight: FontWeight,
    tracking: Double = 0.0,
) = TextStyle(
    fontFamily = InterFamily,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    fontWeight = weight,
    letterSpacing = tracking.sp,
    lineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.None,
    ),
)

/** The numeric styles the spec names; they have no slot in [Typography], so they travel beside it. */
internal object NumericText {
    val display = style(34, 40, FontWeight.SemiBold, -0.4).copy(fontFeatureSettings = TabularFigures)
    val large = style(28, 34, FontWeight.SemiBold, -0.4).copy(fontFeatureSettings = TabularFigures)
    val medium = style(15, 20, FontWeight.Medium).copy(fontFeatureSettings = TabularFigures)
    val small = style(13, 18, FontWeight.Medium).copy(fontFeatureSettings = TabularFigures)
}

internal val PotolkiTypography = Typography(
    // 22 / 28 — «Заказы», название заказа.
    headlineLarge = style(22, 28, FontWeight.SemiBold, -0.2),
    // 19 / 26 — заголовок листа, название группы.
    headlineSmall = style(19, 26, FontWeight.SemiBold),
    // 17 / 24 — название потолка, заголовок панели, кнопка крупного действия.
    titleLarge = style(17, 24, FontWeight.SemiBold),
    titleMedium = style(15, 22, FontWeight.SemiBold),
    titleSmall = style(14, 20, FontWeight.Medium),
    // 15 / 22 — основной текст, значение поля.
    bodyLarge = style(15, 22, FontWeight.Normal),
    bodyMedium = style(15, 22, FontWeight.Normal),
    bodySmall = style(13, 18, FontWeight.Normal),
    // 13 / 18 — подпись поля, заголовок колонки.
    labelLarge = style(13, 18, FontWeight.Medium),
    labelMedium = style(12, 16, FontWeight.Medium, 0.1),
    // 12 / 16 с разрядкой — заголовок раздела заглавными.
    labelSmall = style(11, 16, FontWeight.Medium, 0.6),
)
