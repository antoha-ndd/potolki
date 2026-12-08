package ru.potolki.draw.ui

import ru.potolki.draw.document.*
import ru.potolki.draw.geometry.Vec2
import ru.potolki.draw.geometry.DrawingForms
import ru.potolki.draw.geometry.DrawingEdits
import kotlin.math.atan2
import kotlin.math.tan
import kotlin.math.abs

internal fun existingContourEditor(history: DrawingHistory, base: DrawingContour, contour: DrawingContour,
    ready: Boolean, sources: List<DrawingDocument>): Pair<FormEditing, FormInput>? {
    val kind = when (contour.name) {
        FormKind.Circle.title -> FormKind.Circle
        FormKind.Ellipse.title -> FormKind.Ellipse
        FormKind.RectHole.title -> FormKind.RectHole
        "Доп. форма" -> FormKind.Rectangle
        else -> return null
    }
    if (contour.vertices.isEmpty()) return null
    val left = contour.vertices.minOf { it.x }
    val right = contour.vertices.maxOf { it.x }
    val bottom = contour.vertices.minOf { it.y }
    val top = contour.vertices.maxOf { it.y }
    val working = history.document.copy(contours = history.document.contours.filterNot { it.id == contour.id })
    val edit = FormEditing(history, base, ready, sources, working, contour.id)
    val input = edit.withReferenceWalls(edit.initial(kind).copy(first = (right - left).fieldText(), second = (top - bottom).fieldText(),
        x = ((left + right) / 2).fieldText(), y = ((bottom + top) / 2).fieldText()), contour.positioningWalls)
    return edit to input
}

internal fun existingLevelEditor(history: DrawingHistory, base: DrawingContour, level: DrawingLevel,
    ready: Boolean, sources: List<DrawingDocument>): Pair<FormEditing, FormInput>? {
    val start = base.vertices.indexOfFirst { it.dist(level.start) < 0.01 }
    val end = base.vertices.indexOfFirst { it.dist(level.end) < 0.01 }
    if (start !in base.constructionVertexNames || end !in base.constructionVertexNames || start == end) return null
    val working = history.document.copy(levels = history.document.levels.filterNot { it.id == level.id })
    val edit = FormEditing(history, base, ready, sources, working, level.id)
    return edit to edit.initial(FormKind.Level).copy(index = start, end = end, first = level.heightCm.fieldText())
}

internal fun existingKraabEditor(history: DrawingHistory, base: DrawingContour, mark: EuroKraabMark,
    ready: Boolean, sources: List<DrawingDocument>): Pair<FormEditing, FormInput>? {
    if (mark.contourId != base.id || mark.from !in base.vertices.indices ||
        mark.to != (mark.from + 1) % base.vertices.size || mark.from in base.curvedEdges) return null
    val working = history.document.copy(euroKraabMarks = history.document.euroKraabMarks.filterNot { it.id == mark.id })
    val edit = FormEditing(history, base, ready, sources, working, mark.id)
    return edit to edit.initial(FormKind.Kraab).copy(index = mark.from, first = mark.compensationCm.fieldText())
}

internal fun existingRoundingEditor(history: DrawingHistory, ready: Boolean, sources: List<DrawingDocument>,
    point: Vec2, tolerance: Double, visibleVertices: List<Vec2> = history.document.base?.vertices.orEmpty(),
): Pair<FormEditing, FormInput>? = existingContourLineEditor(
    history, ready, sources, point, tolerance, visibleVertices, includeHistory = false,
)?.takeIf { it.second.kind in cornerForms }

private val cornerForms = setOf(FormKind.Round, FormKind.Chamfer, FormKind.Notch, FormKind.Extension, FormKind.AntiLens)
private val contourLineForms = cornerForms + setOf(FormKind.Arc, FormKind.Point, FormKind.Shift, FormKind.Remove)

private data class ContourLineShape(val index: Int, val indices: List<Int>, val first: Double, val second: Double = 0.0)

private fun cornerShape(kind: FormKind, before: DrawingContour, after: DrawingContour): ContourLineShape? {
    val old = before.vertices
    val current = after.vertices
    val added = current.size - old.size
    if (added <= 0) return null
    for (index in before.constructionVertexNames.keys) {
        if (index + added >= current.size) continue
        val vertex = old[index]
        val previous = (old[(index + old.lastIndex) % old.size] - vertex).normalized()
        val next = (old[(index + 1) % old.size] - vertex).normalized()
        val tangent = (current[index] - vertex).dot(previous)
        val angle = atan2(abs(previous.cross(next)), previous.dot(next))
        val first = if (kind == FormKind.Round) tangent * tan(angle / 2) else tangent
        val replacement = current.subList(index, index + added + 1)
        val second = if (kind == FormKind.AntiLens) abs(arcSagitta(replacement))
            else (replacement.last() - vertex).dot(next)
        if (!first.isFinite() || first <= 0 || !second.isFinite() || second <= 0) continue
        val generated = runCatching {
            when (kind) {
                FormKind.Round -> DrawingForms.editCorner(old, index, DrawingForms.CornerOperation.ROUND, first)
                FormKind.Chamfer -> DrawingForms.editCorner(old, index, DrawingForms.CornerOperation.CHAMFER, first, second)
                FormKind.Notch -> DrawingForms.editCorner(old, index, DrawingForms.CornerOperation.NOTCH, first, second)
                FormKind.Extension -> DrawingForms.editCorner(old, index, DrawingForms.CornerOperation.EXTENSION, first, second)
                FormKind.AntiLens -> DrawingForms.antiLens(old, index, first, second)
                else -> error("Ожидалась угловая форма")
            }
        }.getOrNull() ?: continue
        if (generated.matchesOutline(current)) return ContourLineShape(index, (index..index + added).toList(), first, second)
    }
    return null
}

internal fun existingContourLineEditor(
    history: DrawingHistory, ready: Boolean, sources: List<DrawingDocument>,
    point: Vec2, tolerance: Double, visibleVertices: List<Vec2> = history.document.base?.vertices.orEmpty(),
    includeHistory: Boolean = true,
): Pair<FormEditing, FormInput>? {
    val document = history.document
    val base = document.base ?: return null
    if (!base.closed) return null
    val visible = visibleVertices.takeIf { it.size == base.vertices.size } ?: base.vertices
    val changes = document.formHistory.asReversed().let { if (includeHistory) it else it.take(1) }
    for (change in changes) {
        val latest = change == document.formHistory.last() && base.matchesRecordedShape(change.after)
        if (!latest && !includeHistory) continue
        val kind = contourLineForms.firstOrNull { it.title == change.name } ?: continue
        val before = drawingMeasurements(change.before, emptyList()).contour ?: continue
        val shape = if (kind in cornerForms) cornerShape(kind, before, change.after) else wallShape(kind, before, change.after)
        if (shape == null) continue
        val indices = if (latest) shape.indices else matchShapePath(shape.indices.map(change.after.vertices::get), base.vertices)
        if (indices == null || formHitDistance(point, indices.map(visible::get), false) > tolerance) continue
        val working = runCatching {
            if (latest) document.removeLastContourEdit(change)
            else removeDrawingForm(document, base, change).let { it.copy(formHistory = it.formHistory.dropLast(1)) }
        }.getOrNull() ?: continue
        val baseline = if (latest) before else working.base ?: continue
        val index = if (latest) shape.index else baseline.vertices.indexOfFirst { it.dist(before.vertices[shape.index]) <= 0.01 }
        if (index < 0) continue
        val edit = FormEditing(history, baseline, ready, sources, working, base.id,
            editedContour = change, preserveAllMeasurements = !latest, openedLine = indices)
        return edit to edit.initial(kind, vertex = index, edge = index).copy(
            first = shape.first.fieldText(), second = shape.second.fieldText(),
        )
    }
    return null
}

private fun wallShape(kind: FormKind, before: DrawingContour, after: DrawingContour): ContourLineShape? {
    if (kind == FormKind.Remove) return removedVertexShape(before, after)
    val original = before.vertices
    val current = after.vertices
    val added = current.size - original.size
    for (index in original.indices) {
        if (index in before.curvedEdges) continue
        val end = (index + 1) % original.size
        val edge = (original[end] - original[index]).normalized()
        val indices = when (kind) {
            FormKind.Arc -> if (added > 0) {
                (index..index + added + 1).map { it % current.size }
            } else continue
            FormKind.Point -> if (added == 1) listOf(index, index + 1, (index + 2) % current.size) else continue
            FormKind.Shift -> if (added == 0) listOf(index, end) else continue
            else -> continue
        }
        val path = indices.map(current::get)
        val first = when (kind) {
            FormKind.Arc -> arcSagitta(path)
            FormKind.Point -> (path[1] - original[index]).dot(edge)
            FormKind.Shift -> edge.cross(path.first() - original[index]) *
                if (original.indices.sumOf { original[it].cross(original[(it + 1) % original.size]) } > 0.0) 1.0 else -1.0
            else -> 0.0
        }
        val generated = runCatching {
            when (kind) {
                FormKind.Arc -> DrawingForms.bendWall(original, index, first)
                FormKind.Point -> DrawingEdits.insertPoint(original, index, first)
                FormKind.Shift -> DrawingEdits.shiftWall(original, index, first)
                else -> error("Ожидалась правка контура")
            }
        }.getOrNull() ?: continue
        if (generated.matchesOutline(current)) return ContourLineShape(index, indices, first)
    }
    return null
}

private fun removedVertexShape(before: DrawingContour, after: DrawingContour): ContourLineShape? {
    val current = after.vertices
    for (index in before.constructionVertexNames.keys) {
        val removal = vertexRemoval(before, index)
        val outline = removal.retained.map(before.vertices::get)
        val side = removal.joinedSide
        if (side != null && outline.matchesOutline(current)) {
            return ContourLineShape(index, listOf(side, (side + 1) % current.size), 0.0)
        }
        // Earlier versions recorded only one deleted sample, even at an arc endpoint.
        if (current.size == before.vertices.lastIndex &&
            before.vertices.filterIndexed { i, _ -> i != index }.matchesOutline(current)
        ) {
            return ContourLineShape(index, listOf((index + current.lastIndex) % current.size, index % current.size), 0.0)
        }
    }
    return null
}

private fun matchShapePath(path: List<Vec2>, current: List<Vec2>): List<Int>? {
    if (path.size >= current.size) return null
    val tolerance = (path.zipWithNext().sumOf { (a, b) -> a.dist(b) } * 0.2).coerceIn(0.01, 8.0)
    val start = current.indices.minByOrNull { index ->
        path.indices.sumOf { i -> path[i].dist(current[(index + i) % current.size]) }
    } ?: return null
    val indices = path.indices.map { (start + it) % current.size }
    return indices.takeIf { path.indices.all { i -> path[i].dist(current[indices[i]]) <= tolerance } }
}

internal fun DrawingContour.matchesRecordedShape(recorded: DrawingContour): Boolean =
    id == recorded.id && closed == recorded.closed && curvedEdges == recorded.curvedEdges && vertices == recorded.vertices

private fun arcSagitta(path: List<Vec2>): Double {
    val start = path.first()
    val end = path.last()
    return (end - start).normalized().cross(path[path.size / 2] - (start + end) * 0.5)
}

private fun List<Vec2>.matchesOutline(other: List<Vec2>): Boolean =
    size == other.size && indices.all { this[it].dist(other[it]) <= 0.01 }

internal fun formHitDistance(point: Vec2, vertices: List<Vec2>, closed: Boolean, includeInterior: Boolean = closed): Double {
    if (vertices.size < 2) return Double.POSITIVE_INFINITY
    if (includeInterior && vertices.size >= 3) {
        var inside = false
        var previous = vertices.last()
        for (current in vertices) {
            if ((current.y > point.y) != (previous.y > point.y) &&
                point.x < (previous.x - current.x) * (point.y - current.y) / (previous.y - current.y) + current.x) inside = !inside
            previous = current
        }
        if (inside) return 0.0
    }
    val count = if (closed) vertices.size else vertices.size - 1
    return (0 until count).minOf { i ->
        val a = vertices[i]
        val vector = vertices[(i + 1) % vertices.size] - a
        val length = vector.dot(vector)
        val fraction = if (length == 0.0) 0.0 else ((point - a).dot(vector) / length).coerceIn(0.0, 1.0)
        point.dist(a + vector * fraction)
    }
}
