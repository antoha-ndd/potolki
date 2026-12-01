package ru.potolki.draw.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * Only three radii are used (spec §3.3). Bigger ones are reserved for the bottom sheet, which is
 * the single raised surface in the app, so depth stays readable instead of decorative.
 */
internal val PotolkiShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

/** Spacing scale, so padding is a choice from a list rather than a guess. */
internal object Space {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
}

/** Sizes the spec fixes; every touch target starts at [touch]. */
internal object Sizes {
    val touch = 48.dp
    val railWidth = 64.dp
    val railButton = 56.dp
    val railIcon = 24.dp
    val toolBarHeight = 64.dp
    val rowHeight = 52.dp
    val dataRowHeight = 48.dp
    val tileHeight = 82.dp
    val sheetRadius = 20.dp
    val thumbnailWidth = 80.dp
    val thumbnailHeight = 64.dp
    val pillRadius = 12.dp
}

/** Minimum widths at normal text scale. Larger text keeps the single column longer. */
internal const val ORDER_TABLE_MIN_WIDTH_DP = 680
internal const val ORDER_DETAILS_MIN_WIDTH_DP = 700
