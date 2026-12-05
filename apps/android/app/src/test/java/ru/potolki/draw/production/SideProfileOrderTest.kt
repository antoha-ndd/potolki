package ru.potolki.draw.production

import org.junit.Assert.assertEquals
import org.junit.Test

class SideProfileOrderTest {
    @Test fun sideAssignmentsPrecedeOtherAssignedAndUnassignedProfiles() {
        val products = listOf(
            MaterialProduct("a", "profiles", "Альфа", "м"),
            MaterialProduct("b", "profiles", "Бета", "м"),
            MaterialProduct("z", "profiles", "Зета", "м"),
        )
        val assignments = listOf(MaterialAssignment("object:lamp", products[0]), MaterialAssignment("wall:room:2", products[2]))
        assertEquals(listOf("z", "a", "b"), searchMaterialProducts(products, "profiles", "", assignments).map { it.id })
        assertEquals(listOf("z"), searchMaterialProducts(products, "profiles", "зе", assignments).map { it.id })
    }
}
