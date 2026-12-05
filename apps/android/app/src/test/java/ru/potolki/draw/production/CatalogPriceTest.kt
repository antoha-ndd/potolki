package ru.potolki.draw.production

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogPriceTest {
    @Test fun priceRequiresAValidDate() {
        assertTrue(validCatalogPrice("", ""))
        assertTrue(validCatalogPrice("12,50", "2026-12-04"))
        assertFalse(validCatalogPrice("12", ""))
        assertFalse(validCatalogPrice("12", "2026-02-30"))
        assertFalse(validCatalogPrice("-1", "2026-12-04"))
        assertFalse(validCatalogPrice("", "2026-12-04"))
    }
}
