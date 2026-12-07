package ru.potolki.draw.ui

import java.util.Locale
import ru.potolki.draw.document.Client
import ru.potolki.draw.document.ClientAddress
import ru.potolki.draw.document.ClientDirectory
import ru.potolki.draw.document.ClientKind

private fun normalizedText(value: String): String =
    value.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

private fun addressKey(value: String): String =
    normalizedText(value).replace(Regex("\\s*([,.])\\s*"), "$1")

internal fun addressAlreadyExists(value: String, addresses: List<ClientAddress>): Boolean {
    val key = addressKey(value)
    return key.isNotEmpty() && addresses.any { addressKey(it.address) == key }
}

internal fun hasNewDuplicateAddresses(original: List<ClientAddress>, edited: List<ClientAddress>): Boolean {
    fun counts(addresses: List<ClientAddress>): Map<String, Int> =
        addresses.map { addressKey(it.address) }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount()
    val previous = counts(original)
    return counts(edited).any { (key, count) -> count > 1 && count > (previous[key] ?: 0) }
}

private fun phoneKey(value: String): String {
    val digits = value.filter { it in '0'..'9' }
    if (digits.length == 11 && digits.first() in "78") return "7" + digits.drop(1)
    return digits
}

internal fun findMatchingClient(directory: ClientDirectory, client: Client): Client? {
    val phone = phoneKey(client.phone)
    val email = normalizedText(client.email)
    return directory.clients.firstOrNull { existing ->
        if (existing.id == client.id) return@firstOrNull false
        val samePhone = phone.length >= 10 && phone == phoneKey(existing.phone)
        val sameEmail = email.isNotEmpty() && email == normalizedText(existing.email)
        val samePerson = client.kind == ClientKind.Person && existing.kind == ClientKind.Person &&
            listOf(client.lastName, client.firstName, client.middleName).all { it.isNotBlank() } &&
            listOf(client.lastName, client.firstName, client.middleName).map(::normalizedText) ==
            listOf(existing.lastName, existing.firstName, existing.middleName).map(::normalizedText)
        val sameInn = client.kind == ClientKind.Organization && existing.kind == ClientKind.Organization &&
            client.inn.trim().length in listOf(10, 12) && client.inn.trim().all { it in '0'..'9' } &&
            client.inn.trim() == existing.inn.trim() &&
            (client.kpp.isBlank() || existing.kpp.isBlank() || client.kpp.trim() == existing.kpp.trim())
        val sameCompany = client.kind == ClientKind.Organization && existing.kind == ClientKind.Organization &&
            client.organizationName.isNotBlank() &&
            normalizedText(client.organizationName) == normalizedText(existing.organizationName) &&
            (client.inn.isBlank() || existing.inn.isBlank() || client.inn.trim() == existing.inn.trim()) &&
            (client.kpp.isBlank() || existing.kpp.isBlank() || client.kpp.trim() == existing.kpp.trim())
        samePhone || sameEmail || samePerson || sameInn || sameCompany
    }
}

internal fun findNewMatchingClient(directory: ClientDirectory, original: Client?, edited: Client): Client? =
    directory.clients.firstOrNull { existing ->
        val one = ClientDirectory(listOf(existing))
        findMatchingClient(one, edited) != null &&
            (original == null || findMatchingClient(one, original) == null)
    }
