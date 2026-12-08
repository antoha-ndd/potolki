package ru.potolki.draw.ui

import ru.potolki.draw.document.*
import ru.potolki.draw.geometry.*
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin

internal enum class FormAnchor { Corner, Wall, Centre, Source }

internal val wallPositionedKinds = setOf(FormKind.Circle, FormKind.RectHole, FormKind.Ellipse, FormKind.Rectangle)

internal enum class FormKind(
    val title: String, val anchor: FormAnchor,
    val firstLabel: String? = null, val secondLabel: String? = null,
) {
    Round("Скругление", FormAnchor.Corner, "Радиус, см"),
    Chamfer("Срез", FormAnchor.Corner, "По предыдущей стене, см", "По следующей стене, см"),
    Notch("Вырез", FormAnchor.Corner, "По предыдущей стене, см", "По следующей стене, см"),
    Extension("Выступ", FormAnchor.Corner, "По предыдущей стене, см", "По следующей стене, см"),
    Remove("Удалить угол", FormAnchor.Corner),
    AntiLens("АнтиЛинза", FormAnchor.Corner, "Захват по сторонам, см", "Глубина от хорды, см"),
    Arc("Дуга стены", FormAnchor.Wall, "Стрела дуги, см"),
    Point("Добавить точку", FormAnchor.Wall, "От начала стены, см"),
    Shift("Сдвиг стены", FormAnchor.Wall, "Смещение внутрь (+) или наружу (−), см"),
    Kraab("ЕвроKraab", FormAnchor.Wall, "Поправка для раскроя, см"),
    RectHole("Вырез прямоугольный", FormAnchor.Centre, "Ширина, см", "Высота, см"),
    Circle("Вырез круглый", FormAnchor.Centre, "Диаметр, см"),
    Ellipse("Вырез эллиптический", FormAnchor.Centre, "Ширина, см", "Высота, см"),
    PolygonHole("Вырез многоугольный", FormAnchor.Source),
    Rectangle("Отдельный прямоугольник", FormAnchor.Centre, "Ширина, см", "Высота, см"),
    Level("Уровень", FormAnchor.Corner, "Высота перепада, см"),
    Combine("Плюс потолок", FormAnchor.Source),
}

internal data class FormInput(
    val kind: FormKind, val index: Int, val end: Int,
    val first: String, val second: String, val x: String, val y: String,
    val sourceId: String? = null, val angle: String = "0",
    val wallDistance1: String = "", val wallDistance2: String = "",
) {
    fun withStartVertex(vertex: Int) = copy(index = vertex,
        end = if (kind == FormKind.Level && end == vertex) index else end)
}

internal class FormEditing(
    val origin: DrawingHistory, val contour: DrawingContour, private val ready: Boolean,
    val sources: List<DrawingDocument>,
    private val workingDocument: DrawingDocument = origin.document,
    private val existingId: String? = null,
    val editedContour: ContourChange? = null,
    private val preserveAllMeasurements: Boolean = false,
    val openedLine: List<Int> = emptyList(),
) {
    private val doc = workingDocument
    private val points = contour.vertices
    private val holes = doc.contours.filter { it.isCutout }.map { it.vertices }
    private val id = existingId ?: UUID.randomUUID().toString()
    val names = contour.constructionVertexNames
    private val walls = points.indices.filterNot { it in contour.curvedEdges }
    private val sourceFits = mutableMapOf<String, DrawingMeasurements>()

    fun withMaterials(document: DrawingDocument): FormEditing = FormEditing(
        origin = origin.edit(origin.document.copy(cutSpec = document.cutSpec)), contour = contour, ready = ready,
        sources = sources, workingDocument = workingDocument.copy(cutSpec = document.cutSpec), existingId = id,
        editedContour = editedContour, preserveAllMeasurements = preserveAllMeasurements, openedLine = openedLine,
    )

    private fun fittedSource(source: DrawingDocument) = sourceFits.getOrPut(source.id) {
        drawingMeasurements(source.base, emptyList())
    }

    fun anchors(kind: FormKind): List<Int> = if (kind.anchor == FormAnchor.Wall) walls else names.keys.toList()

    fun previewLine(input: FormInput, outline: DrawingContour): List<Int> {
        if (!hasRequiredAnchors(input) || outline.vertices.size < 2) return emptyList()
        val index = input.index
        val added = outline.vertices.size - points.size
        val end = when (input.kind) {
            FormKind.Round, FormKind.Chamfer, FormKind.Notch, FormKind.Extension, FormKind.AntiLens -> index + added
            FormKind.Arc -> index + added + 1
            FormKind.Point -> index + 2
            FormKind.Shift -> index + 1
            FormKind.Remove -> {
                val side = vertexRemoval(contour, index).joinedSide ?: return emptyList()
                return listOf(side, (side + 1) % outline.vertices.size)
            }
            else -> return emptyList()
        }
        return (index..end).map { it % outline.vertices.size }
    }

    fun hasRequiredAnchors(input: FormInput): Boolean = when (input.kind.anchor) {
        FormAnchor.Corner -> input.index in names &&
            (input.kind != FormKind.Level || (input.end in names && input.end != input.index))
        FormAnchor.Wall -> input.index in walls
        FormAnchor.Centre -> input.kind !in wallPositionedKinds || (input.index in walls && input.end in walls && input.index != input.end)
        FormAnchor.Source -> true
    }

    fun newInput(kind: FormKind): FormInput = initial(kind).let {
        if (kind.anchor == FormAnchor.Corner || kind.anchor == FormAnchor.Wall || kind in wallPositionedKinds)
            it.copy(index = -1, end = -1, wallDistance1 = "", wallDistance2 = "") else it
    }

    fun initial(kind: FormKind, vertex: Int? = null, edge: Int? = null): FormInput {
        val anchors = anchors(kind)
        val index = (if (kind.anchor == FormAnchor.Wall) edge else vertex)?.takeIf { it in anchors }
            ?: anchors.firstOrNull() ?: -1
        val end = anchors.getOrNull(2)?.takeIf { it != index } ?: anchors.firstOrNull { it != index } ?: -1
        val left = points.minOf { it.x }
        val bottom = points.minOf { it.y }
        val w = points.maxOf { it.x } - left
        val h = points.maxOf { it.y } - bottom
        val localSize = if (index >= 0 && kind.anchor in listOf(FormAnchor.Corner, FormAnchor.Wall)) {
            val next = points[index].dist(points[(index + 1) % points.size])
            if (kind.anchor == FormAnchor.Wall) next else minOf(next, points[index].dist(points[(index + points.lastIndex) % points.size]))
        } else minOf(w, h)
        val size = minOf(if (kind == FormKind.AntiLens) 50.0 else 20.0, localSize / 4)
        val input = FormInput(kind, index, end, if (kind == FormKind.Kraab) "0" else size.fieldText(),
            (if (kind == FormKind.AntiLens) size / 5 else size).fieldText(),
            (left + w / 2).fieldText(), (bottom + h / 2).fieldText())
        if (kind.anchor == FormAnchor.Source) {
            return selectSource(input, sources.firstOrNull { fittedSource(it).ready } ?: sources.firstOrNull())
        }
        if (kind.anchor == FormAnchor.Centre && kind != FormKind.Rectangle) {
            // Try the centre first, then free positions around it for concave rooms and existing holes.
            for (fy in listOf(.5, .25, .75, .125, .875)) for (fx in listOf(.5, .25, .75, .125, .875)) {
                val candidate = input.copy(x = (left + w * fx).fieldText(), y = (bottom + h * fy).fieldText())
                try {
                    val prepared = withReferenceWalls(candidate)
                    cutout(prepared, size, size)
                    return prepared
                } catch (_: IllegalArgumentException) {
                    // Another position may fit this cutout.
                }
            }
        }
        return withReferenceWalls(input)
    }

    fun placeOnCanvas(input: FormInput, point: Vec2): FormInput {
        val offset = if (input.kind.anchor == FormAnchor.Source) point - points.first() else point
        return input.copy(x = offset.x.fieldText(), y = offset.y.fieldText())
    }

    fun selectReferenceWall(input: FormInput, index: Int, second: Boolean): FormInput {
        val wall = contour.objectWalls().firstOrNull { it.index == index } ?: return input
        val center = runCatching { resolvedCenter(input) }.getOrElse { input.position() }
        val distance = wall.offset(center).coerceAtLeast(0.0).fieldText()
        return if (second) input.copy(end = index, wallDistance2 = distance)
        else input.copy(index = index, wallDistance1 = distance)
    }

    fun withReferenceWalls(input: FormInput, preferred: List<Int> = emptyList()): FormInput {
        if (input.kind !in wallPositionedKinds) return input
        val center = input.position()
        val sides = contour.objectWalls().sortedBy { it.distance(center) }
        val first = sides.firstOrNull { it.index == preferred.getOrNull(0) } ?: sides.firstOrNull()
            ?: return input.copy(index = -1, end = -1)
        val second = sides.firstOrNull { it.index == preferred.getOrNull(1) && wallsHaveUsableAngle(first, it) }
            ?: sides.firstOrNull { wallsHaveUsableAngle(first, it) }
            ?: return input.copy(index = first.index, end = -1)
        return input.copy(index = first.index, end = second.index,
            wallDistance1 = first.offset(center).coerceAtLeast(0.0).fieldText(),
            wallDistance2 = second.offset(center).coerceAtLeast(0.0).fieldText())
    }

    private fun resolvedCenter(input: FormInput): Vec2 {
        if (input.kind !in wallPositionedKinds) return input.position()
        val sides = contour.objectWalls()
        val first = requireNotNull(sides.firstOrNull { it.index == input.index }) { "Выберите первую стену" }
        val second = requireNotNull(sides.firstOrNull { it.index == input.end }) { "Выберите вторую стену" }
        return centerFromWalls(first, input.wallDistance1.formNumber("Расстояние до первой стены"),
            second, input.wallDistance2.formNumber("Расстояние до второй стены"))
    }

    fun canvasPosition(input: FormInput): Vec2? {
        val x = input.x.fieldNumberOrNull() ?: return null
        val y = input.y.fieldNumberOrNull() ?: return null
        val position = Vec2(x, y)
        return if (input.kind.anchor == FormAnchor.Source) points.first() + position else position
    }

    fun selectSource(input: FormInput, source: DrawingDocument?): FormInput {
        val sourcePoints = source?.let { fittedSource(it).contour?.vertices }?.takeIf { it.isNotEmpty() }
            ?: return input.copy(sourceId = null, x = "0", y = "0")
        val minX = points.minOf { it.x }
        val maxX = points.maxOf { it.x }
        val sourceMinX = sourcePoints.minOf { it.x }
        val dx = if (input.kind == FormKind.Combine) maxX - sourceMinX else
            (minX + maxX - sourceMinX - sourcePoints.maxOf { it.x }) / 2
        val dy = (points.minOf { it.y } + points.maxOf { it.y } - sourcePoints.minOf { it.y } - sourcePoints.maxOf { it.y }) / 2
        val offset = sourcePoints.first() + Vec2(dx, dy) - points.first()
        return input.copy(sourceId = source.id, x = offset.x.fieldText(), y = offset.y.fieldText(), angle = "0")
    }

    // Rebuild this single addition from its original contour so typing never stacks undo steps.
    fun apply(input: FormInput): DrawingHistory {
        if (!hasRequiredAnchors(input)) return origin
        val kind = input.kind
        val i = input.index
        val a = kind.firstLabel?.let { input.first.formNumber(it) } ?: 0.0
        val b = kind.secondLabel?.let { input.second.formNumber(it) } ?: a
        val next = when (kind) {
            FormKind.Level -> {
                require(input.end in names && input.end != i && a > 0) { "Выберите разные вершины и положительную высоту" }
                doc.copy(levels = doc.levels + DrawingLevel(points[i], points[input.end], a, id))
            }
            FormKind.Kraab -> doc.copy(euroKraabMarks = doc.euroKraabMarks +
                EuroKraabMark(contour.id, i, (i + 1) % points.size, id, a))
            FormKind.Circle, FormKind.RectHole, FormKind.Ellipse -> {
                val vertices = cutout(input, a, b)
                doc.copy(contours = doc.contours + DrawingContour(id = id, name = kind.title, vertices = vertices,
                    closed = true, isCutout = true, curvedEdges = if (kind == FormKind.RectHole) emptySet() else vertices.indices.toSet(),
                    positioningWalls = listOf(input.index, input.end)))
            }
            FormKind.Rectangle -> {
                val offset = resolvedCenter(input) - Vec2(a / 2, b / 2)
                val vertices = DrawingForms.rectangle(a, b).map { it + offset }
                doc.copy(contours = doc.contours + DrawingContour(id = id, name = "Доп. форма", vertices = vertices, closed = true,
                    positioningWalls = listOf(input.index, input.end)))
            }
            FormKind.Combine, FormKind.PolygonHole -> combine(input)
            FormKind.Remove -> removeDrawingVertex(doc, contour, i, title = kind.title)
            else -> {
                val vertices = when (kind) {
                    FormKind.Round -> DrawingForms.editCorner(points, i, DrawingForms.CornerOperation.ROUND, a)
                    FormKind.Chamfer -> DrawingForms.editCorner(points, i, DrawingForms.CornerOperation.CHAMFER, a, b)
                    FormKind.Notch -> DrawingForms.editCorner(points, i, DrawingForms.CornerOperation.NOTCH, a, b)
                    FormKind.Extension -> DrawingForms.editCorner(points, i, DrawingForms.CornerOperation.EXTENSION, a, b)
                    FormKind.Arc -> DrawingForms.bendWall(points, i, a)
                    FormKind.AntiLens -> DrawingForms.antiLens(points, i, a, b)
                    FormKind.Point -> DrawingEdits.insertPoint(points, i, a)
                    FormKind.Shift -> DrawingEdits.shiftWall(points, i, a)
                    else -> error("Ожидалась операция с контуром")
                }
                val added = vertices.size - points.size
                val curves = when (kind) {
                    FormKind.Arc -> (i..i + added).toSet()
                    FormKind.Round, FormKind.AntiLens -> (i until i + added).toSet()
                    else -> emptySet()
                }
                replaceContour(kind, vertices, curves, replacedVertex = i.takeIf { kind.anchor == FormAnchor.Corner })
            }
        }
        val ordered = if (existingId == null) next else next.copy(
            contours = next.contours.sortedBy { item -> origin.document.contours.indexOfFirst { it.id == item.id }.let { if (it < 0) Int.MAX_VALUE else it } },
            levels = next.levels.sortedBy { item -> origin.document.levels.indexOfFirst { it.id == item.id }.let { if (it < 0) Int.MAX_VALUE else it } },
            euroKraabMarks = next.euroKraabMarks.sortedBy { item -> origin.document.euroKraabMarks.indexOfFirst { it.id == item.id }.let { if (it < 0) Int.MAX_VALUE else it } },
        )
        val edited = editedContour
        val current = origin.document.base
        val updated = ordered.base
        val result = if (edited != null && current != null && updated != null) {
            val recorded = if (preserveAllMeasurements) current.copy(
                measuredSides = emptyMap(), measuredAngles = emptyMap(), diagonals = emptyList(), fixedGeometry = true,
            ) else edited.after
            ordered.copy(base = updated.withSubsequentMeasurements(recorded, current))
        } else ordered
        return origin.edit(result)
    }

    private fun cutout(input: FormInput, a: Double, b: Double): List<Vec2> {
        val shape = when (input.kind) {
            FormKind.Circle -> DrawingEdits.CutoutShape.CIRCLE
            FormKind.Ellipse -> DrawingEdits.CutoutShape.ELLIPSE
            else -> DrawingEdits.CutoutShape.RECTANGLE
        }
        return DrawingEdits.placeCutout(points, shape, resolvedCenter(input), a, b, holes)
    }

    private fun combine(input: FormInput): DrawingDocument {
        val source = requireNotNull(sources.find { it.id == input.sourceId }) { "Нужен другой замкнутый потолок в этом заказе" }
        val fit = fittedSource(source)
        require(fit.ready) { "Сначала завершите построение второго потолка" }
        val sketch = requireNotNull(fit.contour)
        require(ready) { "Сначала завершите построение текущего потолка" }
        val angle = Math.toRadians(input.angle.formNumber("Поворот"))
        val anchor = points.first() + input.position()
        val positioned = sketch.vertices.map {
            val p = it - sketch.vertices.first()
            anchor + Vec2(p.x * cos(angle) - p.y * sin(angle), p.x * sin(angle) + p.y * cos(angle))
        }
        if (input.kind == FormKind.PolygonHole) {
            DrawingEdits.validateCutouts(points, holes + listOf(positioned))
            return doc.copy(contours = doc.contours + DrawingContour(id = id, name = source.title, vertices = positioned,
                closed = true, isCutout = true, hasPreliminaryCompensation = sketch.hasPreliminaryCompensation, curvedEdges = sketch.curvedEdges))
        }
        val combined = CeilingUnion.combine(points, positioned)
        return replaceContour(input.kind, combined, carryCurveSegments(positioned, sketch.curvedEdges, combined), sketch.hasPreliminaryCompensation)
    }

    private fun replaceContour(
        kind: FormKind, vertices: List<Vec2>, curves: Set<Int>, preliminary: Boolean = false,
        replacedVertex: Int? = null,
    ): DrawingDocument {
        if (vertices == points) return doc
        DrawingEdits.validateCutouts(vertices, holes)
        val sameOrder = kind == FormKind.Shift
        fun indexOf(point: Vec2) = vertices.indexOfFirst { it.dist(point) <= Vec2.EPS }
        val diagonals = contour.diagonals.mapNotNull { diagonal ->
            if (diagonal.from == replacedVertex || diagonal.to == replacedVertex) return@mapNotNull null
            val start = points.getOrNull(diagonal.from) ?: return@mapNotNull null
            val end = points.getOrNull(diagonal.to) ?: return@mapNotNull null
            val from = indexOf(start)
            val to = indexOf(end)
            if (from < 0 || to < 0 || from == to || kotlin.math.abs(from - to) in listOf(1, vertices.lastIndex)) null
            else diagonal.copy(from = from, to = to)
        }
        val modified = DrawingContour(id = id, vertices = vertices, closed = true, fixedGeometry = true,
            diagonals = diagonals,
            measuredSides = vertices.indices.associateWith { vertices[it].dist(vertices[(it + 1) % vertices.size]) },
            curvedEdges = curves + if (sameOrder) contour.curvedEdges else carryCurveSegments(points, contour.curvedEdges, vertices),
            hasPreliminaryCompensation = contour.hasPreliminaryCompensation || kind == FormKind.AntiLens || preliminary)
        val retainedSides = modified.measuredSides.toMutableMap()
        val unconfirmedSides = vertices.indices.filterTo(mutableSetOf()) { index ->
            if (index in modified.curvedEdges) return@filterTo false
            val from = vertices[index]
            val to = vertices[(index + 1) % vertices.size]
            val previous = points.indices.firstOrNull { old ->
                points[old].dist(from) < 1e-6 && points[(old + 1) % points.size].dist(to) < 1e-6
            }
            if (previous != null && previous !in contour.unconfirmedSides) {
                contour.measuredSides[previous]?.let { retainedSides[index] = it }
            }
            previous == null || previous !in contour.measuredSides || previous in contour.unconfirmedSides
        }
        val measuredAngles = contour.measuredAngles.mapNotNull { (index, angle) ->
            if (index == replacedVertex || !contour.isCorner(index)) return@mapNotNull null
            val point = points[index]
            val mapped = indexOf(point)
            if (!modified.isCorner(mapped)) return@mapNotNull null
            val previous = (points[(index + points.lastIndex) % points.size] - point).normalized()
            val next = (points[(index + 1) % points.size] - point).normalized()
            val newPrevious = (vertices[(mapped + vertices.lastIndex) % vertices.size] - point).normalized()
            val newNext = (vertices[(mapped + 1) % vertices.size] - point).normalized()
            if (previous.dist(newPrevious) > 1e-6 || next.dist(newNext) > 1e-6) null else mapped to angle
        }.toMap()
        val unconfirmedAngles = measuredAngles.keys.filterTo(mutableSetOf()) { index ->
            val previous = points.indexOfFirst { it.dist(vertices[index]) < 1e-6 }
            previous in contour.unconfirmedAngles
        }
        return doc.withContourEdit(kind.title, contour, modified.copy(measuredSides = retainedSides, measuredAngles = measuredAngles,
            unconfirmedSides = unconfirmedSides, unconfirmedAngles = unconfirmedAngles), sameVertexOrder = sameOrder)
    }
}

private fun String.fieldNumberOrNull() = trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

private fun String.formNumber(label: String) = requireNotNull(fieldNumberOrNull()) {
    "Введите число в поле «$label»"
}

private fun FormInput.position() = Vec2(x.formNumber("X"), y.formNumber("Y"))
