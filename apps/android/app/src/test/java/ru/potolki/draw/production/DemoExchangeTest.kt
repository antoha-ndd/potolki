package ru.potolki.draw.production

import org.junit.Assert.*
import org.junit.Test

class DemoExchangeTest {
    @Test fun marksSevenOfTenInEachCategoryAndPreservesDetails() {
        val initial = MaterialCatalog(items = listOf(CatalogItem("own", "other", "Мой")))
            .withStarterProducts()
            .copy(details = mapOf("starter-v1-fabrics-1" to mapOf("stock" to "12"), "own" to mapOf("price" to "5")))
        val marked = initial.withDemoExchangeMarks()
        assertEquals(98, marked.details.count { it.value.isFromCatalogExchange() })
        assertEquals(7, marked.items.filter { it.category == "fabrics" }.count { marked.details[it.id].orEmpty().isFromCatalogExchange() })
        assertEquals("12", marked.details["starter-v1-fabrics-1"]?.get("stock"))
        assertEquals(mapOf("price" to "5"), marked.details["own"])
        assertEquals(marked, marked.withDemoExchangeMarks())
    }
}
