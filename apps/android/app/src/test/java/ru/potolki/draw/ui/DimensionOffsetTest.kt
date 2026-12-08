package ru.potolki.draw.ui

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Test

class DimensionOffsetTest {
    @Test fun changingOffsetMovesPreferredLabelAwayFromWall() {
        val anchor = Offset(100f, 200f)
        val outward = Offset(0f, -1f)
        assertEquals(Offset(100f, 136f), dimensionLabelCandidates(anchor, outward, 1f, 64f).first())
        assertEquals(Offset(100f, 80f), dimensionLabelCandidates(anchor, outward, 1f, 120f).first())
    }
}
