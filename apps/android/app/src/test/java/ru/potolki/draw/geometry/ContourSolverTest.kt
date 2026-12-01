package ru.potolki.draw.geometry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ContourSolverTest {

    private val tol = 1e-6

    /** Прямоугольник 400×300 см, одна диагональ A–C = 500. */
    @Test
    fun `прямоугольник восстанавливается по сторонам и одной диагонали`() {
        val spec = ContourSpec(
            sides = listOf(400.0, 300.0, 400.0, 300.0),
            diagonals = listOf(Diagonal(0, 2, 500.0))
        )
        val r = ContourSolver.solve(spec)
        assertTrue("ожидался построенный контур, получено $r", r is ContourResult.Built)
        r as ContourResult.Built

        assertEquals(120_000.0, r.areaCm2, 1e-3)
        assertEquals(1400.0, r.perimeterCm, tol)
        assertEquals(4, r.vertices.size)
        assertFalse(r.selfIntersecting)
        assertTrue("невязок быть не должно: ${r.residuals.map { it.describe() }}", r.maxResidualCm < 1e-6)

        // Все углы прямые.
        r.interiorAnglesDeg.forEach { assertEquals(90.0, it, 1e-6) }
        assertTrue("прямоугольник не должен попадать в «пьяные углы»", r.nonRightAngles.isEmpty())
    }

    /** Г-образная комната: 6 вершин, 3 диагонали = n − 3. */
    @Test
    fun `г-образный контур строится по трём диагоналям`() {
        val ac = Math.hypot(400.0, 200.0)
        val ad = Math.hypot(250.0, 200.0)
        val ae = Math.hypot(250.0, 400.0)

        val spec = ContourSpec(
            sides = listOf(400.0, 200.0, 150.0, 200.0, 250.0, 400.0),
            diagonals = listOf(
                Diagonal(0, 2, ac),
                Diagonal(0, 3, ad),
                Diagonal(0, 4, ae)
            )
        )
        val r = ContourSolver.solve(spec)
        assertTrue("ожидался построенный контур, получено $r", r is ContourResult.Built)
        r as ContourResult.Built

        assertEquals(130_000.0, r.areaCm2, 1e-3)
        assertEquals(1600.0, r.perimeterCm, tol)
        assertFalse(r.selfIntersecting)
        assertTrue("невязка слишком велика: ${r.maxResidualCm}", r.maxResidualCm < 1e-6)

        // У Г-образной комнаты есть прямые углы и ровно два «внутренних» по 270°? Нет:
        // все углы здесь по 90° и 270°, поэтому проверяем сумму углов (n−2)·180°.
        val sum = r.interiorAnglesDeg.sum()
        assertEquals((6 - 2) * 180.0, sum, 1e-6)
    }

    /**
     * «Пьяный» угол: диагональ 480 вместо 500.
     *
     * Здесь важная особенность метода: при ровно n−3 диагоналях контур определён
     * однозначно, поэтому НЕВЯЗКИ ОСТАЮТСЯ НУЛЕВЫМИ — программа честно провела
     * комнату через заданные размеры. Ошибку ловит не невязка, а контроль углов.
     */
    @Test
    fun `скошенная диагональ ловится по непрямым углам, а не по невязкам`() {
        val spec = ContourSpec(
            sides = listOf(400.0, 300.0, 400.0, 300.0),
            diagonals = listOf(Diagonal(0, 2, 480.0))
        )
        val r = ContourSolver.solve(spec)
        assertTrue(r is ContourResult.Built)
        r as ContourResult.Built

        assertTrue("должны появиться непрямые углы", r.nonRightAngles.isNotEmpty())
        // Угол при B по расчёту 85,3°, то есть отклонение ≈ −4,7°.
        val maxDeviation = r.nonRightAngles.values.map { abs(it) }.max()
        assertEquals(4.68, maxDeviation, 0.05)

        // Невязок нет — размеры соблюдены, комната просто перекошена.
        assertEquals(0.0, r.maxResidualCm, 1e-6)
    }

    /** Небольшой перекос (1,19°) не должен считаться «пьяным углом» — порог 2°. */
    @Test
    fun `незначительный перекос в пределах порога не тревожит`() {
        val spec = ContourSpec(
            sides = listOf(400.0, 300.0, 400.0, 300.0),
            diagonals = listOf(Diagonal(0, 2, 495.0))
        )
        val r = ContourSolver.solve(spec) as ContourResult.Built
        assertTrue(
            "отклонение 1,19° ниже порога ${ContourSolver.NON_RIGHT_THRESHOLD_DEG}°",
            r.nonRightAngles.isEmpty()
        )
    }

    /** Без диагоналей четырёхугольник не определён — просим домерить. */
    @Test
    fun `без диагонали контур недоопределён`() {
        val spec = ContourSpec(
            sides = listOf(400.0, 300.0, 400.0, 300.0),
            diagonals = emptyList()
        )
        assertEquals(1, spec.missingDiagonals)
        val r = ContourSolver.solve(spec)
        assertTrue("ожидался запрос промеров, получено $r", r is ContourResult.NeedsMoreMeasurements)
        val missing = r as ContourResult.NeedsMoreMeasurements
        assertTrue(missing.required.contains(0 to 2))
    }

    /** Неравенство треугольника нарушено — размеры несовместимы. */
    @Test
    fun `невозможная диагональ не даёт построить контур`() {
        val spec = ContourSpec(
            sides = listOf(400.0, 300.0, 400.0, 300.0),
            diagonals = listOf(Diagonal(0, 2, 50.0)) // физически невозможно
        )
        val r = ContourSolver.solve(spec)
        assertTrue(
            "ожидался отказ или запрос промеров, получено $r",
            r is ContourResult.NeedsMoreMeasurements || r is ContourResult.Inconsistent
        )
    }

    /** Площадь по шнуркам на известном треугольнике. */
    @Test
    fun `площадь треугольника 3-4-5 равна 600`() {
        val v = listOf(Vec2(0.0, 0.0), Vec2(400.0, 0.0), Vec2(400.0, 300.0))
        assertEquals(60_000.0, ContourSolver.polygonArea(v), 1e-6)
    }

    /** Пересечение окружностей: базовая проверка. */
    @Test
    fun `окружности пересекаются в двух симметричных точках`() {
        val pts = ContourSolver.circleIntersect(Vec2(0.0, 0.0), 5.0, Vec2(6.0, 0.0), 5.0)
        assertEquals(2, pts.size)
        pts.forEach {
            assertEquals(5.0, it.dist(Vec2(0.0, 0.0)), 1e-9)
            assertEquals(5.0, it.dist(Vec2(6.0, 0.0)), 1e-9)
        }
    }
}
