package ru.potolki.draw.geometry

import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.document.DrawingObject
import ru.potolki.draw.document.DrawingObjectKind
import java.util.UUID
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

enum class ObjectOutlineKind { ROUND, RECTANGLE, LINE }

data class ObjectShape(val outlineKind: ObjectOutlineKind, val widthCm: Double, val depthCm: Double)

val DrawingObjectKind.objectShape: ObjectShape get() = when (this) {
    DrawingObjectKind.SPOTLIGHT -> ObjectShape(ObjectOutlineKind.ROUND, 8.0, 8.0)
    DrawingObjectKind.CHANDELIER -> ObjectShape(ObjectOutlineKind.ROUND, 30.0, 30.0)
    DrawingObjectKind.VENT -> ObjectShape(ObjectOutlineKind.ROUND, 12.0, 12.0)
    DrawingObjectKind.PIPE -> ObjectShape(ObjectOutlineKind.ROUND, 8.0, 8.0)
    DrawingObjectKind.DOOR -> ObjectShape(ObjectOutlineKind.RECTANGLE, 90.0, 10.0)
    DrawingObjectKind.WINDOW -> ObjectShape(ObjectOutlineKind.RECTANGLE, 120.0, 15.0)
    DrawingObjectKind.CORNICE -> ObjectShape(ObjectOutlineKind.RECTANGLE, 180.0, 12.0)
    DrawingObjectKind.LIGHT_LINE -> ObjectShape(ObjectOutlineKind.LINE, 100.0, 3.0)
    DrawingObjectKind.TRACK -> ObjectShape(ObjectOutlineKind.LINE, 120.0, 4.0)
    DrawingObjectKind.PROFILE -> ObjectShape(ObjectOutlineKind.LINE, 100.0, 2.0)
    DrawingObjectKind.CONTOUR_LIGHT -> ObjectShape(ObjectOutlineKind.LINE, 100.0, 2.0)
}

val DrawingObjectKind.isWallOpening: Boolean get() = this == DrawingObjectKind.DOOR || this == DrawingObjectKind.WINDOW
val DrawingObjectKind.prefersWall: Boolean get() = isWallOpening || this == DrawingObjectKind.CORNICE || followsWholeWall
val DrawingObjectKind.followsWholeWall: Boolean get() = this == DrawingObjectKind.PROFILE || this == DrawingObjectKind.CONTOUR_LIGHT

private const val WIDTH = "widthCm"
private const val DEPTH = "depthCm"
private const val WALL = "wallIndex"
private const val ALONG = "wallAlongCm"
private const val OFFSET = "wallOffsetCm"
private const val ANGLE_OFFSET = "wallAngleDeg"
private const val SPAN_WALL = "spanWall"
const val LIGHT_COLOR_ATTRIBUTE = "lightColor"
const val DOOR_OPENING_ATTRIBUTE = "doorOpening"
const val CORNICE_DROP_ATTRIBUTE = "corniceDropCm"

val DrawingObject.outlineKind: ObjectOutlineKind get() = kind.objectShape.outlineKind
val DrawingObject.widthCm: Double get() = if (outlineKind == ObjectOutlineKind.ROUND) {
    diameterCm.takeIf { it.isFinite() && it > 0 } ?: kind.objectShape.widthCm
} else {
    dimension(WIDTH, kind.objectShape.widthCm)
}
val DrawingObject.depthCm: Double get() = if (outlineKind == ObjectOutlineKind.ROUND) widthCm else dimension(DEPTH, kind.objectShape.depthCm)

private fun DrawingObject.dimension(key: String, fallback: Double): Double =
    attributes[key]?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 } ?: fallback

fun DrawingObject.withDimensions(widthCm: Double, depthCm: Double): DrawingObject =
    if (outlineKind == ObjectOutlineKind.ROUND) {
        copy(diameterCm = widthCm, attributes = attributes - WIDTH - DEPTH)
    } else {
        copy(attributes = attributes + mapOf(WIDTH to widthCm.toString(), DEPTH to depthCm.toString()))
    }

private fun axis(angleDeg: Double): Vec2 {
    val angle = Math.toRadians(angleDeg.takeIf { it.isFinite() } ?: 0.0)
    return Vec2(cos(angle), sin(angle))
}

private fun Vec2.perpendicular() = Vec2(-y, x)

fun DrawingObject.axisEndpoints(): Pair<Vec2, Vec2> {
    val half = axis(rotationDeg) * (widthCm / 2)
    return position - half to position + half
}

/** Corners ordered around the centered, rotated footprint. */
fun DrawingObject.outlineVertices(): List<Vec2> {
    val direction = axis(rotationDeg)
    val halfWidth = direction * (widthCm / 2)
    val halfDepth = direction.perpendicular() * (depthCm / 2)
    return listOf(position - halfWidth - halfDepth, position + halfWidth - halfDepth,
        position + halfWidth + halfDepth, position - halfWidth + halfDepth)
}

/** Distance to the occupied footprint, zero for points inside it. */
fun DrawingObject.hitDistanceCm(point: Vec2): Double {
    if (outlineKind == ObjectOutlineKind.ROUND) return (point.dist(position) - widthCm / 2).coerceAtLeast(0.0)
    val direction = axis(rotationDeg)
    val local = point - position
    return hypot((abs(local.dot(direction)) - widthCm / 2).coerceAtLeast(0.0),
        (abs(local.dot(direction.perpendicular())) - depthCm / 2).coerceAtLeast(0.0))
}

data class ObjectWall(val index: Int, val endIndex: Int, val start: Vec2, val end: Vec2, val inward: Vec2,
                      val label: String = "${vertexName(index)}–${vertexName(endIndex)}") {
    val lengthCm: Double get() = start.dist(end)
    val direction: Vec2 get() = (end - start).normalized()
    val angleDeg: Double get() = Math.toDegrees(atan2(direction.y, direction.x))
    fun along(point: Vec2): Double = (point - start).dot(direction)
    fun offset(point: Vec2): Double = (point - start).dot(inward)
    fun point(alongCm: Double, offsetCm: Double): Vec2 = start + direction * alongCm + inward * offsetCm
    fun distance(point: Vec2): Double = point.dist(point(along(point).coerceIn(0.0, lengthCm), 0.0))
}

fun DrawingContour.objectWalls(): List<ObjectWall> {
    val isPolygon = closed && vertices.size >= 3
    val orientation = if (isPolygon && vertices.indices.sumOf { index ->
            vertices[index].cross(vertices[(index + 1) % vertices.size])
        } < 0) -1.0 else 1.0
    val edgeCount = if (isPolygon) vertices.size else (vertices.size - 1).coerceAtLeast(0)
    val names = constructionVertexNames
    return (0 until edgeCount).mapNotNull { index ->
        if (index in curvedEdges) return@mapNotNull null
        val endIndex = (index + 1) % vertices.size
        val start = vertices[index]
        val end = vertices[endIndex]
        val delta = end - start
        if (delta.length() <= Vec2.EPS) null else {
            ObjectWall(index, endIndex, start, end, delta.normalized().perpendicular() * orientation,
                "${names[index] ?: vertexName(index)}–${names[endIndex] ?: vertexName(endIndex)}")
        }
    }
}

fun List<ObjectWall>.nearestObjectWall(position: Vec2): ObjectWall? = minByOrNull { it.distance(position) }

data class ObjectWallPlacement(val wallIndex: Int, val alongCm: Double, val offsetCm: Double, val angleDeg: Double)

val DrawingObject.wallPlacement: ObjectWallPlacement? get() {
    val index = attributes[WALL]?.toIntOrNull() ?: return null
    val along = attributes[ALONG]?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
    val offset = attributes[OFFSET]?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
    val angle = attributes[ANGLE_OFFSET]?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
    return ObjectWallPlacement(index, along, offset, angle)
}

fun DrawingObject.withoutObjectWall(): DrawingObject = copy(attributes = attributes - WALL - ALONG - OFFSET - ANGLE_OFFSET - SPAN_WALL)

/** Attaches the center at [alongCm] measured from the wall's first vertex. */
fun DrawingObject.onWall(
    wall: ObjectWall,
    alongCm: Double,
    offsetCm: Double,
    angleDeg: Double = 0.0
): DrawingObject {
    val half = if (kind.prefersWall) min(widthCm / 2, wall.lengthCm / 2) else 0.0
    val along = alongCm.coerceIn(half, (wall.lengthCm - half).coerceAtLeast(half))
    return copy(position = wall.point(along, offsetCm), rotationDeg = wall.angleDeg + angleDeg,
        attributes = attributes - SPAN_WALL + mapOf(WALL to wall.index.toString(), ALONG to along.toString(),
            OFFSET to offsetCm.toString(), ANGLE_OFFSET to angleDeg.toString()))
}

fun DrawingObject.onWholeWall(wall: ObjectWall, offsetCm: Double): DrawingObject {
    val placed = withDimensions(wall.lengthCm, depthCm).onWall(wall, wall.lengthCm / 2, offsetCm)
    return placed.copy(attributes = placed.attributes + (SPAN_WALL to "true"))
}

/** Keeps a saved wall attachment consistent when solved wall coordinates change. */
fun DrawingObject.resolveObjectWall(walls: List<ObjectWall>): DrawingObject {
    val placement = wallPlacement ?: return this
    val wall = walls.firstOrNull { it.index == placement.wallIndex } ?: return this
    if (attributes[SPAN_WALL] == "true") return onWholeWall(wall, placement.offsetCm)
    return onWall(wall, placement.alongCm, placement.offsetCm, placement.angleDeg)
}

/** Uses the closest wall for wall-mounted copies and preserves the selected inset. */
fun DrawingObject.moveObjectTo(target: Vec2, walls: List<ObjectWall>): DrawingObject {
    val placement = wallPlacement
    // A wall cannot host something longer than itself: the object would hang past both corners.
    // Such an object stays free at the drop point instead of being bound to a too-short wall.
    val mounted = kind.prefersWall && attributes[SPAN_WALL] != "true"
    if (mounted && walls.none { it.lengthCm + 1e-6 >= widthCm }) {
        return withoutObjectWall().copy(position = target)
    }
    val wall = when {
        mounted -> walls.filter { it.lengthCm + 1e-6 >= widthCm }.nearestObjectWall(target)
        kind.prefersWall -> walls.nearestObjectWall(target)
        placement != null -> walls.firstOrNull { it.index == placement.wallIndex }
        else -> null
    } ?: return withoutObjectWall().copy(position = target)
    val offset = if (kind.prefersWall) placement?.offsetCm ?: 0.0 else wall.offset(target)
    if (attributes[SPAN_WALL] == "true") return onWholeWall(wall, offset)
    return onWall(wall, wall.along(target), offset, placement?.angleDeg ?: 0.0)
}

fun DrawingObject.copyForPlacement(): DrawingObject = copy(id = UUID.randomUUID().toString())

fun DrawingObject.offsetCopies(count: Int, step: Vec2, angleStepDeg: Double): List<DrawingObject> =
    (1..count).map { index ->
        copyForPlacement().withoutObjectWall().copy(position = position + step * index.toDouble(),
            rotationDeg = rotationDeg + angleStepDeg * index)
    }

/** A mounted series must fit without clamping any copies onto the same end of the wall. */
fun DrawingObject.fitsWallSeries(wall: ObjectWall, count: Int, stepCm: Double): Boolean {
    val placement = wallPlacement ?: return false
    val half = min(widthCm / 2, wall.lengthCm / 2)
    val last = placement.alongCm + stepCm * count
    return placement.wallIndex == wall.index && count > 0 && abs(stepCm) > Vec2.EPS &&
        last >= half - Vec2.EPS && last <= wall.lengthCm - half + Vec2.EPS
}

fun DrawingObject.wallSeries(wall: ObjectWall, count: Int, stepCm: Double, angleStepDeg: Double): List<DrawingObject> {
    val placement = wallPlacement ?: return emptyList()
    if (!fitsWallSeries(wall, count, stepCm)) return emptyList()
    return (1..count).map { index ->
        copyForPlacement().onWall(wall, placement.alongCm + stepCm * index, placement.offsetCm,
            placement.angleDeg + angleStepDeg * index)
    }
}

/** Finds the closest contour vertex and returns the bearing from the object center. */
fun ObjectWall.bearingToClosestVertex(position: Vec2): Double? {
    val target = if (position.dist(start) <= position.dist(end)) start else end
    val delta = target - position
    return if (delta.length() > Vec2.EPS) Math.toDegrees(atan2(delta.y, delta.x)) else null
}
