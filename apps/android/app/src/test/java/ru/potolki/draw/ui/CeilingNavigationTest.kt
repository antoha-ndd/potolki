package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.document.Order
import ru.potolki.draw.geometry.Vec2

class CeilingNavigationTest {
    private val kitchen = DrawingDocument(title = "Кухня")
    private val order = Order(ceilings = listOf(kitchen))
    private val measured = kitchen.copy(
        base = DrawingContour(
            vertices = listOf(Vec2(0.0, 0.0), Vec2(400.0, 0.0), Vec2(400.0, 300.0), Vec2(0.0, 300.0)),
            closed = true,
            fixedGeometry = true,
        ),
    )

    @Test
    fun createsRoomAndSavesCurrentDrawingInSameOrder() {
        val updated = moveToCeiling(order, CeilingDestination.New("  Гостиная  "), measured)!!
        assertEquals("Гостиная", updated.current.title)
        assertNull(updated.current.base)
        assertEquals(listOf("Кухня", "Гостиная"), updated.ceilings.map { it.title })
        assertEquals(measured, updated.ceilings.first())
        assertEquals("Готовые · 12 м²", OrderMeasurements(updated.ceilings).areaLabel)
    }

    @Test
    fun switchesToExistingRoomWithoutChangingItsDrawing() {
        val twoRooms = order.addCeiling("Гостиная")
        val edited = twoRooms.current.copy(base = measured.base)
        val updated = moveToCeiling(twoRooms, CeilingDestination.Existing(kitchen.id), edited)!!
        assertEquals(kitchen, updated.current)
        assertEquals(edited, updated.ceilings.last())
        assertEquals(twoRooms.ceilings.map { it.id }, updated.ceilings.map { it.id })
    }

    @Test
    fun invalidDestinationOrForeignEditsCannotChangeTheOrder() {
        assertNull(moveToCeiling(order, CeilingDestination.Existing("missing"), measured))
        assertNull(moveToCeiling(order, CeilingDestination.New("Гостиная"), DrawingDocument()))
    }
}
