package ru.potolki.draw.document

import ru.potolki.draw.geometry.*
import kotlin.math.abs

internal fun DrawingDocument.withContourEdit(
    name: String,
    before: DrawingContour,
    after: DrawingContour,
    sameVertexOrder: Boolean,
): DrawingDocument {
    val oldWalls = before.objectWalls().associateBy { it.index }
    val newWalls = after.objectWalls()
    val tolerance = 1e-5

    fun matchingWalls(wall: ObjectWall): List<ObjectWall> {
        if (sameVertexOrder) return newWalls.filter { it.index == wall.index }
        return newWalls.filter { candidate ->
            abs(wall.offset(candidate.start)) <= tolerance && abs(wall.offset(candidate.end)) <= tolerance &&
                wall.direction.dot(candidate.direction) > 0.0 &&
                minOf(wall.lengthCm, wall.along(candidate.end)) - maxOf(0.0, wall.along(candidate.start)) > tolerance
        }
    }

    val movedObjects = objects.map { obj ->
        val attachment = obj.wallPlacement ?: return@map obj
        val wall = oldWalls[attachment.wallIndex] ?: return@map obj.withoutObjectWall()
        val resolved = obj.resolveObjectWall(listOf(wall))
        val fullWall = obj.attributes["spanWall"] == "true"
        val candidates = matchingWalls(wall)
        if (sameVertexOrder && candidates.size == 1) {
            val replacement = candidates.single()
            if (!fullWall && obj.kind.prefersWall && resolved.widthCm > replacement.lengthCm + tolerance) {
                return@map resolved.withoutObjectWall()
            }
            return@map obj.resolveObjectWall(candidates)
        }
        val anchor = wall.point(wall.along(resolved.position), 0.0)
        val halfWidth = if (obj.kind.prefersWall) resolved.widthCm / 2 else 0.0
        val replacement = candidates.firstOrNull { candidate ->
            val along = candidate.along(anchor)
            if (fullWall) candidate.start.dist(wall.start) <= tolerance && candidate.end.dist(wall.end) <= tolerance
            else along - halfWidth >= -tolerance && along + halfWidth <= candidate.lengthCm + tolerance
        } ?: return@map resolved.withoutObjectWall()
        if (fullWall) resolved.onWholeWall(replacement, attachment.offsetCm)
        else resolved.onWall(replacement, replacement.along(anchor), attachment.offsetCm, attachment.angleDeg)
    }

    fun mapVertex(index: Int): Int? {
        val point = before.vertices.getOrNull(index) ?: return null
        if (sameVertexOrder) return index.takeIf { it in after.vertices.indices }
        return after.vertices.indexOfFirst { it.dist(point) <= tolerance }.takeIf { it >= 0 }
    }

    val reference = when (val old = seamSettings.reference) {
        is SeamReference.Wall -> oldWalls[old.sideIndex]?.let { wall ->
            matchingWalls(wall).maxByOrNull { it.lengthCm }?.let { SeamReference.Wall(it.index) }
        }
        is SeamReference.Diagonal -> {
            val from = mapVertex(old.from)
            val to = mapVertex(old.to)
            if (from != null && to != null) SeamReference.Diagonal(from, to) else null
        }
        is SeamReference.Axis -> old
    }?.takeIf { it is SeamReference.Axis || it.vertexPair(after.vertices.size) != null }
    val newSeam = if (reference == null) seamSettings.copy(reference = SeamReference.Wall(0), offsetsCm = emptyList())
    else seamSettings.copy(reference = reference)
    val changes = objects.zip(movedObjects).mapNotNull { (old, new) ->
        if (old == new) null else WallAttachmentChange(old, new)
    }
    val change = ContourChange(name, requireNotNull(base), after, changes, seamSettings, newSeam)
    return copy(base = after, objects = movedObjects, seamSettings = newSeam, formHistory = (formHistory + change).takeLast(20))
}

internal fun DrawingDocument.removeLastContourEdit(change: ContourChange): DrawingDocument {
    // Old drawings did not record attachments with their form history.
    if (change.seamAfter == null) return copy(base = change.before, formHistory = formHistory.dropLast(1))
    val previous = change.before
    val restoredPoints = SketchGeometry.solve(previous.vertices, previous.measuredSides, previous.diagonals, previous.measuredAngles).vertices
    val remapped = withContourEdit(change.name, change.after, previous.copy(vertices = restoredPoints),
        sameVertexOrder = change.name == "Сдвиг стены")
    val restoredObjects = change.wallChanges.associateBy { it.after.id }
    return copy(
        base = change.before,
        objects = objects.zip(remapped.objects).map { (obj, mapped) ->
            val recorded = restoredObjects[obj.id]
            if (recorded?.after == obj) recorded.before else mapped
        },
        seamSettings = if (seamSettings == change.seamAfter) change.seamBefore ?: seamSettings else remapped.seamSettings,
        formHistory = formHistory.dropLast(1),
    )
}
