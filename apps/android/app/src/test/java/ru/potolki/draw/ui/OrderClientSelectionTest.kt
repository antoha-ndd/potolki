package ru.potolki.draw.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.potolki.draw.document.*

class OrderClientSelectionTest {
    @Test fun selectsOnlyUnambiguousClientAddress() {
        val order = Order(address = "Существующий адрес")
        val client = Client(id = "c", addresses = listOf(ClientAddress("", "Новый адрес")))
        assertEquals("Новый адрес", order.withSelectedClient(client).address)
        assertEquals("Существующий адрес", order.withSelectedClient(client.copy(addresses = emptyList())).address)
        assertEquals("Существующий адрес", order.withSelectedClient(client.copy(addresses = client.addresses + ClientAddress("", "Второй"))).address)
        assertEquals("Существующий адрес", order.withSelectedClient(null).address)
        assertEquals("Существующий адрес", order.copy(clientId = "c").withSelectedClient(client).address)
    }
}
