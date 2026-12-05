package ru.potolki.draw.production

import org.junit.Assert.assertEquals
import org.junit.Test

class ExchangeReadOnlyTest {
    @Test fun localSavePreservesEntireExchangedRecordAndPersistsLocalChanges() {
        val remote = CatalogItem("r", "other", "Оригинал")
        val local = CatalogItem("l", "other", "Старое")
        val fields = mapOf(CatalogSourceKey to CatalogExchangeSource, "stock" to "3", "image_uri" to "content://old")
        val previous = MaterialCatalog(items = listOf(remote, local), details = mapOf("r" to fields))
        val edited = MaterialCatalog(
            items = listOf(remote.copy(name = "Изменено"), local.copy(name = "Новое")),
            details = mapOf("r" to mapOf("image_uri" to "content://new"), "l" to mapOf("stock" to "4")),
        )
        val result = catalogFromJson(catalogToJson(edited.preservingExchangeValuesFrom(previous)))
        assertEquals(remote, result.items.first { it.id == "r" })
        assertEquals(fields, result.details["r"])
        assertEquals("Новое", result.items.first { it.id == "l" }.name)
        assertEquals("4", result.details["l"]?.get("stock"))
    }
}
