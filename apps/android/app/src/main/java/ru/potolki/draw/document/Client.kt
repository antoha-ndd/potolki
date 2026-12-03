package ru.potolki.draw.document

import java.util.UUID

/** Физлицо и организация заполняются разными полями, поэтому вид хранится явно. */
enum class ClientKind(val label: String) {
    Person("Физлицо"),
    Organization("Организация"),
}

/**
 * Клиент из справочника. Общие поля — телефон и почта; остальные зависят от вида: у физлица
 * это фамилия, имя и отчество, у организации — название, ИНН, КПП, юр. адрес и контактное лицо.
 */
data class ClientAddress(val label: String, val address: String)

data class Client(
    val id: String = UUID.randomUUID().toString(),
    val kind: ClientKind = ClientKind.Person,
    val lastName: String = "",
    val firstName: String = "",
    val middleName: String = "",
    val organizationName: String = "",
    val inn: String = "",
    val kpp: String = "",
    val legalAddress: String = "",
    val contactPerson: String = "",
    val phone: String = "",
    val email: String = "",
    val addresses: List<ClientAddress> = emptyList(),
) {
    /** Короткая подпись для списков: «Иванов Иван» или название организации. */
    val shortName: String
        get() = when (kind) {
            ClientKind.Person -> listOf(lastName, firstName).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Без имени" }
            ClientKind.Organization -> organizationName.ifBlank { "Без названия" }
        }

    /** Полная подпись: с отчеством у физлица и с контактным лицом у организации. */
    val fullName: String
        get() = when (kind) {
            ClientKind.Person -> listOf(lastName, firstName, middleName).filter { it.isNotBlank() }
                .joinToString(" ").ifBlank { "Без имени" }
            ClientKind.Organization -> buildString {
                append(shortName)
                if (contactPerson.isNotBlank()) append(" · ").append(contactPerson)
            }
        }

    /** Текст для поиска и проверки дублей. */
    val searchText: String
        get() = listOf(
            lastName, firstName, middleName, organizationName, inn, kpp, legalAddress, contactPerson, phone, email,
        ).joinToString(" ")

    /** Обязательное поле вида: без него клиента нельзя сохранить. */
    val isComplete: Boolean
        get() = when (kind) {
            ClientKind.Person -> lastName.isNotBlank() || firstName.isNotBlank()
            ClientKind.Organization -> organizationName.isNotBlank()
        }

    fun rename(kind: ClientKind): Client = copy(kind = kind)
}

/** Справочник клиентов: общий для всех заказов на устройстве. */
data class ClientDirectory(val clients: List<Client> = emptyList()) {
    fun find(id: String?): Client? = clients.firstOrNull { it.id == id }

    /** Возвращает справочник и сохранённого клиента: новый или обновлённый по id. */
    fun save(client: Client): ClientDirectory =
        if (clients.any { it.id == client.id }) copy(clients = clients.map { if (it.id == client.id) client else it })
        else copy(clients = clients + client)

    fun remove(id: String): ClientDirectory = copy(clients = clients.filterNot { it.id == id })

    /** Поиск по любому полю; пустой запрос возвращает весь справочник. */
    fun search(query: String): List<Client> {
        val needle = query.trim()
        if (needle.isEmpty()) return clients
        return clients.filter { it.searchText.contains(needle, ignoreCase = true) }
    }

    /** Клиент с такими же данными уже есть — второй раз заводить не нужно. */
    fun findDuplicate(client: Client): Client? = clients.firstOrNull { existing ->
        existing.id != client.id && existing.searchText.trim().equals(client.searchText.trim(), ignoreCase = true) &&
            existing.searchText.isNotBlank()
    }
}
