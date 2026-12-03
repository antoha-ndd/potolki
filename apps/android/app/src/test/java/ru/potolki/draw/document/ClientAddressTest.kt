package ru.potolki.draw.document

import org.junit.Assert.assertEquals
import org.junit.Test

class ClientAddressTest {
    @Test fun `client keeps multiple named addresses`() {
        val addresses = listOf(ClientAddress("Дом", "г. Калининград"), ClientAddress("Работа", "ул. Мира"))
        assertEquals(addresses, Client(addresses = addresses).copy(firstName = "Анна").addresses)
    }
}
