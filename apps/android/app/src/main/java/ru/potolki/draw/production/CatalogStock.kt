package ru.potolki.draw.production

// The exchange importer marks received records with this pair in their catalog details.
internal const val CatalogSourceKey = "source"
internal const val CatalogExchangeSource = "exchange"

internal fun Map<String, String>.isFromCatalogExchange(): Boolean = this[CatalogSourceKey] == CatalogExchangeSource

internal fun validCatalogStock(value: String): Boolean {
    if (value.isBlank()) return true
    val number = value.trim().replace(',', '.').toDoubleOrNull()
    return number != null && number.isFinite() && number >= 0
}

internal fun MaterialCatalog.preservingExchangeValuesFrom(previous: MaterialCatalog): MaterialCatalog {
    val exchanged = previous.details.filterValues { it.isFromCatalogExchange() }
    if (exchanged.isEmpty()) return this
    val ids = exchanged.keys
    return copy(
        items = items.filterNot { it.id in ids } + previous.items.filter { it.id in ids },
        fabrics = fabrics.filterNot { it.id in ids } + previous.fabrics.filter { it.id in ids },
        profiles = profiles.filterNot { it.id in ids } + previous.profiles.filter { it.id in ids },
        details = details + exchanged,
    )
}
