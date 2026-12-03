package ru.potolki.draw.ui

import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.document.WallAttachmentChange
import ru.potolki.draw.document.withContourEdit
import ru.potolki.draw.geometry.objectWalls
import ru.potolki.draw.geometry.onWall
import ru.potolki.draw.geometry.onWholeWall
import ru.potolki.draw.geometry.resolveObjectWall
import ru.potolki.draw.geometry.wallPlacement
import ru.potolki.draw.geometry.withoutObjectWall

/** Removes one side and rotates the remaining chain so new vertices extend its end. */
internal fun openContourAt(document: DrawingDocument, contour: DrawingContour, side: Int): DrawingDocument {
    val count = contour.vertices.size
    require(contour.closed && count >= 3 && side in 0 until count)
    require(document.base?.id == contour.id)
    val start = (side + 1) % count
    fun newIndex(index: Int): Int = (index - start + count) % count

    val opened = contour.copy(
        vertices = List(count) { contour.vertices[(start + it) % count] },
        closed = false,
        measuredSides = contour.measuredSides.filterKeys { it in 0 until count && it != side }
            .mapKeys { newIndex(it.key) },
        measuredAngles = contour.measuredAngles.filterKeys { it in 0 until count && it != side && it != start }
            .mapKeys { newIndex(it.key) },
        diagonals = contour.diagonals.filter { it.from in 0 until count && it.to in 0 until count }
            .map { it.copy(from = newIndex(it.from), to = newIndex(it.to)) },
        curvedEdges = contour.curvedEdges.filter { it in 0 until count && it != side }.mapTo(mutableSetOf(), ::newIndex),
    )
    val mapped = document.withContourEdit("Разрыв контура", contour, opened, sameVertexOrder = false)
    val oldWalls = contour.objectWalls().associateBy { it.index }
    val newWalls = opened.objectWalls().associateBy { it.index }
    val objects = document.objects.map { obj ->
        val placement = obj.wallPlacement ?: return@map obj
        val originalWall = oldWalls[placement.wallIndex] ?: return@map obj.withoutObjectWall()
        val resolved = obj.resolveObjectWall(listOf(originalWall))
        val newWall = if (placement.wallIndex == side) null else newWalls[newIndex(placement.wallIndex)]
        if (newWall == null) resolved.withoutObjectWall()
        else if (obj.attributes["spanWall"] == "true") resolved.onWholeWall(newWall, newWall.offset(resolved.position))
        else resolved.onWall(newWall, newWall.along(resolved.position), newWall.offset(resolved.position), placement.angleDeg)
    }
    val marks = document.euroKraabMarks.mapNotNull { mark ->
        if (mark.contourId != contour.id || mark.from !in 0 until count || mark.to !in 0 until count) {
            mark
        } else if (setOf(mark.from, mark.to) == setOf(side, start)) {
            null
        } else {
            mark.copy(from = newIndex(mark.from), to = newIndex(mark.to))
        }
    }
    val changes = document.objects.zip(objects).mapNotNull { (before, after) ->
        if (before == after) null else WallAttachmentChange(before, after)
    }
    val history = mapped.formHistory.dropLast(1) + mapped.formHistory.last().copy(wallChanges = changes)
    return mapped.copy(objects = objects, euroKraabMarks = marks, formHistory = history)
}
