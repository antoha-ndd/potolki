package ru.potolki.draw.document

import java.time.LocalDate
import java.util.UUID

private fun newOrderId(): String = UUID.randomUUID().toString()

/**
 * One order from the survey: a client, an address and the ceilings measured there.
 * A ceiling is the drawing itself, so the hierarchy is order → ceilings → drawing content.
 */
/**
 * Order fields a surveyor actually fills in. The set follows what the reference app collects:
 * order data (title, address, source, status, dates) and client contacts.
 */
data class Order(
    val id: String = newOrderId(),
    /** Порядковая часть номера. */
    val number: Int = 0,
    /** Клиент из справочника; пусто, пока его не выбрали. */
    val clientId: String? = null,
    val address: String = "",
    val comment: String = "",
    /** Stage of the order; empty means it was not chosen yet. */
    val status: String = "",
    val date: String = LocalDate.now().toString(),
    /** Survey appointment, free text because the shop writes it the way it likes. */
    val surveyDate: String = "",
    val installDate: String = "",
    /** Заказ в архиве: по умолчанию скрыт из списка, виден только с фильтром «Архив». */
    val archived: Boolean = false,
    val ceilings: List<DrawingDocument> = listOf(DrawingDocument(title = "Потолок 1")),
    val activeCeilingId: String = ceilings.first().id,
    val numberDeviceCode: String = "",
    val numberPrefix: String = "",
    val numberDisplay: String = "",
) {
    init {
        require(ceilings.isNotEmpty()) { "У заказа должен быть хотя бы один потолок" }
        require(ceilings.any { it.id == activeCeilingId }) { "Активный потолок отсутствует" }
    }

    val current: DrawingDocument get() = ceilings.first { it.id == activeCeilingId }

    val numberLabel: String get() = numberDisplay.ifEmpty { formatOrderNumber(numberPrefix, numberDeviceCode, number) }
    internal val numberSeries: String get() = orderNumberSeries(numberPrefix, numberDeviceCode)
    val displayName: String get() = if (number > 0) "Заказ №$numberLabel" else "Заказ"

    /** Total area of every ceiling in the order, in square metres, openings subtracted. */
    val totalAreaM2: Double get() = ceilings.sumOf { it.netAreaCm2 } / 10_000.0

    /** Total perimeter of every ceiling in the order, in metres, openings included. */
    val totalPerimeterM: Double get() = ceilings.sumOf { it.netPerimeterCm } / 100.0

    /** Ceilings that actually have a contour, which is what a signature and an estimate need. */
    val measuredCeilings: Int get() = ceilings.count { it.base != null }

    fun select(id: String): Order = if (ceilings.any { it.id == id }) copy(activeCeilingId = id) else this

    /** Replaces a stored ceiling, or appends a new one and makes it active. */
    fun save(document: DrawingDocument): Order =
        if (ceilings.any { it.id == document.id }) {
            copy(ceilings = ceilings.map { if (it.id == document.id) document else it })
        } else {
            copy(ceilings = ceilings + document, activeCeilingId = document.id)
        }

    fun addCeiling(title: String = "Потолок ${ceilings.size + 1}"): Order =
        save(DrawingDocument(title = title.trim().ifEmpty { "Потолок ${ceilings.size + 1}" }))

    fun renameCeiling(id: String, title: String): Order {
        val clean = title.trim().take(80)
        if (clean.isEmpty()) return this
        return copy(ceilings = ceilings.map { if (it.id == id) it.copy(title = clean) else it })
    }

    /**
     * Removes a ceiling and picks a neighbour. The last one stays: an order always needs somewhere
     * to draw, and an order without ceilings cannot exist.
     */
    fun removeCeiling(id: String): Order {
        val index = ceilings.indexOfFirst { it.id == id }
        if (index == -1) return this
        val remaining = ceilings.filterNot { it.id == id }
        if (remaining.isEmpty()) return this
        val nextId = if (activeCeilingId == id) remaining[index.coerceAtMost(remaining.lastIndex)].id else activeCeilingId
        return copy(ceilings = remaining, activeCeilingId = nextId)
    }

    /** Copies a ceiling with a fresh identifier so both can be edited independently. */
    fun duplicateCeiling(id: String): Order {
        val source = ceilings.firstOrNull { it.id == id } ?: return this
        val copy = source.copy(
            id = UUID.randomUUID().toString(),
            title = "${source.title} копия".take(80),
        )
        val index = ceilings.indexOfFirst { it.id == id }
        val result = ceilings.toMutableList().apply { add(index + 1, copy) }
        return copy(ceilings = result, activeCeilingId = copy.id)
    }

    /** Текст заказа для поиска; данные клиента добавляет проект. */
    fun searchText(client: Client?): String = listOf(
        displayName, number.toString(), address, comment, status, date, surveyDate, installDate,
        client?.searchText.orEmpty(),
    ).joinToString(" ")

    val hasContent: Boolean get() = ceilings.any { it.base != null }
}

/**
 * Every order on the device plus which one is open. Kept free of Android types so the navigation
 * rules can be tested directly.
 */
data class Project(
    val orders: List<Order> = listOf(Order(number = 1)),
    val activeOrderId: String = orders.first().id,
    /** Справочник клиентов общий для всех заказов. */
    val clients: ClientDirectory = ClientDirectory(),
) {
    init {
        require(orders.isNotEmpty()) { "Должен быть хотя бы один заказ" }
        require(orders.any { it.id == activeOrderId }) { "Активный заказ отсутствует" }
    }

    val current: Order get() = orders.first { it.id == activeOrderId }

    fun select(id: String): Project = if (orders.any { it.id == id }) copy(activeOrderId = id) else this

    fun save(order: Order): Project =
        if (orders.any { it.id == order.id }) copy(orders = orders.map { if (it.id == order.id) order else it })
        else copy(orders = orders + order, activeOrderId = order.id)

    /** Клиент заказа, если он выбран и ещё есть в справочнике. */
    fun clientOf(order: Order): Client? = clients.find(order.clientId)

    fun saveClient(client: Client): Project = copy(clients = clients.save(client))

    /** Удаление клиента не ломает заказы: у них просто пропадает ссылка. */
    fun removeClient(id: String): Project = copy(
        orders = orders.map { if (it.clientId == id) it.copy(clientId = null) else it },
        clients = clients.remove(id),
    )

    /** Следующий по порядку номер: заказы нумеруются сами, спрашивать название не нужно. */
    val nextNumber: Int get() = (orders.maxOfOrNull { it.number } ?: 0) + 1

    fun newOrder(): Project = save(Order(number = nextNumber))

    /**
     * Нумерует старый список по порядку. Новые заказы получают постоянный номер при записи в БД.
     */
    fun renumbered(): Project {
        if (orders.any { it.numberDeviceCode.isNotEmpty() }) return this
        if (orders.withIndex().all { (index, order) -> order.number == index + 1 }) return this
        return copy(orders = orders.mapIndexed { index, order -> order.copy(number = index + 1) })
    }

    fun remove(id: String): Project {
        val index = orders.indexOfFirst { it.id == id }
        if (index == -1) return this
        val remaining = orders.filterNot { it.id == id }
        // The last order is kept: the app always opens somewhere.
        if (remaining.isEmpty()) return this
        val nextId = if (activeOrderId == id) remaining[index.coerceAtMost(remaining.lastIndex)].id else activeOrderId
        return copy(orders = remaining, activeOrderId = nextId)
    }

    /** Помещает заказ в архив или возвращает из него, не трогая содержимое. */
    fun setArchived(id: String, archived: Boolean): Project =
        copy(orders = orders.map { if (it.id == id) it.copy(archived = archived) else it })

    /** Total area across every order, for the summary on the order list. */
    val totalAreaM2: Double get() = orders.sumOf { it.totalAreaM2 }
}
