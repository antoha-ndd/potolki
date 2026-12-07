package ru.potolki.draw.production

import org.junit.Assert.*
import org.junit.Test

class CatalogStockTest {
    @Test fun acceptsBlankZeroAndFractionalNonnegativeStock() {
        listOf("", " ", "0", "12,5", "12.5").forEach { assertTrue(it, validCatalogStock(it)) }
        listOf("-1", "NaN", "Infinity", "много").forEach { assertFalse(it, validCatalogStock(it)) }
    }

    @Test fun localSavePreservesExchangeValuesAndAllowsLocalEdits() {
        val exchange = mapOf(
            CatalogSourceKey to CatalogExchangeSource, "price" to "125,5", "price_date" to "2026-12-04",
        )
        val previous = MaterialCatalog(details = mapOf("remote" to exchange, "local" to mapOf("stock" to "2")))
        val edited = previous.copy(details = mapOf(
            "remote" to mapOf("price" to "1", "stock" to "99", "image_uri" to "content://example/image"),
            "local" to mapOf("stock" to "4"),
        ))

        val saved = catalogFromJson(catalogToJson(edited.preservingExchangeValuesFrom(previous)))
        assertEquals(exchange, saved.details["remote"])
        assertEquals("4", saved.details["local"]?.get("stock"))
        assertTrue(saved.details.getValue("remote").isFromCatalogExchange())
        assertFalse(saved.details.getValue("local").isFromCatalogExchange())
    }
}
