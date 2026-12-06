package ru.potolki.draw.document

import org.junit.Assert.*
import org.junit.Test

class EmptyOrderTest {
    @Test fun emptyOrderCanBeSavedRestoredAndReceiveFirstCeiling() {
        val order = Order(ceilings = emptyList())
        val project = Project(orders = listOf(order))
        val restored = ProjectJson.decode(ProjectJson.encode(project))
        assertTrue(restored.current.ceilings.isEmpty())
        val next = restored.current.addCeiling()
        assertEquals(1, next.ceilings.size)
        assertEquals("Потолок 1", next.current.title)
    }
}
