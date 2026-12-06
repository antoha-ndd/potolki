package ru.potolki.draw.document

internal fun orderPdfFilename(order: Order, client: Client?, drawing: DrawingDocument): String {
    val parts = listOf(client?.fullName?.takeUnless { it == "Без имени" } ?: "Клиент", "№${order.numberLabel}", drawing.title)
    val name = parts.joinToString(" · ").replace(Regex("[\\p{Cntrl}\\\\/:*?\"<>|]"), "_")
        .take(180).trimEnd('.', ' ').ifBlank { "Заказ" }
    return "$name.pdf"
}

internal fun orderPdfFields(order: Order, client: Client?): List<Pair<String, String>> = buildList {
    fun field(label: String, value: String?) { add(label to value.orEmpty().ifBlank { "—" }) }
    field("Номер заказа", order.numberLabel)
    field("Дата заказа", order.date)
    field("Дата замера", order.surveyDate)
    field("Дата монтажа", order.installDate)
    field("Статус", order.status)
    field("Архив", if (order.archived) "Да" else "Нет")
    field("Адрес заказа", order.address)
    field("Комментарий", order.comment)
    field("Клиент", client?.fullName)
    if (client != null) {
        field("Тип клиента", client.kind.label)
        field("Фамилия", client.lastName); field("Имя", client.firstName); field("Отчество", client.middleName)
        field("Организация", client.organizationName); field("ИНН", client.inn); field("КПП", client.kpp)
        field("Юридический адрес", client.legalAddress); field("Контактное лицо", client.contactPerson)
        field("Телефон", client.phone); field("Электронная почта", client.email)
        client.addresses.forEachIndexed { index, address -> field("Адрес клиента ${index + 1}", listOf(address.label, address.address).filter { it.isNotBlank() }.joinToString(" · ")) }
    }
}
