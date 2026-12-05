package ru.potolki.draw.production

import org.junit.Assert.*
import org.junit.Test

class StarterCatalogTest {
    @Test fun addsTenUniqueProductsPerCategoryWithoutInventingCuttingParameters() {
        val existing = CatalogItem("own", "other", "Мой материал")
        val original = MaterialCatalog(items = listOf(existing), details = mapOf(existing.id to mapOf("price" to "10")))
        val seeded = original.withStarterProducts()
        val added = seeded.items - existing
        val categories = "fabrics profiles fasteners platforms rings lighting light_systems curtains inserts harpoons pipes ventilation consumables other".split(" ")

        assertEquals(categories.associateWith { 10 }, added.groupingBy { it.category }.eachCount())
        assertEquals(140, added.map { it.id }.toSet().size)
        assertEquals(140, added.map { Triple(it.category, it.name, it.article) }.toSet().size)
        assertEquals(original.details, seeded.details)
        assertEquals(existing, seeded.items.first())
        assertTrue(seeded.fabrics.isEmpty())
        assertTrue(seeded.profiles.isEmpty())
        assertEquals(seeded, seeded.withStarterProducts())
    }
}
