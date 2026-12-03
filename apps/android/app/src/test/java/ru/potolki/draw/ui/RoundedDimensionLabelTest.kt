package ru.potolki.draw.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Test

class RoundedDimensionLabelTest {
    private val center = Offset(100f, 100f)
    private val size = Size(60f, 20f)

    @Test fun leaderEndsAtRoundedRectangleEdge() {
        assertEquals(Offset(130f, 100f), roundedLabelEdgeTowards(center, size, Offset(200f, 100f)))
        assertEquals(Offset(100f, 90f), roundedLabelEdgeTowards(center, size, Offset(100f, 0f)))
        val diagonal = roundedLabelEdgeTowards(center, size, Offset(200f, 50f))
        assertEquals(120f, diagonal.x, 0.001f)
        assertEquals(90f, diagonal.y, 0.001f)
    }

    @Test fun leaderMeetsRoundedEndWithoutGap() {
        val point = roundedLabelEdgeTowards(center, size, Offset(200f, 90f))
        val distanceFromRoundEnd = (point - Offset(120f, 100f)).getDistance()
        assertEquals(10f, distanceFromRoundEnd, 0.001f)
    }
}
