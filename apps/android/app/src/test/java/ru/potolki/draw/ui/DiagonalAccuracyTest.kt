package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.geometry.Diagonal
import ru.potolki.draw.geometry.Vec2

class DiagonalAccuracyTest {
    private val vertices = listOf(Vec2(0.0, 0.0), Vec2(3.0, 0.0), Vec2(3.0, 4.0), Vec2(0.0, 4.0))

    @Test fun permitsAtMostOneCentimeterDifference() {
        assertTrue(diagonalsMatchConstruction(vertices, listOf(Diagonal(0, 2, 6.0))))
        assertFalse(diagonalsMatchConstruction(vertices, listOf(Diagonal(0, 2, 6.01))))
    }

    @Test fun checksEveryDiagonalAndRejectsInvalidIndices() {
        assertFalse(diagonalsMatchConstruction(vertices, listOf(Diagonal(0, 2, 5.0), Diagonal(1, 3, 7.0))))
        assertFalse(diagonalsMatchConstruction(vertices, listOf(Diagonal(0, 9, 5.0))))
    }
}
