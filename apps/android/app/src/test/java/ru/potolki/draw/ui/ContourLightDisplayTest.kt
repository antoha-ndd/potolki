package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.DrawingObject
import ru.potolki.draw.document.DrawingObjectKind
import ru.potolki.draw.geometry.ObjectWall
import ru.potolki.draw.geometry.Vec2
import ru.potolki.draw.geometry.onWall
import ru.potolki.draw.geometry.withDimensions

class ContourLightDisplayTest {
    private val wall = ObjectWall(0, 1, Vec2(0.0, 0.0), Vec2(300.0, 0.0), Vec2(0.0, 1.0))

    @Test fun displayLineIsParallelToItsWallEvenIfObjectIsRotated() {
        val obj = DrawingObject(kind = DrawingObjectKind.CONTOUR_LIGHT, position = Vec2(0.0, 0.0))
            .withDimensions(100.0, 2.0).onWall(wall, 150.0, 0.0, 30.0)
        val line = contourLightDisplay(obj, listOf(wall))!!
        assertEquals(0.0, (line.end - line.start).cross(wall.direction), 1e-8)
        assertEquals(100.0, line.start.dist(line.end), 1e-8)
        assertEquals(wall.inward, line.inward)
    }

    @Test fun visualInsetOnlyAddsWhatIsNeededToSeparateFromWall() {
        assertEquals(8f, contourLightInsetPx(0f, 8f), 0.001f)
        assertEquals(3f, contourLightInsetPx(5f, 8f), 0.001f)
        assertEquals(0f, contourLightInsetPx(10f, 8f), 0.001f)
    }
}
