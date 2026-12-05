package ru.potolki.draw.ui

import ru.potolki.draw.document.*
import ru.potolki.draw.geometry.*

internal fun materialOutlines(
    key: String, doc: DrawingDocument, contour: DrawingContour?, objects: List<DrawingObject>, welds: List<DrawingSeam>,
): List<SketchCanvasPath> = buildList {
    if (key == "perimeter" && contour != null) add(SketchCanvasPath(contour.vertices, contour.closed))
    doc.contours.find { "contour:${it.id}" == key }?.let { add(SketchCanvasPath(it.vertices, it.closed)) }
    doc.levels.find { "level:${it.id}" == key }?.let { add(SketchCanvasPath(listOf(it.start, it.end))) }
    val seams = if (key == "welds") welds else doc.seams.filter { "seam:${it.id}" == key }
    seams.forEach { add(SketchCanvasPath(listOf(it.start, it.end))) }
    objects.find { "object:${it.id}" == key }?.let { add(SketchCanvasPath(it.outlineVertices(), true)) }
    if (contour != null) {
        doc.euroKraabMarks.find { "mark:${it.id}" == key && it.contourId == contour.id }?.let {
            val a = contour.vertices.getOrNull(it.from)
            val b = contour.vertices.getOrNull(it.to)
            if (a != null && b != null) add(SketchCanvasPath(listOf(a, b)))
        }
        val start = key.takeIf { it.startsWith("wall:${contour.id}:") }?.substringAfterLast(':')?.toIntOrNull()
        if (start != null && start in contour.curvedEdges) {
            val path = mutableListOf(contour.vertices[start])
            var i: Int = start
            do {
                i = (i + 1) % contour.vertices.size
                path.add(contour.vertices[i])
            } while (i != start && i in contour.curvedEdges)
            add(SketchCanvasPath(path))
        }
    }
}
