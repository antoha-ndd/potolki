package ru.potolki.draw.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import ru.potolki.draw.R
import ru.potolki.draw.geometry.Diagonal
import ru.potolki.draw.geometry.Vec2
import ru.potolki.draw.geometry.fmt
import ru.potolki.draw.geometry.vertexName
import ru.potolki.draw.geometry.jointSectorScreen
import ru.potolki.draw.ui.theme.CanvasColors
import ru.potolki.draw.ui.theme.PotolkiTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

enum class SketchCanvasObjectStyle { Mark, Light, Pipe, Vent, Fixture, Note }

data class SketchCanvasObject(
    val position: Vec2,
    val label: String,
    val style: SketchCanvasObjectStyle = SketchCanvasObjectStyle.Mark,
    val diameterCm: Double? = null,
    val rotationDeg: Double = 0.0
)

enum class SketchCanvasPathStyle { Contour, Cutout, Seam, Object, ContourLight, Guide }

data class SketchReferenceMark(val center: Vec2, val foot: Vec2)

data class SketchCanvasPath(
    val vertices: List<Vec2>,
    val closed: Boolean = false,
    val style: SketchCanvasPathStyle = SketchCanvasPathStyle.Contour,
    val inward: Vec2? = null,
    val wallOffsetCm: Double = 0.0,
)

/** Coordinates are centimeters, with positive Y upwards. Change [fitKey] to refit the drawing. */
@Composable
fun SketchCanvas(
    vertices: List<Vec2>,
    closed: Boolean,
    modifier: Modifier = Modifier,
    sides: List<Double?> = emptyList(),
    profileSides: Set<Int> = emptySet(),
    angles: List<Double?>? = null,
    showAngles: Boolean = true,
    diagonals: List<Diagonal> = emptyList(),
    objects: List<SketchCanvasObject> = emptyList(),
    selectedVertex: Int? = null,
    selectedSide: Int? = null,
    selectedDiagonal: Pair<Int, Int>? = null,
    fitKey: Any? = Unit,
    zoomRequest: Pair<Int, Float>? = null,
    onBlankTap: (Vec2) -> Unit = {},
    onVertexTap: (Int) -> Unit = {},
    onSideTap: (Int) -> Unit = {},
    onDiagonalTap: (Int, Int) -> Unit = { _, _ -> },
    onNonVertexInteraction: () -> Unit = {},
    onVertexDragEnd: ((Int, Vec2) -> Unit)? = null,
    canDragVertex: (Int) -> Boolean = { true },
    extraContours: List<SketchCanvasPath> = emptyList(),
    materialOutlines: List<SketchCanvasPath> = emptyList(),
    referenceMarks: List<SketchReferenceMark> = emptyList(),
    selectGeometry: Boolean = true,
    showDimensions: Boolean = true,
    emptyHint: String? = "Коснитесь холста, чтобы поставить первую точку",
    objectAt: (Vec2, Double) -> String? = { _, _ -> null },
    onObjectTap: (String) -> Unit = {},
    onObjectDragEnd: (String, Vec2) -> Unit = { _, _ -> },
    curvedEdges: Set<Int> = emptySet(),
    vertexNames: Map<Int, String> = vertices.indices.associateWith(::vertexName),
    /** Straight-to-arc joints as travel directions in drawing coordinates. */
    jointTangents: Map<Int, Pair<Vec2, Vec2>> = emptyMap(),
    measuredAngles: Map<Int, Double> = emptyMap(),
) {
    val colors = PotolkiTheme.canvas
    val missingMeasurementColor = MaterialTheme.colorScheme.error
    val context = LocalContext.current
    val regular = remember(context) { ResourcesCompat.getFont(context, R.font.inter_regular) ?: Typeface.DEFAULT }
    val semibold = remember(context) { ResourcesCompat.getFont(context, R.font.inter_semibold) ?: Typeface.DEFAULT_BOLD }
    // Keep the camera anchored while vertices are appended or moved under the pointer.
    val frame = remember(fitKey) {
        SketchFrame.from(vertices + extraContours.flatMap { it.vertices } + objects.map { it.position })
    }
    var camera by remember(fitKey) { mutableStateOf(SketchCamera()) }
    LaunchedEffect(zoomRequest) {
        zoomRequest?.let { camera = camera.transform(Offset.Zero, Offset.Zero, it.second, Size.Zero) }
    }
    var preview by remember(fitKey) { mutableStateOf<VertexPreview?>(null) }
    val gestureGeometry by rememberUpdatedState(GestureGeometry(vertices, closed, selectGeometry))
    val selectableVertices by rememberUpdatedState(vertexNames.keys)
    val sampledEdges by rememberUpdatedState(curvedEdges)
    val blankTap by rememberUpdatedState(onBlankTap)
    val vertexTap by rememberUpdatedState(onVertexTap)
    val sideTap by rememberUpdatedState(onSideTap)
    val diagonalTap by rememberUpdatedState(onDiagonalTap)
    val nonVertexInteraction by rememberUpdatedState(onNonVertexInteraction)
    val visibleDiagonals by rememberUpdatedState(diagonals.map { it.from to it.to } + listOfNotNull(selectedDiagonal))
    val dragEnd by rememberUpdatedState(onVertexDragEnd)
    val canDrag by rememberUpdatedState(canDragVertex)
    val hitObject by rememberUpdatedState(objectAt)
    val tapObject by rememberUpdatedState(onObjectTap)
    val moveObject by rememberUpdatedState(onObjectDragEnd)
    val labelHits = remember { mutableListOf<LabelHit>() }
    val labelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            fontFeatureSettings = "tnum"
        }
    }
    val vertexPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    }

    Canvas(
        modifier.clipToBounds()
            .semantics { contentDescription = "Чертёж потолка" }
            .pointerInput(fitKey) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val gestureSize = Size(size.width.toFloat(), size.height.toFloat())
                    val initialProjection = frame.project(gestureSize, density, camera)
                    val geometry = gestureGeometry
                    val downInWorld = initialProjection.toWorld(down.position)
                    val labelHit = if (geometry.selectable) labelHits.asReversed().firstOrNull { it.bounds.contains(down.position) } else null
                    val objectId = if (geometry.selectable && labelHit == null) hitObject(downInWorld, 15.0 * density / initialProjection.pxPerCm) else null
                    val hit = if (geometry.selectable) {
                        labelHit?.hit ?: drawingGeometryHit(geometry.vertices.map(initialProjection::toScreen), geometry.closed,
                            down.position, density, selectableVertices, sampledEdges, visibleDiagonals)
                    } else {
                        SketchHit.Blank
                    }
                    if (labelHit != null || objectId != null || hit !is SketchHit.Vertex) nonVertexInteraction()
                    val draggedIndex = (hit as? SketchHit.Vertex)?.index?.takeIf {
                        dragEnd != null && objectId == null && labelHit == null && canDrag(it)
                    }
                    val originalPoint = draggedIndex?.let { geometry.vertices[it] }
                    var moved = false
                    var multitouch = false
                    down.consume()
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            // awaitEachGesture drains pointers when another handler consumes the event.
                            if (event.changes.any { it.isConsumed }) break
                            val pointer = event.changes.firstOrNull { it.id == down.id }
                            val activeCount = event.changes.count { it.pressed }
                            if (activeCount > 1) {
                                if (!multitouch) nonVertexInteraction()
                                multitouch = true
                                preview = null
                            }
                            if (activeCount == 0) {
                                if (!multitouch && pointer != null) {
                                    if (moved && objectId != null) {
                                        moveObject(objectId, initialProjection.toWorld(pointer.position) - downInWorld)
                                    } else if (moved && originalPoint != null) {
                                        val end = originalPoint + (initialProjection.toWorld(pointer.position) - downInWorld)
                                        dragEnd?.invoke(draggedIndex, end)
                                    } else if (!moved && objectId != null) {
                                        tapObject(objectId)
                                    } else if (!moved) {
                                        when (hit) {
                                            is SketchHit.Vertex -> vertexTap(hit.index)
                                            is SketchHit.Side -> sideTap(hit.index)
                                            is SketchHit.Diagonal -> diagonalTap(hit.from, hit.to)
                                            SketchHit.Blank -> blankTap(initialProjection.toWorld(pointer.position))
                                        }
                                    }
                                    pointer.consume()
                                }
                                break
                            }

                            if (multitouch) {
                                val center = event.calculateCentroid(useCurrent = false)
                                if (center != Offset.Unspecified) {
                                    camera = camera.transform(center, event.calculatePan(), event.calculateZoom(), gestureSize)
                                }
                            } else if (pointer != null && pointer.pressed) {
                                val displacement = pointer.position - down.position
                                val wasMoved = moved
                                moved = moved || displacement.getDistance() > viewConfiguration.touchSlop
                                if (moved && !wasMoved) nonVertexInteraction()
                                if (moved) {
                                    if (originalPoint != null) {
                                        val target = originalPoint + (initialProjection.toWorld(pointer.position) - downInWorld)
                                        preview = VertexPreview(draggedIndex, target)
                                    } else if (objectId == null && hit !is SketchHit.Vertex) {
                                        val pan = if (wasMoved) pointer.position - pointer.previousPosition else displacement
                                        camera = camera.copy(pan = camera.pan + pan)
                                    }
                                }
                            } else {
                                break
                            }
                            event.changes.forEach { it.consume() }
                        }
                    } finally {
                        preview = null
                    }
                }
            }
    ) {
        val projection = frame.project(size, density, camera)
        val currentPreview = preview
        val world = if (currentPreview == null) vertices else vertices.mapIndexed { index, point ->
            if (index == currentPreview.index) currentPreview.position else point
        }
        val screen = world.map(projection::toScreen)
        val isClosed = closed && screen.size >= 3
        val dash = PathEffect.dashPathEffect(floatArrayOf(10f * density, 6f * density))
        val dashDot = PathEffect.dashPathEffect(floatArrayOf(12f * density, 4f * density, 2f * density, 4f * density))
        val dots = PathEffect.dashPathEffect(floatArrayOf(1f * density, 4f * density))
        val labels = mutableListOf<DrawingLabel>()
        val obstacles = mutableListOf<Rect>()
        val lines = mutableListOf<LabelLine>()
        labelHits.clear()
        fun addLines(points: List<Offset>, loop: Boolean) {
            val count = if (loop && points.size >= 3) points.size else (points.size - 1).coerceAtLeast(0)
            for (index in 0 until count) lines += LabelLine(points[index], points[(index + 1) % points.size])
        }
        addLines(screen, isClosed)
        fun pathPoints(contour: SketchCanvasPath): List<Offset> {
            val points = contour.vertices.map(projection::toScreen)
            val inward = contour.inward ?: return points
            val origin = contour.vertices.firstOrNull() ?: return points
            val normal = (projection.toScreen(origin + inward) - projection.toScreen(origin)).unit()
            val shift = contourLightInsetPx((contour.wallOffsetCm * projection.pxPerCm).toFloat(), 8f * density)
            return points.map { it + normal * shift }
        }
        extraContours.forEach { addLines(pathPoints(it), it.closed) }
        drawRect(colors.paper)
        if (screen.isEmpty() && extraContours.isEmpty() && objects.isEmpty() && !emptyHint.isNullOrBlank()) {
            labels += DrawingLabel(emptyHint, listOf(center), colors.ink, 14, LabelPriority.Dimension)
        }
        if (isClosed) drawPath(sketchPath(screen, closed = true), colors.areaFill)
        drawSketchGrid(projection, colors, labels)

        extraContours.forEach { contour ->
            if (contour.vertices.size < 2) return@forEach
            val path = sketchPath(pathPoints(contour), contour.closed)
            val color = when (contour.style) {
                SketchCanvasPathStyle.Contour -> colors.outline.copy(alpha = 0.72f)
                SketchCanvasPathStyle.Cutout -> colors.outline
                SketchCanvasPathStyle.Seam -> colors.seam
                SketchCanvasPathStyle.Object -> colors.objectInk
                SketchCanvasPathStyle.ContourLight -> Color(0xFFFFB74D)
                SketchCanvasPathStyle.Guide -> colors.guide
            }
            if (contour.style == SketchCanvasPathStyle.Cutout) drawPath(path, colors.paper)
            val effect = when (contour.style) {
                SketchCanvasPathStyle.Object, SketchCanvasPathStyle.ContourLight -> null
                SketchCanvasPathStyle.Seam -> dots
                SketchCanvasPathStyle.Guide -> PathEffect.dashPathEffect(floatArrayOf(2f * density, 4f * density))
                else -> dash
            }
            drawPath(path, color, style = Stroke((if (contour.style == SketchCanvasPathStyle.ContourLight) 3f else 1.6f) * density, cap = StrokeCap.Round, pathEffect = effect))
        }
        referenceMarks.forEach { mark ->
            val a = projection.toScreen(mark.center)
            val b = projection.toScreen(mark.foot)
            if ((b - a).getDistance() > 2f) {
                drawLine(colors.focus, a, b, 1.3f * density, pathEffect = dashDot)
            }
            val outward = if ((b - a).getDistance() > 2f) (b - a).normal() else Offset(0f, -1f)
            drawDimension(a, b, outward, mark.center.dist(mark.foot), true, false, colors, missingMeasurementColor, labels, null)
        }
        if (screen.size >= 2) {
            drawPath(
                path = sketchPath(screen, isClosed),
                color = colors.outline,
                style = Stroke(2.2f * density, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = if (isClosed) null else dash)
            )
        }

        fun drawDiagonal(from: Int, to: Int, length: Double?, selected: Boolean) {
            val a = screen.getOrNull(from) ?: return
            val b = screen.getOrNull(to) ?: return
            if (a == b) return
            val color = if (selected) colors.focus else colors.diagonal
            drawLine(color, a, b, (if (selected) 3.2f else 1.35f) * density, pathEffect = dash)
            lines += LabelLine(a, b)
            if (showDimensions) {
                drawDimension(a, b, (b - a).normal(), length ?: world[from].dist(world[to]),
                    length != null, selected, colors, missingMeasurementColor, labels, SketchHit.Diagonal(from, to))
            }
        }
        fun Diagonal.matches(pair: Pair<Int, Int>) =
            from == pair.first && to == pair.second || from == pair.second && to == pair.first

        diagonals.forEach { diagonal ->
            if (selectedDiagonal == null || !diagonal.matches(selectedDiagonal)) {
                drawDiagonal(diagonal.from, diagonal.to, diagonal.lengthCm, selected = false)
            }
        }
        selectedDiagonal?.let { (from, to) ->
            drawDiagonal(from, to, diagonals.firstOrNull { it.matches(from to to) }?.lengthCm, selected = true)
        }

        val winding = signedArea(screen)
        val edgeCount = if (isClosed) screen.size else (screen.size - 1).coerceAtLeast(0)
        for (index in 0 until edgeCount) {
            val next = (index + 1) % screen.size
            val a = screen[index]
            val b = screen[next]
            val selected = index == selectedSide
            if (selected) drawLine(colors.focus, a, b, 4f * density, cap = StrokeCap.Round)
            if (showDimensions && index !in curvedEdges && (b - a).getDistance() > 1f) {
                val measured = sides.getOrNull(index)
                val length = measured ?: world[index].dist(world[next])
                val outward = (b - a).normal() * if (winding >= 0 || !isClosed) -1f else 1f
                drawDimension(a, b, outward, length, measured != null, selected, colors, missingMeasurementColor, labels, SketchHit.Side(index), index in profileSides)
            }
        }

        if (showAngles) {
            for (index in screen.indices) {
                if (!isClosed && (index == 0 || index == screen.lastIndex)) continue
                val enteredAngle = measuredAngles[index]
                val joint = jointTangents[index]
                val angle = if (joint != null) {
                    screenJoint(screen, index, joint)
                } else {
                    if (index in curvedEdges || (index + screen.size - 1) % screen.size in curvedEdges) continue
                    screenAngle(screen, index, winding, isClosed)
                } ?: continue
                drawAngle(screen[index], angle, enteredAngle ?: angles?.getOrNull(index), enteredAngle != null, index, index == selectedVertex, colors, labels)
            }
        }
        objects.forEach { drawSketchObject(it, projection, colors, labels, obstacles) }
        materialOutlines.forEach { outline ->
            if (outline.vertices.size >= 2) {
                val path = sketchPath(outline.vertices.map(projection::toScreen), outline.closed)
                drawPath(path, colors.focus, style = Stroke(3f * density))
            }
        }
        screen.forEachIndexed { index, point ->
            val name = vertexNames[index] ?: return@forEachIndexed
            val selected = index == selectedVertex || index == currentPreview?.index
            val color = if (selected) colors.focus else colors.outline
            val radius = 17.25f * density
            val innerRadius = 12.85f * density
            if (selected) drawCircle(colors.focus.copy(alpha = 0.18f), 22f * density, point)
            drawCircle(color, radius, point)
            drawCircle(colors.paper, innerRadius, point)
            vertexPaint.color = colors.ink.toArgb()
            vertexPaint.typeface = semibold
            vertexPaint.textSize = 13.sp.toPx()
            val textWidth = vertexPaint.measureText(name)
            val textHeight = vertexPaint.descent() - vertexPaint.ascent()
            val textLimit = innerRadius * 1.6f
            vertexPaint.textSize *= minOf(1f, textLimit / textWidth.coerceAtLeast(1f), textLimit / textHeight.coerceAtLeast(1f))
            val baseline = point.y - (vertexPaint.ascent() + vertexPaint.descent()) / 2f
            drawContext.canvas.nativeCanvas.drawText(name, point.x, baseline, vertexPaint)
            val dot = 2f * (radius + density)
            obstacles += drawingLabelBounds(point, Size(dot, dot))
        }
        drawSketchLabels(labels, obstacles, lines, labelHits, labelPaint, colors.paper, regular, semibold)
    }
}

private data class GestureGeometry(val vertices: List<Vec2>, val closed: Boolean, val selectable: Boolean)
private data class VertexPreview(val index: Int, val position: Vec2)

private data class SketchCamera(val zoom: Float = 1f, val pan: Offset = Offset.Zero) {
    fun transform(centroid: Offset, delta: Offset, zoomFactor: Float, size: Size): SketchCamera {
        val targetZoom = (zoom * zoomFactor).coerceIn(0.25f, 24f)
        val shiftFromCenter = centroid - Offset(size.width / 2f, size.height / 2f)
        // Keep the world point under the gesture centroid stationary as magnification changes.
        val targetPan = shiftFromCenter + delta - (shiftFromCenter - pan) * (targetZoom / zoom)
        return SketchCamera(targetZoom, targetPan)
    }
}

private data class SketchFrame(val center: Vec2, val widthCm: Double, val heightCm: Double) {
    fun project(size: Size, density: Float, camera: SketchCamera): SketchProjection {
        val padding = minOf(50f * density, minOf(size.width, size.height) * 0.18f)
        val availableWidth = (size.width - 2f * padding).coerceAtLeast(1f)
        val availableHeight = (size.height - 2f * padding).coerceAtLeast(1f)
        val scale = minOf(availableWidth / widthCm, availableHeight / heightCm).toFloat() * camera.zoom
        return SketchProjection(center, Offset(size.width / 2f, size.height / 2f) + camera.pan, scale)
    }

    companion object {
        fun from(points: List<Vec2>): SketchFrame {
            if (points.isEmpty()) return SketchFrame(Vec2(0.0, 0.0), 640.0, 480.0)
            val minX = points.minOf { it.x }
            val maxX = points.maxOf { it.x }
            val minY = points.minOf { it.y }
            val maxY = points.maxOf { it.y }
            val minSpan = if (points.size == 1) 300.0 else 80.0
            return SketchFrame(
                center = Vec2(minX + (maxX - minX) / 2, minY + (maxY - minY) / 2),
                widthCm = (maxX - minX).coerceAtLeast(minSpan),
                heightCm = (maxY - minY).coerceAtLeast(minSpan)
            )
        }
    }
}

private data class SketchProjection(val worldCenter: Vec2, val screenCenter: Offset, val pxPerCm: Float) {
    fun toScreen(point: Vec2): Offset = screenCenter + Offset(
        ((point.x - worldCenter.x) * pxPerCm).toFloat(),
        ((worldCenter.y - point.y) * pxPerCm).toFloat()
    )

    fun toWorld(point: Offset): Vec2 = Vec2(
        worldCenter.x + (point.x - screenCenter.x).toDouble() / pxPerCm,
        worldCenter.y - (point.y - screenCenter.y).toDouble() / pxPerCm
    )
}

internal sealed interface SketchHit {
    data class Vertex(val index: Int) : SketchHit
    data class Side(val index: Int) : SketchHit
    data class Diagonal(val from: Int, val to: Int) : SketchHit
    object Blank : SketchHit
}
private data class LabelHit(val bounds: Rect, val hit: SketchHit)

internal fun drawingGeometryHit(
    screen: List<Offset>,
    closed: Boolean,
    touch: Offset,
    density: Float,
    selectableVertices: Set<Int>,
    sampledEdges: Set<Int>,
    diagonals: List<Pair<Int, Int>>,
): SketchHit {
    val nearestVertex = screen.indices.filter { it in selectableVertices }.minByOrNull { (screen[it] - touch).getDistanceSquared() }
    if (nearestVertex != null && (screen[nearestVertex] - touch).getDistance() <= 20f * density) {
        return SketchHit.Vertex(nearestVertex)
    }
    var bestDistance = 13f * density
    var nearestSide: Int? = null
    val edgeCount = if (closed && screen.size >= 3) screen.size else screen.size - 1
    for (index in 0 until edgeCount) {
        if (index in sampledEdges) continue
        val distance = segmentDistance(touch, screen[index], screen[(index + 1) % screen.size])
        if (distance < bestDistance) {
            bestDistance = distance
            nearestSide = index
        }
    }
    if (nearestSide != null) return SketchHit.Side(nearestSide)
    var nearestDiagonal: Pair<Int, Int>? = null
    bestDistance = 13f * density
    for ((from, to) in diagonals) {
        if (from !in screen.indices || to !in screen.indices || from == to) continue
        val distance = segmentDistance(touch, screen[from], screen[to])
        if (distance <= bestDistance) {
            bestDistance = distance
            nearestDiagonal = from to to
        }
    }
    return nearestDiagonal?.let { SketchHit.Diagonal(it.first, it.second) } ?: SketchHit.Blank
}

private fun segmentDistance(point: Offset, start: Offset, end: Offset): Float {
    val edge = end - start
    val lengthSquared = edge.getDistanceSquared()
    if (lengthSquared < 0.0001f) return (point - start).getDistance()
    val delta = point - start
    val fraction = ((edge.x * delta.x + edge.y * delta.y) / lengthSquared).coerceIn(0f, 1f)
    return (point - (start + edge * fraction)).getDistance()
}

private fun sketchPath(points: List<Offset>, closed: Boolean): Path = Path().apply {
    moveTo(points.first().x, points.first().y)
    for (index in 1 until points.size) lineTo(points[index].x, points[index].y)
    if (closed) close()
}

private fun DrawScope.drawSketchGrid(projection: SketchProjection, colors: CanvasColors, labels: MutableList<DrawingLabel>) {
    val desiredStep = 34f * density / projection.pxPerCm
    val decade = 10.0.pow(floor(log10(desiredStep.toDouble())))
    val step = listOf(1.0, 2.0, 5.0, 10.0).first { it * decade >= desiredStep } * decade
    val upperLeft = projection.toWorld(Offset.Zero)
    val lowerRight = projection.toWorld(Offset(size.width, size.height))
    fun gridColor(index: Long): Color = when {
        index == 0L -> colors.ink.copy(alpha = 0.22f)
        index % 5L == 0L -> colors.gridMajor
        else -> colors.grid
    }
    for (index in ceil(upperLeft.x / step).toLong()..floor(lowerRight.x / step).toLong()) {
        val x = projection.toScreen(Vec2(index * step, 0.0)).x
        drawLine(gridColor(index), Offset(x, 0f), Offset(x, size.height), 1f)
    }
    for (index in ceil(lowerRight.y / step).toLong()..floor(upperLeft.y / step).toLong()) {
        val y = projection.toScreen(Vec2(0.0, index * step)).y
        drawLine(gridColor(index), Offset(0f, y), Offset(size.width, y), 1f)
    }
    val label = if (step >= 100.0) "${fmt(step / 100.0)} м" else "${fmt(step)} см"
    val start = Offset(14f * density, size.height - 15f * density)
    val end = start + Offset((step * projection.pxPerCm).toFloat(), 0f)
    if (start.y < 24f * density || end.x > size.width - 12f * density) return
    drawLine(colors.ink, start, end, density)
    val tick = Offset(0f, 3f * density)
    drawLine(colors.ink, start - tick, start + tick, density)
    drawLine(colors.ink, end - tick, end + tick, density)
    labels += DrawingLabel(label, listOf((start + end) / 2f - Offset(0f, 13f * density)), colors.ink, 11, LabelPriority.Scale)
}

private fun DrawScope.drawDimension(
    a: Offset,
    b: Offset,
    outward: Offset,
    length: Double,
    measured: Boolean,
    selected: Boolean,
    colors: CanvasColors,
    missingMeasurementColor: Color,
    labels: MutableList<DrawingLabel>,
    hit: SketchHit?,
    hasProfile: Boolean = false,
) {
    val color = if (!measured) missingMeasurementColor else if (!selected && hit is SketchHit.Diagonal) colors.diagonal else colors.ink
    val middleOnWall = (a + b) / 2f
    val candidates = dimensionLabelCandidates(middleOnWall, outward, density)
    labels += DrawingLabel("${fmt(length)} см", candidates, color, if (selected) 15 else 13,
        if (selected) LabelPriority.Active else LabelPriority.Dimension, bold = selected, leaderAnchor = middleOnWall,
        hit = hit, hasProfile = hasProfile,
        background = if (measured) null else missingMeasurementColor.copy(alpha = 0.18f).compositeOver(colors.paper),
        outline = if (!measured) missingMeasurementColor
            else (if (selected) colors.focus else colors.dimensionLine).copy(alpha = 0.48f))
}

private data class SketchAngle(val start: Float, val sweep: Float, val radiusLimit: Float)

/**
 * Sector for a measured straight-to-arc joint. The rays come from the same tangents that
 * produced the reported angle, so the drawing and the number cannot disagree.
 */
private fun screenJoint(points: List<Offset>, index: Int, joint: Pair<Vec2, Vec2>): SketchAngle? {
    val n = points.size
    val back = points[(index + n - 1) % n] - points[index]
    val forward = points[(index + 1) % n] - points[index]
    val shortestEdge = minOf(back.getDistance(), forward.getDistance())
    if (shortestEdge <= 1f) return null
    val sector = jointSectorScreen(joint.first, joint.second) ?: return null
    return SketchAngle(sector.first, sector.second, shortestEdge * 0.38f)
}

private fun screenAngle(points: List<Offset>, index: Int, winding: Double, closed: Boolean): SketchAngle? {
    val point = points[index]
    val back = points[(index + points.size - 1) % points.size] - point
    val forward = points[(index + 1) % points.size] - point
    val shortestEdge = minOf(back.getDistance(), forward.getDistance())
    if (shortestEdge <= 1f) return null
    val start = Math.toDegrees(atan2(back.y.toDouble(), back.x.toDouble())).toFloat()
    val end = Math.toDegrees(atan2(forward.y.toDouble(), forward.x.toDouble())).toFloat()
    val clockwise = (end - start + 360f) % 360f
    val sweep = if (closed) {
        if (winding >= 0) clockwise - 360f else clockwise
    } else {
        if (clockwise > 180f) clockwise - 360f else clockwise
    }
    return SketchAngle(start, sweep, shortestEdge * 0.38f)
}

private fun DrawScope.drawAngle(
    point: Offset,
    angle: SketchAngle,
    measured: Double?,
    hasMeasured: Boolean,
    index: Int,
    selected: Boolean,
    colors: CanvasColors,
    labels: MutableList<DrawingLabel>,
) {
    val radius = minOf(22f * density, angle.radiusLimit)
    if (radius < 7f * density) return
    val color = if (selected) colors.focus else colors.dimensionLine
    drawArc(
        color = color.copy(alpha = if (selected) .95f else .66f),
        startAngle = angle.start,
        sweepAngle = angle.sweep,
        useCenter = false,
        topLeft = point - Offset(radius, radius),
        size = Size(2f * radius, 2f * radius),
        style = Stroke((if (selected) 2f else 1f) * density)
    )
    val middle = (angle.start + angle.sweep / 2f) * PI / 180.0
    val labelRadius = if (hasMeasured) 60f * density else radius + 13f * density
    val offset = Offset((cos(middle) * labelRadius).toFloat(), (sin(middle) * labelRadius).toFloat())
    val value = measured ?: abs(angle.sweep).toDouble()
    val candidates = if (hasMeasured) dimensionLabelCandidates(point, offset.unit(), density)
        else listOf(point + offset, point + offset * 1.25f, point + offset * 1.5f)
    val angleText = if (hasMeasured) fmt(value) else value.roundToInt().toString()
    labels += DrawingLabel("$angleText°", candidates, colors.ink, if (selected) 15 else 12,
        if (selected) LabelPriority.Active else LabelPriority.Angle, bold = selected,
        leaderAnchor = point.takeIf { hasMeasured }, hit = SketchHit.Vertex(index).takeIf { hasMeasured },
        outline = color.copy(alpha = 0.48f))
}

private fun signedArea(points: List<Offset>): Double {
    if (points.size < 3) return 0.0
    // Translate to a vertex to keep the winding independent of the viewport pan.
    val origin = points[0]
    return (1 until points.lastIndex).sumOf { i ->
        val a = points[i] - origin
        val b = points[i + 1] - origin
        a.x.toDouble() * b.y - a.y.toDouble() * b.x
    }
}

private fun DrawScope.drawSketchObject(
    item: SketchCanvasObject,
    projection: SketchProjection,
    colors: CanvasColors,
    labels: MutableList<DrawingLabel>,
    obstacles: MutableList<Rect>,
) {
    val point = projection.toScreen(item.position)
    val radius = maxOf(6f * density, ((item.diameterCm ?: 0.0) * projection.pxPerCm / 2).toFloat())
    val width = 1.4f * density
    val stroke = Stroke(width)
    if (item.style != SketchCanvasObjectStyle.Note) {
        val extent = if (item.style == SketchCanvasObjectStyle.Vent) radius * 1.42f else radius
        val clearance = (extent + 2f * density) * 2f
        obstacles += drawingLabelBounds(point, Size(clearance, clearance))
    }
    when (item.style) {
        SketchCanvasObjectStyle.Mark -> {
            drawCircle(colors.paper, radius, point)
            drawCircle(colors.objectInk, radius, point, style = stroke)
            drawCircle(colors.objectInk, 2f * density, point)
        }
        SketchCanvasObjectStyle.Light -> {
            drawCircle(colors.paper, radius, point)
            drawCircle(colors.objectInk, radius, point, style = stroke)
            drawCircle(colors.objectInk, radius * 0.38f, point, style = stroke)
        }
        SketchCanvasObjectStyle.Fixture -> {
            val axes = item.rotationDeg * PI / 180.0
            val first = Offset(cos(axes).toFloat(), -sin(axes).toFloat()) * radius
            val second = first.normal() * radius
            drawCircle(colors.paper, radius, point)
            drawCircle(colors.objectInk, radius, point, style = stroke)
            drawLine(colors.objectInk, point - first, point + first, width)
            drawLine(colors.objectInk, point - second, point + second, width)
        }
        SketchCanvasObjectStyle.Pipe -> {
            drawCircle(colors.paper, radius, point)
            drawCircle(colors.objectInk, radius, point, style = stroke)
            val slash = Offset(radius * 0.7f, -radius * 0.7f)
            drawLine(colors.objectInk, point - slash, point + slash, width)
        }
        SketchCanvasObjectStyle.Vent -> {
            val rotation = -item.rotationDeg * PI / 180.0
            val u = Offset(cos(rotation).toFloat(), sin(rotation).toFloat()) * radius
            val v = u.normal() * radius
            val box = sketchPath(listOf(point - u - v, point + u - v, point + u + v, point - u + v), closed = true)
            drawPath(box, colors.paper)
            drawPath(box, colors.objectInk, style = stroke)
            for (offset in listOf(-0.5f, 0f, 0.5f)) {
                drawLine(colors.objectInk, point + v * offset - u * 0.6f, point + v * offset + u * 0.6f, width)
            }
        }
        SketchCanvasObjectStyle.Note -> Unit
    }
    if (item.label.isNotBlank()) {
        val offset = Offset(0f, (if (item.style == SketchCanvasObjectStyle.Vent) radius * 1.42f else radius) + 15f * density)
        val alternatives = listOf(point + offset, point - offset, point + offset * 1.7f, point - offset * 1.7f)
        val candidates = if (item.style == SketchCanvasObjectStyle.Note) listOf(point) + alternatives else alternatives
        labels += DrawingLabel(item.label.replace('\n', ' '), candidates, colors.objectInk, 12, LabelPriority.Object)
    }
}

private enum class LabelPriority { Active, Dimension, Object, Angle, Scale }

private data class DrawingLabel(
    val text: String,
    val candidates: List<Offset>,
    val color: Color,
    val sizeSp: Int,
    val priority: LabelPriority,
    val bold: Boolean = false,
    val leaderAnchor: Offset? = null,
    val hit: SketchHit? = null,
    val background: Color? = null,
    val outline: Color? = null,
    val hasProfile: Boolean = false,
)

private fun DrawScope.drawSketchLabels(
    labels: List<DrawingLabel>,
    obstacles: MutableList<Rect>,
    lines: List<LabelLine>,
    hitTargets: MutableList<LabelHit>,
    paint: Paint,
    paper: Color,
    regular: Typeface,
    semibold: Typeface,
) {
    val inset = 2f * density
    val viewport = Rect(inset, inset, size.width - inset, size.height - inset)
    for (label in labels.sortedBy { it.priority }) {
        paint.color = label.color.toArgb()
        paint.textSize = label.sizeSp.sp.toPx()
        paint.typeface = if (label.bold) semibold else regular
        val textWidth = paint.measureText(label.text)
        val iconWidth = if (label.hasProfile) 18f * density else 0f
        val textHeight = paint.descent() - paint.ascent()
        val badge = if (label.leaderAnchor != null) {
            val height = textHeight + 8f * density
            Size(maxOf(textWidth + 16f * density, height), height)
        }
            else Size(textWidth + 8f * density, textHeight + 2f * density)
        val total = Size(badge.width + iconWidth, badge.height)
        val candidates = label.candidates.map { it + Offset(iconWidth / 2f, 0f) }
        val groupPosition = findDrawingLabelPosition(total, viewport, candidates, obstacles, lines, label.leaderAnchor) ?: continue
        val position = groupPosition - Offset(iconWidth / 2f, 0f)
        val bounds = drawingLabelBounds(position, badge)
        obstacles += drawingLabelBounds(groupPosition, total).inflate(2f * density)
        val anchor = label.leaderAnchor
        if (anchor != null) {
            val faint = label.outline ?: label.color.copy(alpha = 0.32f)
            val corners = CornerRadius(badge.height / 2f)
            drawLine(faint, anchor, roundedLabelEdgeTowards(position, badge, anchor), strokeWidth = density)
            drawRoundRect(label.background ?: paper, topLeft = bounds.topLeft, size = badge, cornerRadius = corners)
            drawRoundRect(faint, topLeft = bounds.topLeft, size = badge, cornerRadius = corners, style = Stroke(width = density))
        } else {
            drawRoundRect(
                color = paper,
                topLeft = bounds.topLeft,
                size = badge,
                cornerRadius = CornerRadius(4f * density)
            )
        }
        label.hit?.let { hitTargets += LabelHit(drawingLabelBounds(groupPosition, total).inflate(4f * density), it) }
        val baseline = position.y - (paint.ascent() + paint.descent()) / 2f
        drawContext.canvas.nativeCanvas.drawText(label.text, position.x, baseline, paint)
        if (label.hasProfile) {
            val left = bounds.right + 4f * density
            val top = position.y - 6f * density
            val stroke = 1.5f * density
            drawLine(label.color, Offset(left, top), Offset(left, top + 12f * density), stroke)
            drawLine(label.color, Offset(left, top + 12f * density), Offset(left + 10f * density, top + 12f * density), stroke)
            drawLine(label.color, Offset(left + 3f * density, top + 4f * density), Offset(left + 10f * density, top + 4f * density), stroke)
            drawLine(label.color, Offset(left + 3f * density, top + 4f * density), Offset(left + 3f * density, top + 9f * density), stroke)
        }
    }
}

private fun Offset.unit(): Offset {
    val distance = getDistance()
    return if (distance > 0.0001f) this / distance else Offset.Zero
}

private fun Offset.normal(): Offset = Offset(-y, x).unit()
