package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.geometry.AngleResidual
import ru.potolki.draw.geometry.MeasureKind
import ru.potolki.draw.geometry.Residual

class MeasurementIssueTest {
    @Test
    fun showsDiagonalWithCanonicalEndpointsAndSignedResidual() {
        val issue = largestMeasurementIssue(
            listOf(
                Residual(MeasureKind.SIDE, 0, 1, 400.0, 400.7),
                Residual(MeasureKind.DIAGONAL, 2, 0, 500.0, 498.6),
            ),
            emptyList(),
        )!!
        assertEquals(MeasureSelection(MeasureMode.Diagonal, 0, 2), issue.target)
        assertEquals("Диагональ A–C · −1,4 см", issue.label(4))
    }

    @Test
    fun usesRelativeSeverityAndIgnoresAcceptedResiduals() {
        val issue = largestMeasurementIssue(
            listOf(Residual(MeasureKind.SIDE, 0, 1, 400.0, 401.0)),
            listOf(AngleResidual(2, 90.0, 94.0)),
        )!!
        assertEquals(MeasureSelection(MeasureMode.Angle, 2), issue.target)
        assertEquals("Угол C · +4°", issue.label(4))
        assertNull(largestMeasurementIssue(
            listOf(Residual(MeasureKind.SIDE, 0, 1, 400.0, 400.5)),
            listOf(AngleResidual(2, 90.0, 89.0)),
        ))
    }
}
