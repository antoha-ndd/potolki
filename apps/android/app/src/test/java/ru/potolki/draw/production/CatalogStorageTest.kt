package ru.potolki.draw.production

import org.junit.Assert.assertEquals
import org.junit.Test
import org.json.JSONObject

class CatalogStorageTest {
    @Test fun preservesCatalogDetailsAndMaterialCategories() {
        val item = CatalogItem("item-1", "rings", "Кольцо", "R1", "шт.", "Термокольцо")
        val original = MaterialCatalog(items = listOf(item), details = mapOf("item-1" to mapOf("price" to "12,5", "price_date" to "2026-12-04", "Внутренние размеры" to "50 мм")))
        assertEquals(original, catalogFromJson(catalogToJson(original)))
    }

    @Test fun readsOldCatalogWithoutNewFields() {
        assertEquals(MaterialCatalog(), catalogFromJson(JSONObject("{\"fabrics\":[],\"profiles\":[]}")))
    }
}
