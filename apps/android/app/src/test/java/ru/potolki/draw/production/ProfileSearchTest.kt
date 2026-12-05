package ru.potolki.draw.production

import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileSearchTest {
    @Test fun assignedProfilesAppearFirstAndSearchStillFiltersThem() {
        val profiles = listOf(
            MaterialProduct("a", "profiles", "Альфа", "м"),
            MaterialProduct("b", "profiles", "Бета", "м"),
            MaterialProduct("c", "profiles", "Гамма", "м"),
        )
        val assigned = listOf(MaterialAssignment("perimeter", profiles[2]))
        assertEquals(listOf("c", "a", "b"), searchMaterialProducts(profiles, "profiles", "", assigned).map { it.id })
        assertEquals(listOf("a"), searchMaterialProducts(profiles, "profiles", "аль", assigned).map { it.id })
        assertEquals(listOf("c"), searchMaterialProducts(profiles, "profiles", "гам", assigned).map { it.id })
    }
}
