package ru.potolki.draw.document

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.TextUtils
import ru.potolki.draw.geometry.ObjectOutlineKind
import ru.potolki.draw.geometry.Vec2
import ru.potolki.draw.geometry.axisEndpoints
import ru.potolki.draw.geometry.depthCm
import ru.potolki.draw.geometry.fmt
import ru.potolki.draw.geometry.objectWalls
import ru.potolki.draw.geometry.outlineKind
import ru.potolki.draw.geometry.outlineVertices
import ru.potolki.draw.geometry.resolveObjectWall
import ru.potolki.draw.geometry.vertexName
import ru.potolki.draw.geometry.widthCm
import java.io.OutputStream
import kotlin.math.abs
import kotlin.math.min

object DrawingPdfExport {
    fun suggestedFilename(document: DrawingDocument): String {
        val name = document.title.trim().replace(Regex("[\\p{Cntrl}\\\\/:*?\"<>|]"), "_")
            .take(100).trimEnd('.', ' ').ifBlank { "Чертёж потолка" }
        return if (name.endsWith(".pdf", ignoreCase = true)) name else "$name.pdf"
    }

    /** Writes a dimensioned A4 plan. The caller owns [output]. */
    fun write(document: DrawingDocument, vertices: List<Vec2>, output: OutputStream, order: Order? = null, client: Client? = null) {
        val base = requireNotNull(document.base) { "Отсутствует основной контур" }
        require(base.closed && vertices.size >= 3 && vertices.size == base.vertices.size) {
            "Для экспорта нужен замкнутый контур"
        }
        require(vertices.all { it.x.isFinite() && it.y.isFinite() }) { "Некорректные координаты контура" }
        val drawing = base.copy(vertices = vertices)
        val report = Report(document, drawing, order, client)
        val pdf = PdfDocument()
        try {
            report.writePages(pdf)
            pdf.writeTo(output)
        } finally {
            pdf.close()
        }
    }

    private class Report(private val document: DrawingDocument, private val base: DrawingContour, private val order: Order?, private val client: Client?) {
        private val vertexNames = base.constructionVertexNames
        private fun name(index: Int) = vertexNames[index] ?: vertexName(index)
        private val ink = Color.rgb(24, 35, 49)
        private val muted = Color.rgb(66, 85, 107)
        private val accent = Color.rgb(20, 90, 139)
        private val seam = Color.rgb(142, 70, 29)
        private val rule = Color.rgb(207, 218, 229)
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        fun writePages(pdf: PdfDocument) {
            val vertices = base.vertices
            val origin = vertices.first()
            val doubledArea = vertices.indices.sumOf { i ->
                (vertices[i] - origin).cross(vertices[(i + 1) % vertices.size] - origin)
            }
            val holes = document.contours.filter { it.isCutout }
            val area = (base.areaCm2 - holes.sumOf { it.areaCm2 }).coerceAtLeast(0.0) / 10000.0
            val perimeter = (base.perimeterCm + holes.sumOf { it.perimeterCm }) / 100.0
            val rows = tableRows(document, base)
            val pages = splitPages(rows)
            val orderPages = order?.let { orderLines(it, client).chunked(36) }.orEmpty()
            val pageCount = pages.size + orderPages.size
            page(pdf, 1, pageCount) { canvas ->
                text(canvas, "План потолка", MARGIN, 47f, 12f, accent, bold = true)
                text(canvas, document.title, MARGIN, 78f, 24f, ink, bold = true, maxWidth = CONTENT_WIDTH)
                text(canvas, "Площадь ${fmt(area)} м²  •  Периметр ${fmt(perimeter)} м", MARGIN, 104f, 11f, muted)
                if (base.hasPreliminaryCompensation || document.contours.any { it.hasPreliminaryCompensation }) {
                    text(canvas, "АнтиЛинза: предварительная геометрия, требуется сверка перед раскроем.",
                        MARGIN, 126f, 9f, seam, maxWidth = CONTENT_WIDTH)
                }
                drawPlan(canvas, doubledArea)
                text(canvas, "Размеры на плане указаны в сантиметрах.", MARGIN, 509f, 10f, muted)
                text(canvas, "Введённые размеры имеют приоритет над расчётными.", MARGIN, 525f, 10f, muted)
                table(canvas, pages.first(), 561f)
            }
            pages.drop(1).forEachIndexed { index, pageRows ->
                page(pdf, index + 2, pageCount) { canvas ->
                    text(canvas, document.title, MARGIN, 51f, 17f, ink, bold = true, maxWidth = CONTENT_WIDTH)
                    table(canvas, pageRows, 92f)
                }
            }
            orderPages.forEachIndexed { index, lines ->
                page(pdf, pages.size + index + 1, pageCount) { canvas ->
                    text(canvas, "Данные заказа и клиента", MARGIN, 51f, 17f, ink, bold = true, maxWidth = CONTENT_WIDTH)
                    lines.forEachIndexed { lineIndex, line -> text(canvas, line, MARGIN, 82f + lineIndex * 19f, 10f, ink) }
                }
            }
        }

        private fun orderLines(order: Order, client: Client?): List<String> {
            val pen = lettering(10f, ink, false)
            return buildList {
                orderPdfFields(order, client).forEach { (label, value) ->
                    val lines = ("$label: $value").split('\n')
                    lines.forEach { line ->
                        if (line.isEmpty()) add("")
                        var rest = line
                        while (rest.isNotEmpty()) {
                            val count = pen.breakText(rest, true, CONTENT_WIDTH, null).coerceAtLeast(1)
                            add(rest.take(count))
                            rest = rest.drop(count)
                        }
                    }
                }
            }
        }

        private fun page(pdf: PdfDocument, number: Int, total: Int, draw: (Canvas) -> Unit) {
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, number).create())
            try {
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                draw(canvas)
                line(canvas, MARGIN, 798f, WIDTH - MARGIN, 798f, rule)
                text(canvas, "$number / $total", WIDTH - MARGIN - 45f, 818f, 10f, muted)
            } finally {
                pdf.finishPage(page)
            }
        }

        private fun drawPlan(canvas: Canvas, winding: Double) {
            val vertices = base.vertices
            val walls = base.objectWalls()
            val objects = document.objects.map { it.resolveObjectWall(walls) }
            val plan = vertices + document.contours.flatMap { it.vertices } +
                document.seams.flatMap { listOf(it.start, it.end) } +
                objects.flatMap { it.outlineVertices() } + document.notes.map { it.position }
            val valid = plan.filter { it.x.isFinite() && it.y.isFinite() }
            val minX = valid.minOf { it.x }
            val maxX = valid.maxOf { it.x }
            val minY = valid.minOf { it.y }
            val maxY = valid.maxOf { it.y }
            val scale = min((CONTENT_WIDTH - 92f) / (maxX - minX), 283.0 / (maxY - minY))
            require(scale.isFinite() && scale > 0.0) { "Некорректный масштаб плана" }
            val left = (WIDTH - (maxX - minX) * scale) / 2.0
            val top = 306.0 - (maxY - minY) * scale / 2.0
            fun project(p: Vec2) = Point((left + (p.x - minX) * scale).toFloat(), (top + (p.y - minY) * scale).toFloat())
            fun path(points: List<Vec2>, close: Boolean) = Path().apply {
                val first = project(points.first())
                moveTo(first.x, first.y)
                for (point in points.drop(1).map(::project)) lineTo(point.x, point.y)
                if (close) close()
            }
            val outline = path(vertices, true)
            canvas.drawPath(outline, fill(Color.rgb(242, 247, 253)))
            for (contour in document.contours) {
                if (contour.vertices.size >= 2 && contour.vertices.all { it.x.isFinite() && it.y.isFinite() }) {
                    val subpath = path(contour.vertices, contour.closed)
                    if (contour.isCutout) canvas.drawPath(subpath, fill(Color.WHITE))
                    canvas.drawPath(subpath, stroke(accent, 1.1f))
                }
            }
            for (diagonal in base.diagonalLengths) {
                val start = project(vertices[diagonal.from])
                val end = project(vertices[diagonal.to])
                line(canvas, start.x, start.y, end.x, end.y, muted, dashed = true)
                badge(canvas, fmt(diagonal.measuredCm ?: diagonal.computedCm), midpoint(start, end), muted)
            }
            for (joint in document.seams) {
                val start = project(joint.start)
                val end = project(joint.end)
                line(canvas, start.x, start.y, end.x, end.y, seam, dashed = true)
            }
            for (level in document.levels) {
                val start = project(level.start)
                val end = project(level.end)
                line(canvas, start.x, start.y, end.x, end.y, accent, dashed = true)
                badge(canvas, "Перепад ${fmt(level.heightCm)} см", midpoint(start, end), accent)
            }
            for (mark in document.euroKraabMarks) {
                if (mark.contourId != base.id || mark.from !in vertices.indices || mark.to !in vertices.indices) continue
                val start = project(vertices[mark.from])
                val end = project(vertices[mark.to])
                val correction = mark.compensationCm.takeIf { it != 0.0 }
                    ?.let { value -> " ${if (value > 0) "+" else "−"}${fmt(abs(value))} см" }.orEmpty()
                badge(canvas, "ЕвроKraab ${name(mark.from)} → ${name(mark.to)}$correction", midpoint(start, end), accent)
            }
            canvas.drawPath(outline, stroke(ink, 1.8f))
            for (side in base.sides) {
                if (side.from in base.curvedEdges) continue
                val start = project(vertices[side.from])
                val end = project(vertices[side.to])
                val delta = vertices[side.to] - vertices[side.from]
                val normal = Vec2(delta.y, -delta.x).normalized() * if (winding >= 0.0) 14.0 else -14.0
                val centre = midpoint(start, end)
                badge(canvas, fmt(side.measuredCm ?: side.computedCm),
                    Point(centre.x + normal.x.toFloat(), centre.y + normal.y.toFloat()), ink)
            }
            vertices.forEachIndexed { i, point ->
                if (!base.isConstructionVertex(i)) return@forEachIndexed
                val p = project(point)
                canvas.drawCircle(p.x, p.y, 2.3f, fill(accent))
                badge(canvas, name(i), Point(p.x, p.y - 10f), accent)
            }
            objects.forEach { obj ->
                for (key in listOf("referenceWall1", "referenceWall2")) {
                    val wall = walls.firstOrNull { it.index == obj.attributes[key]?.toIntOrNull() } ?: continue
                    val foot = obj.position - wall.inward * wall.offset(obj.position)
                    val from = project(obj.position)
                    val to = project(foot)
                    line(canvas, from.x, from.y, to.x, to.y, accent, dashed = true)
                    badge(canvas, "${fmt(abs(wall.offset(obj.position)))} см", midpoint(from, to), accent)
                }
            }
            objects.forEach { obj ->
                val p = project(obj.position)
                val label = when (obj.kind) {
                    DrawingObjectKind.SPOTLIGHT -> "Светильник"
                    DrawingObjectKind.CHANDELIER -> "Люстра"
                    DrawingObjectKind.VENT -> "Вентиляция"
                    DrawingObjectKind.PIPE -> "Труба"
                    DrawingObjectKind.DOOR -> "Дверь"
                    DrawingObjectKind.WINDOW -> "Окно"
                    DrawingObjectKind.CORNICE -> "Карниз"
                    DrawingObjectKind.LIGHT_LINE -> "Световая линия"
                    DrawingObjectKind.TRACK -> "Трек"
                    DrawingObjectKind.PROFILE -> "Профиль"
                    DrawingObjectKind.CONTOUR_LIGHT -> "Контурная подсветка"
                }
                val (size, annotationOffset) = when (obj.outlineKind) {
                    ObjectOutlineKind.ROUND -> {
                        val radius = (obj.widthCm * scale * 0.5).toFloat().coerceAtLeast(2f)
                        canvas.drawCircle(p.x, p.y, radius, stroke(accent, 1.1f))
                        "⌀${fmt(obj.widthCm)}" to radius + 7f
                    }
                    ObjectOutlineKind.LINE -> {
                        val (start, end) = obj.axisEndpoints()
                        val a = project(start)
                        val b = project(end)
                        line(canvas, a.x, a.y, b.x, b.y, accent)
                        fmt(obj.widthCm) to 8f
                    }
                    ObjectOutlineKind.RECTANGLE -> {
                        val corners = obj.outlineVertices()
                        canvas.drawPath(path(corners, true), stroke(accent, 1.1f))
                        "${fmt(obj.widthCm)}×${fmt(obj.depthCm)}" to corners.maxOf { project(it).y } - p.y + 7f
                    }
                }
                badge(canvas, "$label $size", Point(p.x, p.y + annotationOffset), accent)
            }
            document.notes.forEach { note ->
                val p = project(note.position)
                badge(canvas, note.text, p, muted)
            }
        }

        private fun table(canvas: Canvas, rows: List<Row>, top: Float) {
            text(canvas, "Размеры контура", MARGIN, top, 14f, ink, bold = true)
            text(canvas, "Участок", MARGIN, top + 23f, 10f, muted, bold = true)
            text(canvas, "Введено", 360f, top + 23f, 10f, muted, bold = true)
            text(canvas, "По контуру", 459f, top + 23f, 10f, muted, bold = true)
            rows.forEachIndexed { index, row ->
                val y = top + 44f + index * 19f
                line(canvas, MARGIN, y - 13f, WIDTH - MARGIN, y - 13f, rule)
                text(canvas, row.label, MARGIN, y, 10f, ink)
                text(canvas, row.measured ?: "—", 360f, y, 10f, ink)
                text(canvas, row.computed ?: "—", 459f, y, 10f, ink)
            }
        }

        private fun line(canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, color: Int, dashed: Boolean = false) {
            val pen = stroke(color, 0.85f)
            if (dashed) pen.pathEffect = DashPathEffect(floatArrayOf(4f, 3f), 0f)
            canvas.drawLine(x1, y1, x2, y2, pen)
        }

        private fun text(canvas: Canvas, value: String, x: Float, y: Float, size: Float, color: Int,
            bold: Boolean = false, maxWidth: Float = CONTENT_WIDTH) {
            val pen = lettering(size, color, bold)
            canvas.drawText(TextUtils.ellipsize(value, pen, maxWidth, TextUtils.TruncateAt.END).toString(), x, y, pen)
        }

        private fun badge(canvas: Canvas, value: String, p: Point, color: Int) {
            val pen = lettering(8f, color, bold = true)
            val label = TextUtils.ellipsize(value.replace('\n', ' '), pen, 140f, TextUtils.TruncateAt.END).toString()
            val width = pen.measureText(label)
            val x = (p.x - width / 2).coerceIn(MARGIN + 3f, WIDTH - MARGIN - width - 3f)
            canvas.drawRoundRect(x - 3f, p.y - 5f, x + width + 3f, p.y + 6f, 3f, 3f, fill(Color.WHITE))
            canvas.drawText(label, x, p.y + 3f, pen)
        }

        private fun lettering(size: Float, color: Int, bold: Boolean) = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }

        private fun fill(value: Int) = paint.apply {
            color = value
            style = Paint.Style.FILL
            pathEffect = null
        }

        private fun stroke(value: Int, width: Float) = paint.apply {
            color = value
            style = Paint.Style.STROKE
            strokeWidth = width
            pathEffect = null
            strokeJoin = Paint.Join.ROUND
        }

        private fun midpoint(a: Point, b: Point) = Point((a.x + b.x) / 2f, (a.y + b.y) / 2f)
    }

    private data class Point(val x: Float, val y: Float)
    /** One line of the size table. Text is built once so the table can be checked without a PDF. */
    internal data class Row(val label: String, val measured: String?, val computed: String?)

    /** Lines of the size table in the order they appear on the plan. */
    internal fun tableRows(document: DrawingDocument, base: DrawingContour): List<Row> {
        val names = base.constructionVertexNames
        fun name(index: Int) = names[index] ?: vertexName(index)
        fun lengthRow(kind: String, length: DrawingLength) = Row(
            "$kind ${name(length.from)}–${name(length.to)}",
            length.measuredCm?.let { "${fmt(it)} см" }, "${fmt(length.computedCm)} см",
        )
        return buildList {
            // A side corrected by EUROKRAAB shows the nominal and the production length.
            val corrections = base.euroKraabApplications(document.euroKraabMarks).associateBy { it.sideIndex }
            base.sides.filter { it.from !in base.curvedEdges }.forEach { side ->
                val correction = corrections[side.from]?.takeIf { it.compensationCm != 0.0 }
                if (correction == null) {
                    add(lengthRow("Сторона", side))
                } else {
                    val nominal = side.measuredCm ?: side.computedCm
                    add(Row(
                        "Сторона ${name(side.from)}–${name(side.to)}",
                        "${fmt(nominal)} см",
                        "${fmt(nominal + correction.compensationCm)} см для раскроя",
                    ))
                }
            }
            base.curves.forEach { curve ->
                val label = if (curve.from == curve.to) "Замкнутая кривая"
                else "Дуга ${name(curve.from)}–${name(curve.to)}"
                add(Row(label, null, "${fmt(curve.computedCm)} см"))
            }
            base.diagonalLengths.forEach { add(lengthRow("Диагональ", it)) }
            base.angles.filter { base.showsAngle(it.vertex) }.forEach {
                add(Row("Угол ${name(it.vertex)}", it.measuredDeg?.let { v -> "${fmt(v)}°" },
                    it.computedDeg?.let { v -> "${fmt(v)}°" }))
            }
        }
    }

    /** Splits the table into pages: a short first page, then full ones. */
    internal fun splitPages(rows: List<Row>): List<List<Row>> =
        if (rows.size <= FIRST_PAGE_ROWS) listOf(rows)
        else listOf(rows.take(FIRST_PAGE_ROWS)) + rows.drop(FIRST_PAGE_ROWS).chunked(NEXT_PAGE_ROWS)

    private const val WIDTH = 595
    private const val HEIGHT = 842
    private const val MARGIN = 39f
    private const val CONTENT_WIDTH = WIDTH - 2 * MARGIN
    private const val FIRST_PAGE_ROWS = 11
    private const val NEXT_PAGE_ROWS = 35
}
