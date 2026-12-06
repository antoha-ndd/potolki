package ru.potolki.draw.ui

import ru.potolki.draw.document.DrawingContour

internal fun DrawingContour.canMoveVertex(index: Int): Boolean =
    index in vertices.indices && measuredSides.isEmpty() && index !in measuredAngles &&
        diagonals.none { it.from == index || it.to == index }
