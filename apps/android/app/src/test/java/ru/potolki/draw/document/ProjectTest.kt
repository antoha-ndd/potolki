package ru.potolki.draw.document

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.potolki.draw.geometry.DrawingForms

/** Navigation rules for order → ceilings, the hierarchy the interface is built around. */
class ProjectTest {
    private fun measured(width: Double, height: Double) = DrawingContour(
        vertices = DrawingForms.rectangle(width, height),
        closed = true,
    )

    private fun orderWith(vararg sizes: Pair<Double, Double>): Order {
        var order = Order(number = 1)
        sizes.forEachIndexed { index, (w, h) ->
            val ceiling = if (index == 0) order.ceilings.first() else DrawingDocument(title = "Потолок ${index + 1}")
            order = order.save(ceiling.copy(title = ceiling.title, base = measured(w, h)))
        }
        return order
    }

    @Test
    fun `a new order already has one ceiling to draw in`() {
        val order = Order()
        assertEquals(1, order.ceilings.size)
        assertEquals(order.ceilings.first().id, order.activeCeilingId)
        assertEquals("Потолок 1", order.current.title)
    }

    @Test
    fun `adding a ceiling makes it active and numbers it`() {
        val order = Order().addCeiling().addCeiling()
        assertEquals(3, order.ceilings.size)
        assertEquals("Потолок 3", order.current.title)
    }

    @Test
    fun `a ceiling with a room name keeps that name`() {
        val order = Order().addCeiling("Гостиная")
        assertEquals("Гостиная", order.current.title)
    }

    @Test
    fun `an empty ceiling name falls back to a number`() {
        val order = Order().addCeiling("   ")
        assertEquals("Потолок 2", order.current.title)
    }

    @Test
    fun `totals sum every ceiling of the order`() {
        val order = orderWith(400.0 to 300.0, 200.0 to 150.0)
        assertEquals(15.0, order.totalAreaM2, 1e-9)
        assertEquals(21.0, order.totalPerimeterM, 1e-9)
        assertEquals(2, order.measuredCeilings)
    }

    @Test
    fun `an opening is subtracted from the area the order reports`() {
        // The editor and the PDF subtract cutouts, so the order list must agree with them.
        val base = DrawingContour(vertices = DrawingForms.rectangle(400.0, 300.0), closed = true)
        val opening = DrawingContour(
            vertices = DrawingForms.rectangle(100.0, 100.0),
            closed = true,
            isCutout = true,
        )
        val ceiling = DrawingDocument(title = "Зал", base = base, contours = listOf(opening))
        val order = Order(ceilings = listOf(ceiling))
        assertEquals(12.0 - 1.0, order.totalAreaM2, 1e-9)
        assertEquals(14.0 + 4.0, order.totalPerimeterM, 1e-9)
        assertEquals(11.0, ceiling.netAreaCm2 / 10_000.0, 1e-9)
    }

    @Test
    fun `a negative net area is clamped to zero`() {
        val base = DrawingContour(vertices = DrawingForms.rectangle(100.0, 100.0), closed = true)
        val huge = DrawingContour(vertices = DrawingForms.rectangle(500.0, 500.0), closed = true, isCutout = true)
        val ceiling = DrawingDocument(title = "Странный", base = base, contours = listOf(huge))
        assertEquals(0.0, ceiling.netAreaCm2, 0.0)
    }

    @Test
    fun `an order with no drawings reports zero and no measured ceilings`() {
        assertEquals(0.0, Order().totalAreaM2, 0.0)
        assertEquals(0, Order().measuredCeilings)
        assertTrue(!Order().hasContent)
    }

    @Test
    fun `removing the active ceiling selects a neighbour`() {
        val order = orderWith(400.0 to 300.0, 200.0 to 150.0, 100.0 to 100.0)
        val middle = order.ceilings[1]
        val onMiddle = order.select(middle.id)
        val removed = onMiddle.removeCeiling(middle.id)
        assertEquals(2, removed.ceilings.size)
        assertTrue(removed.ceilings.none { it.id == middle.id })
        assertNotEquals(middle.id, removed.activeCeilingId)
        assertTrue(removed.ceilings.any { it.id == removed.activeCeilingId })
    }

    @Test
    fun `the last ceiling of an order cannot be removed`() {
        val order = Order()
        val result = order.removeCeiling(order.activeCeilingId)
        assertEquals(1, result.ceilings.size)
        assertEquals(order, result)
    }

    @Test
    fun `a duplicate gets a new identifier and is placed after the source`() {
        val order = orderWith(400.0 to 300.0)
        val source = order.ceilings.first()
        val duplicated = order.duplicateCeiling(source.id)
        assertEquals(2, duplicated.ceilings.size)
        assertEquals(source.id, duplicated.ceilings[0].id)
        assertNotEquals(source.id, duplicated.ceilings[1].id)
        assertEquals(source.base, duplicated.ceilings[1].base)
        assertEquals("Потолок 1 копия", duplicated.ceilings[1].title)
        assertEquals("копия становится активной", duplicated.ceilings[1].id, duplicated.activeCeilingId)
    }

    @Test
    fun `an order is named by its number and date, not by a title`() {
        val order = Order(number = 3, date = "2026-11-30")
        assertEquals("Заказ №3", order.displayName)
        // Поиск должен находить заказ по номеру.
        assertTrue(order.searchText(client = null).contains("Заказ №3"))
    }

    @Test
    fun `numbers follow the list order and have no gaps`() {
        val project = Project().newOrder().newOrder()
        assertEquals(listOf(1, 2, 3), project.orders.map { it.number })
        val removed = project.remove(project.orders[1].id).renumbered()
        assertEquals(listOf(1, 2), removed.orders.map { it.number })
    }

    @Test
    fun `a project starts with one order and switches between orders`() {
        val project = Project().newOrder()
        assertEquals(2, project.orders.size)
        assertEquals(2, project.current.number)
        val first = project.orders.first()
        assertEquals(first.id, project.select(first.id).activeOrderId)
    }

    @Test
    fun `the last order cannot be removed`() {
        val project = Project()
        assertEquals(1, project.remove(project.activeOrderId).orders.size)
    }

    @Test
    fun `removing an order keeps the selection valid`() {
        val project = Project().newOrder().newOrder()
        val middle = project.orders[1]
        val removed = project.select(middle.id).remove(middle.id)
        assertEquals(2, removed.orders.size)
        assertTrue(removed.orders.any { it.id == removed.activeOrderId })
    }

    @Test
    fun `project total area adds every order`() {
        var project = Project(listOf(orderWith(400.0 to 300.0)))
        project = project.save(orderWith(200.0 to 150.0))
        assertEquals(15.0, project.totalAreaM2, 1e-9)
    }

    @Test
    fun `saving a ceiling from the editor keeps it inside its order`() {
        var order = Order()
        val ceiling = order.current.copy(
            base = DrawingContour(
                vertices = DrawingForms.rectangle(400.0, 300.0),
                closed = true,
                measuredSides = mapOf(0 to 400.0, 1 to 300.0, 2 to 400.0, 3 to 300.0),
            ),
        )
        order = order.save(ceiling)
        assertEquals(1, order.ceilings.size)
        assertEquals(12.0, order.totalAreaM2, 1e-9)
        assertEquals(ceiling.id, order.activeCeilingId)
    }
}
