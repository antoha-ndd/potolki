package ru.potolki.draw.ui

import ru.potolki.draw.document.DrawingObject
import ru.potolki.draw.geometry.ObjectWall
import ru.potolki.draw.geometry.Vec2
import ru.potolki.draw.geometry.nearestObjectWall
import ru.potolki.draw.geometry.wallPlacement
import ru.potolki.draw.geometry.widthCm

internal data class ContourLightLine(val start: Vec2, val end: Vec2, val inward: Vec2, val wallOffsetCm: Double)

internal fun contourLightDisplay(item: DrawingObject, walls: List<ObjectWall>): ContourLightLine? {
    val wall = walls.firstOrNull { it.index == item.wallPlacement?.wallIndex } ?: walls.nearestObjectWall(item.position) ?: return null
    val along = wall.along(item.position)
    val offset = wall.offset(item.position)
    return ContourLightLine(wall.point(along - item.widthCm / 2, offset), wall.point(along + item.widthCm / 2, offset), wall.inward, offset)
}

internal fun contourLightInsetPx(actualPx: Float, minimumPx: Float): Float = (minimumPx - actualPx).coerceAtLeast(0f)
