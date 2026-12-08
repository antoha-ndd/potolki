package ru.potolki.draw.ui

import ru.potolki.draw.geometry.ObjectWall
import ru.potolki.draw.geometry.Vec2
import ru.potolki.draw.geometry.objectWalls
import ru.potolki.draw.document.DrawingContour
import kotlin.math.abs
import kotlin.math.sin

private val minimumWallAngleSine = sin(Math.toRadians(10.0))

internal fun wallsHaveUsableAngle(first: ObjectWall, second: ObjectWall): Boolean =
    abs(first.inward.cross(second.inward)) + 1e-12 >= minimumWallAngleSine

internal fun centerFromWalls(first: ObjectWall, firstDistance: Double, second: ObjectWall, secondDistance: Double): Vec2 {
    require(firstDistance >= 0 && secondDistance >= 0) { "Расстояния должны быть неотрицательными" }
    val a = first.inward
    val b = second.inward
    val determinant = a.cross(b)
    require(wallsHaveUsableAngle(first, second)) { "Угол между стенами должен быть не менее 10°" }
    val firstOffset = a.dot(first.start) + firstDistance
    val secondOffset = b.dot(second.start) + secondDistance
    return Vec2(
        (firstOffset * b.y - a.y * secondOffset) / determinant,
        (a.x * secondOffset - firstOffset * b.x) / determinant,
    )
}

internal data class FormWallDimension(val start: Vec2, val end: Vec2, val formId: String)

internal fun formWallDimensions(base: DrawingContour, form: DrawingContour): List<FormWallDimension> {
    if (form.vertices.isEmpty()) return emptyList()
    val center = Vec2(
        (form.vertices.minOf { it.x } + form.vertices.maxOf { it.x }) / 2,
        (form.vertices.minOf { it.y } + form.vertices.maxOf { it.y }) / 2,
    )
    val walls = base.objectWalls()
    val indices = form.positioningWalls.ifEmpty {
        if (form.name !in wallPositionedKinds.map { it.title } && form.name != "Доп. форма") return emptyList()
        val ordered = walls.sortedBy { it.distance(center) }
        val first = ordered.firstOrNull() ?: return emptyList()
        val second = ordered.firstOrNull { wallsHaveUsableAngle(first, it) } ?: return emptyList()
        listOf(first.index, second.index)
    }
    return indices.mapNotNull { index ->
        val wall = walls.firstOrNull { it.index == index } ?: return@mapNotNull null
        val foot = center - wall.inward * wall.offset(center)
        FormWallDimension(foot, center, form.id)
    }
}
