package ru.potolki.draw.ui

import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.document.Order

internal sealed interface CeilingDestination {
    data class Existing(val id: String) : CeilingDestination
    data class New(val title: String) : CeilingDestination
}

internal fun moveToCeiling(order: Order, destination: CeilingDestination, edited: DrawingDocument?): Order? {
    if (edited != null && order.ceilings.none { it.id == edited.id }) return null
    val updated = if (edited == null) order else order.save(edited)
    return when (destination) {
        is CeilingDestination.Existing -> {
            if (updated.ceilings.any { it.id == destination.id }) updated.select(destination.id) else null
        }
        is CeilingDestination.New -> updated.addCeiling(destination.title.trim().take(80))
    }
}
