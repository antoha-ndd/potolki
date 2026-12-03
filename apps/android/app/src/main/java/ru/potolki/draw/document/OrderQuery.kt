package ru.potolki.draw.document

/** How the order list is sorted. */
enum class OrderSort(val label: String) {
    CreatedDesc("Дата ↓"),
    CreatedAsc("Дата ↑"),
    Client("Клиент"),
    AreaDesc("Площадь ↓"),
    Number("Номер"),
}

/** Stages an order goes through. Empty status means "not chosen yet". */
object OrderStatus {
    val values: List<String> = listOf(
        "Новый", "Консультация", "Замер", "Расчёт", "Договор", "Монтаж", "Завершён", "Отменён",
    )

    /** Reference app shows «Консультация» as one of its stages; the rest is our own list. */
    val unset: String = "Не указан"
}

/**
 * Filtering, search and sorting for the order table. Pure so the behaviour can be checked
 * without a device.
 */
data class OrderQuery(
    val text: String = "",
    val status: String? = null,
    val sort: OrderSort = OrderSort.CreatedDesc,
    /** Когда задан — показываются только заказы этого клиента. */
    val clientId: String? = null,
    /** Период отбора по дате заказа: «не раньше», ISO `yyyy-MM-dd`, включительно. */
    val dateFrom: String? = null,
    /** Период отбора по дате заказа: «не позже», ISO `yyyy-MM-dd`, включительно. */
    val dateTo: String? = null,
    /** Фильтр можно отключить, не теряя значение: отключённый фильтр не применяется. */
    val clientEnabled: Boolean = true,
    val statusEnabled: Boolean = true,
    val dateFromEnabled: Boolean = true,
    val dateToEnabled: Boolean = true,
    /** Режим «Архив»: false — обычные заказы, true — архивные (по умолчанию архив скрыт). */
    val archived: Boolean = false,
) {
    /** Applies the query to the whole list. Клиенты нужны, чтобы искать по клиенту. */
    fun apply(orders: List<Order>, clients: ClientDirectory = ClientDirectory()): List<Order> {
        val needle = text.trim()
        val filtered = orders.filter { order ->
            order.archived == archived &&
                (clientId == null || !clientEnabled || order.clientId == clientId) &&
                (needle.isEmpty() || order.searchText(clients.find(order.clientId)).contains(needle, ignoreCase = true)) &&
                (status == null || !statusEnabled || order.status == status) &&
                (dateFrom == null || !dateFromEnabled || order.date >= dateFrom) &&
                (dateTo == null || !dateToEnabled || order.date <= dateTo)
        }
        return when (sort) {
            // Dates are ISO strings, so a plain comparison orders them correctly.
            OrderSort.CreatedDesc -> filtered.sortedByDescending { it.date }
            OrderSort.CreatedAsc -> filtered.sortedBy { it.date }
            OrderSort.Client -> filtered.sortedBy { clients.find(it.clientId)?.shortName?.lowercase().orEmpty() }
            OrderSort.AreaDesc -> filtered.sortedByDescending { it.totalAreaM2 }
            OrderSort.Number -> filtered.sortedWith(compareByDescending<Order> { it.numberSeries }.thenByDescending { it.number })
        }
    }

    /** Statuses present in the data, so the filter never offers an empty result. */
    fun availableStatuses(orders: List<Order>): List<String> =
        orders.map { it.status }.filter { it.isNotBlank() }.distinct().sorted()

    /** Применяет ли фильтрацию хотя бы один включённый фильтр. */
    val isActive: Boolean
        get() = archived ||
            text.isNotBlank() ||
            (status != null && statusEnabled) ||
            (clientId != null && clientEnabled) ||
            (dateFrom != null && dateFromEnabled) ||
            (dateTo != null && dateToEnabled)

    /** Есть ли выбранное значение хотя бы у одного фильтра (в т.ч. отключённого). */
    val hasSelection: Boolean
        get() = archived || text.isNotBlank() || status != null || clientId != null || dateFrom != null || dateTo != null
}
