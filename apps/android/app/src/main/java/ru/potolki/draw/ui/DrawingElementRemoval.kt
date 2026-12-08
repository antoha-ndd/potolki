package ru.potolki.draw.ui

import kotlin.math.abs
import ru.potolki.draw.document.ContourChange
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.document.removeLastContourEdit
import ru.potolki.draw.document.withContourEdit
import ru.potolki.draw.geometry.DrawingEdits
import ru.potolki.draw.geometry.Vec2
import ru.potolki.draw.geometry.carryCurveSegments

internal data class VertexRemoval(val retained: List<Int>, val joinedSide: Int?)

internal fun vertexRemoval(contour: DrawingContour, index: Int): VertexRemoval {
    val vertices = contour.constructionVertexNames.keys.toList()
    val selected = vertices.indexOf(index)
    require(selected >= 0) { "Выберите вершину" }
    val previous = vertices.getOrNull(selected - 1) ?: vertices.last().takeIf { contour.closed }
    val next = vertices.getOrNull(selected + 1) ?: vertices.first().takeIf { contour.closed }
    val retained = when {
        previous == next -> listOfNotNull(previous?.takeIf { it != index })
        previous == null -> (requireNotNull(next)..contour.vertices.lastIndex).toList()
        next == null -> (0..previous).toList()
        previous < next -> (0..previous).toList() + (next..contour.vertices.lastIndex)
        else -> (next..previous).toList()
    }
    val joinedSide = previous?.takeIf { next != null && previous != next }?.let(retained::indexOf)
    return VertexRemoval(retained, joinedSide)
}

internal fun removeDrawingVertex(
    document: DrawingDocument, contour: DrawingContour, index: Int, title: String = "Удаление вершины",
): DrawingDocument {
    val retained = vertexRemoval(contour, index).retained
    val closed = contour.closed && retained.size >= 3
    val edgeCount = if (closed) retained.size else retained.lastIndex
    val curves = (0 until edgeCount).filterTo(mutableSetOf()) { i ->
        val from = retained[i]
        val to = retained[(i + 1) % retained.size]
        from in contour.curvedEdges && to == (from + 1) % contour.vertices.size
    }
    val result = updateDrawingOutline(document, contour, retained.map(contour.vertices::get), closed, title,
        retainedCurves = curves)
    if (closed) {
        require((result.base!!.signedAreaCm2 > 0) == (contour.signedAreaCm2 > 0)) {
            "Удаление вершины меняет направление обхода контура"
        }
    }
    return result
}

internal fun removeDrawingSegment(document: DrawingDocument, contour: DrawingContour, index: Int): DrawingDocument {
    if (contour.closed) return joinClosedContourSide(document, contour, index)
    require(index in 0 until contour.vertices.lastIndex) { "Выберите отрезок" }
    val first = contour.vertices.take(index + 1)
    val second = contour.vertices.drop(index + 1)
    val (main, other) = if (first.size < 2 && second.size >= 2) second to first else first to second
    val updated = updateDrawingOutline(document, contour, main, false, "Удаление отрезка")
    if (other.size < 2) return updated
    val fragment = DrawingContour(name = "Отрезки контура")
    val remaining = survivingContour(contour, other, false).copy(id = fragment.id, name = fragment.name)
    return updated.copy(contours = updated.contours + remaining)
}

private fun joinClosedContourSide(document: DrawingDocument, contour: DrawingContour, index: Int): DrawingDocument {
    val points = contour.vertices
    require(index in points.indices && index !in contour.curvedEdges) { "Выберите прямую сторону контура" }
    require(points.size > 3) { "В замкнутом контуре должно остаться не менее трёх вершин" }
    val previous = (index + points.lastIndex) % points.size
    val next = (index + 1) % points.size
    val end = (next + 1) % points.size
    val previousIsArc = previous in contour.curvedEdges
    val nextIsArc = next in contour.curvedEdges
    require(!previousIsArc || !nextIsArc) { "С обеих сторон примыкают дуги. Сначала измените одну из форм" }

    val startPoint = points[index]
    val endPoint = points[next]
    val joins = when {
        previousIsArc -> listOf(startPoint)
        nextIsArc -> listOf(endPoint)
        else -> listOfNotNull(
            intersectNeighbouringSides(points[previous], startPoint, endPoint, points[end]),
            (startPoint + endPoint) * 0.5,
        ).distinct()
    }
    val retained = if (next == 0) 0 else index
    val removed = if (next == 0) index else next
    val before = contour.copy(
        measuredSides = contour.measuredSides - setOf(previous, index, next),
        measuredAngles = contour.measuredAngles - setOf(previous, index, next, end),
    )
    var error: IllegalArgumentException? = null
    for (join in joins) {
        val outline = points.mapIndexedNotNull { i, point ->
            when (i) {
                removed -> null
                retained -> join
                else -> point
            }
        }
        try {
            val result = updateDrawingOutline(document, before, outline, true, "Удаление отрезка")
            require((result.base!!.signedAreaCm2 > 0) == (contour.signedAreaCm2 > 0)) {
                "Соединение меняет направление обхода контура"
            }
            return result
        } catch (e: IllegalArgumentException) {
            error = e
        }
    }
    throw error ?: IllegalArgumentException("Не удалось соединить соседние стороны")
}

private fun intersectNeighbouringSides(before: Vec2, start: Vec2, end: Vec2, after: Vec2): Vec2? {
    val incoming = (start - before).normalized()
    val outgoing = (after - end).normalized()
    val cross = incoming.cross(outgoing)
    if (abs(cross) <= Vec2.EPS) return null
    val join = start + incoming * ((end - start).cross(outgoing) / cross)
    return join.takeIf { incoming.dot(it - before) > Vec2.EPS && outgoing.dot(after - it) > Vec2.EPS }
}

internal fun removeDrawingForm(
    document: DrawingDocument, contour: DrawingContour, change: ContourChange,
): DrawingDocument {
    require(change in document.formHistory) { "Форма больше не найдена на чертеже" }
    if (change == document.formHistory.last() && document.base == change.after) {
        val restored = document.removeLastContourEdit(change)
        drawingMeasurements(restored.base, restored.contours).contour?.takeIf { it.closed }?.let {
            DrawingEdits.validateCutouts(it.vertices, restored.contours.filter { hole -> hole.isCutout }.map { hole -> hole.vertices })
        }
        return restored
    }

    val before = drawingMeasurements(change.before, emptyList()).contour ?: change.before
    val after = change.after
    require(before.closed && after.closed && contour.closed) { "Сначала замкните контур" }
    val span = editedSpan(before.vertices, after.vertices)
    require(span != null) { "Эту форму можно убрать после удаления связанных с ней правок" }
    val (original, edited) = span
    val removedCorner = edited.size == 2
    val footprint = if (removedCorner) edited else edited.drop(1).dropLast(1)
    val length = edited.zipWithNext().sumOf { (a, b) -> a.dist(b) }
    val tolerance = (length * 0.15).coerceIn(0.01, 8.0)
    val points = contour.vertices
    val start = points.indices.mapNotNull { i ->
        if (footprint.size >= points.size) return@mapNotNull null
        val distance = footprint.indices.maxOf { j -> points[(i + j) % points.size].dist(footprint[j]) }
        if (distance <= tolerance) i to distance else null
    }.minByOrNull { it.second }?.first
    require(start != null) { "Форма пересекается с более поздней правкой. Сначала уберите эту правку" }
    val replacement = original.drop(1).dropLast(1)
    val result = if (removedCorner) {
        points.take(start + 1) + replacement + points.drop(start + 1)
    } else if (start + footprint.size <= points.size) {
        points.take(start) + replacement + points.drop(start + footprint.size)
    } else {
        replacement + points.subList((start + footprint.size) % points.size, start)
    }
    val originalCurves = carryCurveSegments(before.vertices, before.curvedEdges, result)
    val updated = updateDrawingOutline(document, contour, result, true, "Удаление формы", originalCurves)
    return updated.copy(formHistory = updated.formHistory.filterNot { it == change })
}

private fun editedSpan(before: List<Vec2>, after: List<Vec2>): Pair<List<Vec2>, List<Vec2>>? {
    var unchanged = 1
    var oldStart = 0
    var newStart = 0
    for (a in before.indices) for (b in after.indices) {
        if (before[a].dist(after[b]) > 0.01) continue
        var matches = 1
        while (matches < minOf(before.size, after.size) &&
            before[(a + matches) % before.size].dist(after[(b + matches) % after.size]) <= 0.01
        ) matches++
        if (matches > unchanged) {
            unchanged = matches
            oldStart = a
            newStart = b
        }
    }
    if (unchanged < 2 || unchanged == before.size && unchanged == after.size) return null
    fun List<Vec2>.around(start: Int) = List(size - unchanged + 2) {
        this[(start + unchanged - 1 + it) % size]
    }
    return before.around(oldStart) to after.around(newStart)
}

private fun updateDrawingOutline(
    document: DrawingDocument, before: DrawingContour, points: List<Vec2>, closed: Boolean,
    title: String, restoredCurves: Set<Int> = emptySet(), retainedCurves: Set<Int>? = null,
): DrawingDocument {
    if (closed) DrawingEdits.validateCutouts(points, document.contours.filter { it.isCutout }.map { it.vertices })
    val contour = survivingContour(before, points, closed, retainedCurves)
    val after = contour.copy(curvedEdges = contour.curvedEdges + restoredCurves)
    val updated = document.withContourEdit(title, before, after, sameVertexOrder = false)
    val marks = updated.euroKraabMarks.mapNotNull { mark ->
        if (mark.contourId != before.id) return@mapNotNull mark
        val from = before.vertices.getOrNull(mark.from)?.let(points::indexOf) ?: -1
        val to = before.vertices.getOrNull(mark.to)?.let(points::indexOf) ?: -1
        val hasWall = from >= 0 && to >= 0 && to == (from + 1) % points.size &&
            (closed || from < points.lastIndex) && from !in after.curvedEdges
        if (hasWall) mark.copy(from = from, to = to) else null
    }
    return updated.copy(euroKraabMarks = marks)
}

private fun survivingContour(
    before: DrawingContour, points: List<Vec2>, closed: Boolean, retainedCurves: Set<Int>? = null,
): DrawingContour {
    val old = before.vertices
    val source = points.map(old::indexOf)
    val edgeCount = if (closed) points.size else (points.size - 1).coerceAtLeast(0)
    val sides = (0 until edgeCount).mapNotNull { i ->
        val a = source[i]
        val b = source[(i + 1) % points.size]
        val distance = before.measuredSides[a]
        if (a >= 0 && (before.closed || a < old.lastIndex) && b == (a + 1) % old.size && distance != null) i to distance
        else null
    }.toMap()
    val curves = retainedCurves ?: carryCurveSegments(old, before.curvedEdges, points).filterTo(mutableSetOf()) { it < edgeCount }
    val angles = points.indices.mapNotNull { i ->
        if (!closed && (i == 0 || i == points.lastIndex)) return@mapNotNull null
        val at = source[i]
        val value = before.measuredAngles[at] ?: return@mapNotNull null
        if (i in curves || (i + points.lastIndex) % points.size in curves ||
            source[(i + points.lastIndex) % points.size] != (at + old.lastIndex) % old.size ||
            source[(i + 1) % points.size] != (at + 1) % old.size
        ) null else i to value
    }.toMap()
    val diagonals = before.diagonals.mapNotNull { diagonal ->
        val a = source.indexOf(diagonal.from)
        val b = source.indexOf(diagonal.to)
        val distance = kotlin.math.abs(a - b)
        if (a >= 0 && b >= 0 && distance > 1 && (!closed || distance < points.lastIndex))
            diagonal.copy(from = a, to = b)
        else null
    }
    return before.copy(vertices = points, closed = closed, fixedGeometry = closed && before.fixedGeometry,
        measuredSides = sides, measuredAngles = angles, diagonals = diagonals, curvedEdges = curves,
        unconfirmedSides = sides.keys.filterTo(mutableSetOf()) { source[it] in before.unconfirmedSides },
        unconfirmedAngles = angles.keys.filterTo(mutableSetOf()) { source[it] in before.unconfirmedAngles })
}

internal fun drawingDiagonalTarget(contour: DrawingContour, first: Int, second: Int): MeasureSelection? {
    if (!contour.closed || !contour.isConstructionVertex(first) || !contour.isConstructionVertex(second)) return null
    return diagonalSelection(contour.vertices.size, first, second)
}

internal fun drawingVertexEditorIndex(contour: DrawingContour?, vertex: Int?, measurement: MeasureSelection?): Int? {
    val selected = if (measurement == null) vertex else measurement.takeIf { it.mode == MeasureMode.Angle }?.index
    return selected?.takeIf { contour?.isConstructionVertex(it) == true }
}

internal fun drawingDiagonalStart(contour: DrawingContour?, vertex: Int?, blocked: Boolean): Int? {
    if (blocked || contour == null || vertex == null) return null
    return vertex.takeIf { contour.constructionVertexNames.keys.any { drawingDiagonalTarget(contour, vertex, it) != null } }
}
