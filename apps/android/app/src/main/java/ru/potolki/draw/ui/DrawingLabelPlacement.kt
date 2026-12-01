package ru.potolki.draw.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size

internal fun drawingLabelBounds(center: Offset, size: Size): Rect {
    val halfWidth = size.width / 2f
    val halfHeight = size.height / 2f
    return Rect(center.x - halfWidth, center.y - halfHeight, center.x + halfWidth, center.y + halfHeight)
}

internal fun findDrawingLabelPosition(
    size: Size,
    viewport: Rect,
    candidates: List<Offset>,
    obstacles: List<Rect>,
): Offset? = candidates.firstOrNull { center ->
    val bounds = drawingLabelBounds(center, size)
    bounds.left >= viewport.left && bounds.right <= viewport.right &&
        bounds.top >= viewport.top && bounds.bottom <= viewport.bottom &&
        obstacles.none { it.overlaps(bounds) }
}
