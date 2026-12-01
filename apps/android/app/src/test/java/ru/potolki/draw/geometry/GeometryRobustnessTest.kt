package ru.potolki.draw.geometry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Randomised but reproducible checks over the editing operations. They are not a proof:
 * the goal is to catch crashes, silent geometry corruption and non-finite numbers on inputs
 * the interface can actually produce.
 */
class GeometryRobustnessTest {

    /** Convex polygon with a fixed seed so a failure can be reproduced exactly. */
    private fun convexPolygon(random: Random, count: Int): List<Vec2> {
        val start = random.nextDouble(0.0, 6.28)
        return (0 until count).map { i ->
            val angle = start + 2 * Math.PI * i / count
            val radius = random.nextDouble(80.0, 400.0)
            Vec2(radius * cos(angle), radius * sin(angle))
        }
    }

    private fun rectangularPolygon(random: Random): List<Vec2> {
        val w = random.nextDouble(60.0, 900.0)
        val h = random.nextDouble(60.0, 900.0)
        return DrawingForms.rectangle(w, h)
    }

    private fun assertSaneGeometry(points: List<Vec2>, label: String) {
        assertTrue("$label: слишком мало вершин", points.size >= 3)
        assertTrue("$label: координаты не конечны", points.all { it.x.isFinite() && it.y.isFinite() })
        val solved = SketchGeometry.solve(points)
        assertEquals("$label: контур отвергнут проверкой: ${solved.problem}", null, solved.problem)
        assertFalse("$label: самопересечение", solved.selfIntersecting)
        assertTrue("$label: площадь не положительна", solved.areaCm2 > 0.0)
        assertTrue("$label: периметр не положителен", solved.perimeterCm > 0.0)
    }

    @Test
    fun `random inserts and deletions keep a valid simple contour`() {
        val random = Random(20261129)
        repeat(180) { step ->
            val base = if (random.nextBoolean()) rectangularPolygon(random) else convexPolygon(random, random.nextInt(3, 10))
            assertSaneGeometry(base, "шаг $step исходный")

            val edge = random.nextInt(base.size)
            val wall = base[edge].dist(base[(edge + 1) % base.size])
            // Stay strictly inside the wall, as the dialog enforces.
            val distance = random.nextDouble(wall * 0.05, wall * 0.95)
            val inserted = DrawingEdits.insertPoint(base, edge, distance)
            assertEquals(base.size + 1, inserted.size)
            assertSaneGeometry(inserted, "шаг $step вставка")
            // The inserted point lies on the chosen wall.
            val length = base[edge].dist(inserted[edge + 1]) + inserted[edge + 1].dist(base[(edge + 1) % base.size])
            assertEquals("шаг $step вставка не на стене", wall, length, 1e-6)

            val target = random.nextInt(inserted.size)
            // A star-shaped polygon can turn into a self-intersecting outline when a vertex is
            // removed. That must be refused with a message, never accepted as broken geometry.
            runCatching { DrawingEdits.deleteCorner(inserted, target) }
                .onSuccess { deleted ->
                    assertEquals(inserted.size - 1, deleted.size)
                    assertSaneGeometry(deleted, "шаг $step удаление")
                }
                .onFailure { error ->
                    assertTrue("удаление отклонено не по геометрии: ${error.message}", error is IllegalArgumentException)
                }
        }
    }

    /** The tablet check: shifting the 400 cm wall of a 400 x 300 room inward by 50 cm. */
    @Test
    fun `wall shift by fifty centimetres matches the tablet result`() {
        val rectangle = DrawingForms.rectangle(400.0, 300.0)
        val shifted = DrawingEdits.shiftWall(rectangle, 0, 50.0)
        assertEquals(listOf(Vec2(0.0, 50.0), Vec2(400.0, 50.0), Vec2(400.0, 300.0), Vec2(0.0, 300.0)), shifted)
        val solved = SketchGeometry.solve(shifted)
        assertEquals(10.0, solved.areaCm2 / 10_000.0, 1e-6)
        assertEquals(13.0, solved.perimeterCm / 100.0, 1e-6)
    }

    @Test
    fun `impossible wall shift is refused with a reason`() {
        val rectangle = DrawingForms.rectangle(400.0, 300.0)
        val error = runCatching { DrawingEdits.shiftWall(rectangle, 0, 300.0) }.exceptionOrNull()
        assertTrue("ожидался отказ по геометрии", error is IllegalArgumentException)
        assertTrue("сообщение должно объяснять причину", (error?.message ?: "").isNotBlank())
    }

    @Test
    fun `random wall shifts keep a valid contour or fail cleanly`() {
        val random = Random(7727)
        var accepted = 0
        repeat(240) {
            val base = if (random.nextBoolean()) rectangularPolygon(random) else convexPolygon(random, random.nextInt(3, 8))
            val edge = random.nextInt(base.size)
            val shortest = minOf(
                base[(edge + base.size - 1) % base.size].dist(base[edge]),
                base[edge].dist(base[(edge + 1) % base.size]),
            )
            // Offsets beyond the shortest neighbour must be refused, never produce a broken shape.
            val offset = random.nextDouble(-shortest, shortest)
            val result = runCatching { DrawingEdits.shiftWall(base, edge, offset) }
            result.onSuccess { moved ->
                accepted++
                assertSaneGeometry(moved, "сдвиг $offset")
                assertEquals(base.size, moved.size)
            }.onFailure { error ->
                assertTrue("сдвиг отклонён не по геометрии: ${error.message}", error is IllegalArgumentException)
            }
        }
        assertTrue("ни один сдвиг не принят — тест бесполезен", accepted > 20)
    }

    @Test
    fun `random corner forms keep a valid contour or fail cleanly`() {
        val random = Random(4411)
        var accepted = 0
        repeat(200) {
            val base = convexPolygon(random, random.nextInt(3, 9))
            val index = random.nextInt(base.size)
            val size = random.nextDouble(1.0, 120.0)
            for (operation in DrawingForms.CornerOperation.entries) {
                val result = runCatching { DrawingForms.editCorner(base, index, operation, size, size) }
                result.onSuccess { shaped ->
                    accepted++
                    assertSaneGeometry(shaped, "$operation $size")
                }.onFailure { error ->
                    assertTrue("$operation отклонён не по геометрии: ${error.message}", error is IllegalArgumentException)
                }
            }
        }
        assertTrue("почти все формы отклонены — тест бесполезен", accepted > 100)
    }

    @Test
    fun `random cutouts stay inside and valid or fail cleanly`() {
        val random = Random(5150)
        val outer = DrawingForms.rectangle(400.0, 300.0)
        var accepted = 0
        repeat(200) {
            val center = Vec2(random.nextDouble(0.0, 400.0), random.nextDouble(0.0, 300.0))
            val size = random.nextDouble(1.0, 400.0)
            val shape = DrawingEdits.CutoutShape.entries[random.nextInt(3)]
            val result = runCatching { DrawingEdits.placeCutout(outer, shape, center, size, size * 0.6) }
            result.onSuccess { cutout ->
                accepted++
                assertTrue("вырез вышел наружу", cutout.all { it.x in -1e-6..400.0 + 1e-6 && it.y in -1e-6..300.0 + 1e-6 })
                val area = ContourSolver.polygonArea(cutout)
                assertTrue("площадь выреза не положительна", area > 0.0)
                assertTrue("вырез больше комнаты", area < ContourSolver.polygonArea(outer))
            }.onFailure { error ->
                assertTrue("вырез отклонён не по геометрии: ${error.message}", error is IllegalArgumentException)
            }
        }
        assertTrue("почти все вырезы отклонены — тест бесполезен", accepted > 20)
    }

    @Test
    fun `seam preview never throws on hostile settings`() {
        val random = Random(9091)
        val contour = DrawingForms.rectangle(400.0, 300.0)
        repeat(300) {
            val reference = when (random.nextInt(3)) {
                0 -> SeamReference.Wall(random.nextInt(-2, 8))
                1 -> SeamReference.Diagonal(random.nextInt(-2, 8), random.nextInt(-2, 8))
                else -> SeamReference.Axis.entries[random.nextInt(2)]
            }
            val offsets = List(random.nextInt(0, 4)) { random.nextDouble(-500.0, 500.0) }
            val settings = SeamSettings(
                reference = reference,
                offsetsCm = offsets,
                shrinkXPercent = random.nextDouble(-10.0, 110.0),
                shrinkYPercent = random.nextDouble(-10.0, 110.0),
            )
            // The dialog must be able to ask for a preview for any state the user can type.
            val preview = runCatching { SeamGeometry.preview(contour, settings) }.getOrThrow()
            preview?.let {
                assertTrue("площадь не конечна", it.fitted.areaCm2.isFinite())
                assertTrue("ширина не конечна", it.fitted.widthCm.isFinite() && it.fitted.widthCm >= 0.0)
                it.segments.forEach { segment ->
                    assertTrue("отрезок шва вне комнаты", segment.start.x in -1e-6..400.0 + 1e-6 && segment.start.y in -1e-6..300.0 + 1e-6)
                }
            }
        }
    }

    @Test
    fun `measured distances of a noisy sketch are reported not hidden`() {
        val random = Random(31337)
        repeat(60) {
            val base = convexPolygon(random, 5)
            val sides = base.indices.associateWith { i ->
                base[i].dist(base[(i + 1) % base.size]) * (1.0 + random.nextDouble(-0.02, 0.02))
            }
            val diagonals = listOf(Diagonal(0, 2, base[0].dist(base[2])), Diagonal(1, 3, base[1].dist(base[3])))
            val solved = SketchGeometry.solve(base, sides, diagonals)
            assertEquals("шумный замер не должен ломать построение", null, solved.problem)
            // Every entered measurement is answered with a residual, including the closing side.
            assertEquals(base.size + diagonals.size, solved.residuals.size)
            assertTrue("невязка не конечна", solved.maxResidualCm.isFinite())
            assertTrue("невязка больше введённого шума", solved.maxResidualCm < 200.0)
        }
    }
}
