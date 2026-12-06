package ru.potolki.draw.ui

import kotlin.math.abs
import ru.potolki.draw.geometry.ObjectWall
import ru.potolki.draw.geometry.Vec2
import ru.potolki.draw.document.DrawingObject
import ru.potolki.draw.geometry.wallPlacement

private const val REFERENCE_FIRST = "referenceWall1"
private const val REFERENCE_SECOND = "referenceWall2"
private const val REFERENCE_DISTANCE_FIRST = "referenceDistance1"
private const val REFERENCE_DISTANCE_SECOND = "referenceDistance2"

internal fun perpendicularFoot(wall: ObjectWall, point: Vec2): Vec2 =
    point - wall.inward * wall.offset(point)

internal fun pointInOrOnContour(point: Vec2, vertices: List<Vec2>): Boolean {
    if (vertices.size < 3) return false
    var inside = false
    vertices.indices.forEach { index ->
        val a = vertices[index]; val b = vertices[(index + 1) % vertices.size]
        val edge = b - a
        val relative = point - a
        if (abs(edge.cross(relative)) <= 1e-7 * edge.length().coerceAtLeast(1.0) &&
            relative.dot(edge) >= -1e-7 && relative.dot(edge) <= edge.dot(edge) + 1e-7) return true
        if ((a.y > point.y) != (b.y > point.y) && point.x < (b.x - a.x) * (point.y - a.y) / (b.y - a.y) + a.x) inside = !inside
    }
    return inside
}

internal fun positionFromWallDistances(first: ObjectWall, firstCm: Double, second: ObjectWall, secondCm: Double): Vec2? {
    if (!firstCm.isFinite() || !secondCm.isFinite() || firstCm < 0 || secondCm < 0) return null
    val a = first.inward
    val b = second.inward
    val determinant = a.cross(b)
    if (abs(determinant) < 1e-6) return null
    val p = firstCm + a.dot(first.start)
    val q = secondCm + b.dot(second.start)
    val x = (p * b.y - a.y * q) / determinant
    val y = (a.x * q - p * b.x) / determinant
    return if (x.isFinite() && y.isFinite()) Vec2(x, y) else null
}

internal fun defaultReferenceWalls(walls: List<ObjectWall>, point: Vec2, preferred: Int? = null): Pair<ObjectWall, ObjectWall>? {
    val ordered = walls.sortedWith(compareBy<ObjectWall> { if (it.index == preferred) 0 else 1 }.thenBy { it.distance(point) })
    for (first in ordered) for (second in ordered) {
        if (first.index != second.index && abs(first.inward.cross(second.inward)) >= 1e-6 &&
            first.offset(point) >= -1e-6 && second.offset(point) >= -1e-6 &&
            first.along(point) >= -1e-6 && first.along(point) <= first.lengthCm + 1e-6 &&
            second.along(point) >= -1e-6 && second.along(point) <= second.lengthCm + 1e-6) return first to second
    }
    return null
}

internal fun DrawingObject.referenceWalls(walls: List<ObjectWall>): Pair<ObjectWall, ObjectWall>? {
    val first = walls.firstOrNull { it.index == attributes[REFERENCE_FIRST]?.toIntOrNull() }
    val second = walls.firstOrNull { it.index == attributes[REFERENCE_SECOND]?.toIntOrNull() }
    return if (first != null && second != null && abs(first.inward.cross(second.inward)) >= 1e-6) first to second
        else defaultReferenceWalls(walls, position)
}

internal fun DrawingObject.withReferences(first: ObjectWall, second: ObjectWall, point: Vec2): DrawingObject =
    copy(position = point, attributes = attributes + mapOf(
        REFERENCE_FIRST to first.index.toString(), REFERENCE_SECOND to second.index.toString(),
        REFERENCE_DISTANCE_FIRST to first.offset(point).coerceAtLeast(0.0).toString(), REFERENCE_DISTANCE_SECOND to second.offset(point).coerceAtLeast(0.0).toString(),
    ))

internal fun DrawingObject.resolveReferences(walls: List<ObjectWall>): DrawingObject {
    val first = walls.firstOrNull { it.index == attributes[REFERENCE_FIRST]?.toIntOrNull() } ?: return this
    val second = walls.firstOrNull { it.index == attributes[REFERENCE_SECOND]?.toIntOrNull() } ?: return this
    val d1 = attributes[REFERENCE_DISTANCE_FIRST]?.toDoubleOrNull() ?: return this
    val d2 = attributes[REFERENCE_DISTANCE_SECOND]?.toDoubleOrNull() ?: return this
    return positionFromWallDistances(first, d1, second, d2)?.let { copy(position = it) } ?: this
}

internal fun DrawingObject.updateReferenceDistances(walls: List<ObjectWall>): DrawingObject {
    if (REFERENCE_FIRST !in attributes || REFERENCE_SECOND !in attributes) return this
    val pair = referenceWalls(walls) ?: return this
    return withReferences(pair.first, pair.second, position)
}

internal fun remapObjectReferences(original: DrawingObject, moved: DrawingObject, oldWalls: List<ObjectWall>, newWalls: List<ObjectWall>, sameVertexOrder: Boolean): DrawingObject {
    if (REFERENCE_FIRST !in original.attributes && REFERENCE_SECOND !in original.attributes) return moved
    fun clear() = moved.copy(attributes = moved.attributes - REFERENCE_FIRST - REFERENCE_SECOND - REFERENCE_DISTANCE_FIRST - REFERENCE_DISTANCE_SECOND)
    val oldFirst = oldWalls.firstOrNull { it.index == original.attributes[REFERENCE_FIRST]?.toIntOrNull() } ?: return clear()
    val oldSecond = oldWalls.firstOrNull { it.index == original.attributes[REFERENCE_SECOND]?.toIntOrNull() } ?: return clear()
    val oldPoint = original.resolveReferences(oldWalls).position
    fun map(old: ObjectWall): ObjectWall? {
        if (sameVertexOrder) return newWalls.firstOrNull { it.index == old.index }
        val foot = perpendicularFoot(old, oldPoint)
        return newWalls.firstOrNull { candidate ->
            abs(old.offset(candidate.start)) < 1e-5 && abs(old.offset(candidate.end)) < 1e-5 &&
                old.direction.dot(candidate.direction) > 0.99999 &&
                candidate.along(foot) >= -1e-5 && candidate.along(foot) <= candidate.lengthCm + 1e-5
        }
    }
    val first = map(oldFirst)
    val second = map(oldSecond)
    val d1 = original.attributes[REFERENCE_DISTANCE_FIRST]?.toDoubleOrNull()
    val d2 = original.attributes[REFERENCE_DISTANCE_SECOND]?.toDoubleOrNull()
    val point = if (first != null && second != null && d1 != null && d2 != null) positionFromWallDistances(first, d1, second, d2) else null
    if (point == null) {
        return moved.copy(position = if (moved.wallPlacement == null) oldPoint else moved.position,
            attributes = moved.attributes - REFERENCE_FIRST - REFERENCE_SECOND - REFERENCE_DISTANCE_FIRST - REFERENCE_DISTANCE_SECOND)
    }
    return moved.copy(position = point, attributes = moved.attributes + mapOf(
        REFERENCE_FIRST to first!!.index.toString(), REFERENCE_SECOND to second!!.index.toString(),
        REFERENCE_DISTANCE_FIRST to d1.toString(), REFERENCE_DISTANCE_SECOND to d2.toString(),
    ))
}
