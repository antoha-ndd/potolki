package ru.potolki.draw.document

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.potolki.draw.geometry.Diagonal
import ru.potolki.draw.geometry.DrawingForms

/**
 * The size table of the plan is what the shop reads, so a many-sided room must reach the PDF
 * complete and paginate correctly instead of losing lines after the first page.
 */
class PdfTableTest {
    private fun contour(vertices: Int): DrawingContour {
        val points = DrawingForms.regularPolygon(vertices, 300.0)
        return DrawingContour(
            vertices = points,
            closed = true,
            measuredSides = points.indices.associateWith { index ->
                points[index].dist(points[(index + 1) % points.size])
            },
        )
    }

    private fun document(base: DrawingContour, marks: List<EuroKraabMark> = emptyList()) =
        DrawingDocument(title = "Многоугольник", base = base, euroKraabMarks = marks)

    @Test
    fun `every side and corner of a many sided room reaches the table`() {
        val base = contour(6)
        val rows = DrawingPdfExport.tableRows(document(base), base)
        // Six sides and six corners, none of them dropped.
        assertEquals(6, rows.count { it.label.startsWith("Сторона") })
        assertEquals(6, rows.count { it.label.startsWith("Угол") })
        assertEquals(12, rows.size)
    }

    @Test
    fun `a long table is split into a short first page and full pages`() {
        // 21 sides plus 21 corners is more than one page can hold.
        val base = contour(21)
        val rows = DrawingPdfExport.tableRows(document(base), base)
        assertTrue("строк должно быть больше первой страницы: ${rows.size}", rows.size > 11)

        val pages = DrawingPdfExport.splitPages(rows)
        assertEquals("первая страница не должна быть переполнена", 11, pages.first().size)
        pages.drop(1).forEach { assertTrue("страница переполнена: ${it.size}", it.size <= 35) }
        // Nothing may be lost while splitting.
        assertEquals("при разбиении потерялись строки", rows, pages.flatten())
        assertEquals(rows.size, pages.sumOf { it.size })
    }

    @Test
    fun `a short table stays on one page`() {
        val base = contour(4)
        val rows = DrawingPdfExport.tableRows(document(base), base)
        assertEquals(1, DrawingPdfExport.splitPages(rows).size)
        // The whole table is on that page.
        assertEquals(rows, DrawingPdfExport.splitPages(rows).single())
    }

    @Test
    fun `a table with exactly one page of rows is not split`() {
        val rows = List(11) { DrawingPdfExport.Row("Сторона $it", null, "100 см") }
        assertEquals(1, DrawingPdfExport.splitPages(rows).size)
        val twelve = List(12) { DrawingPdfExport.Row("Сторона $it", null, "100 см") }
        val pages = DrawingPdfExport.splitPages(twelve)
        assertEquals(2, pages.size)
        assertEquals(11, pages.first().size)
        assertEquals(1, pages.last().size)
    }

    @Test
    fun `a curved outline becomes one line instead of hundreds`() {
        val points = DrawingForms.ellipse(400.0, 300.0, 48)
        val base = DrawingContour(vertices = points, closed = true, curvedEdges = points.indices.toSet())
        val rows = DrawingPdfExport.tableRows(document(base), base)
        assertEquals(1, rows.count { it.label == "Замкнутая кривая" })
        assertTrue("контур эллипса не должен давать строки сторон", rows.none { it.label.startsWith("Сторона") })
    }

    @Test
    fun `a corrected side shows both lengths`() {
        val base = DrawingContour(
            vertices = DrawingForms.rectangle(400.0, 300.0),
            closed = true,
            measuredSides = mapOf(0 to 400.0, 1 to 300.0, 2 to 400.0, 3 to 300.0),
        )
        val mark = EuroKraabMark(base.id, 1, 2, compensationCm = -2.0)
        val rows = DrawingPdfExport.tableRows(document(base, listOf(mark)), base)
        val corrected = rows.first { it.label == "Сторона B–C" }
        assertEquals("300 см", corrected.measured)
        assertEquals("298 см для раскроя", corrected.computed)
    }

    @Test
    fun `diagonals appear in the table with their measured value`() {
        val base = contour(4).copy(diagonals = listOf(Diagonal(0, 2, 500.0)))
        val rows = DrawingPdfExport.tableRows(document(base), base)
        val diagonal = rows.single { it.label.startsWith("Диагональ") }
        assertEquals("500 см", diagonal.measured)
    }
}
