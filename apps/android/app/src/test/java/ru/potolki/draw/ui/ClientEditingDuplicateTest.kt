package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.Client
import ru.potolki.draw.document.ClientDirectory

class ClientEditingDuplicateTest {
    @Test fun existingDuplicateDoesNotPreventEditingOtherFields() {
        val original = Client(id = "1", firstName = "Анна", phone = "79991234567")
        val other = Client(id = "2", firstName = "Ольга", phone = "79991234567")
        val directory = ClientDirectory(listOf(original, other))
        assertNull(findNewMatchingClient(directory, original, original.copy(email = "new@example.ru")))
    }

    @Test fun newMatchesAndNewClientsAreStillBlocked() {
        val original = Client(id = "1", firstName = "Анна")
        val other = Client(id = "2", firstName = "Ольга", email = "used@example.ru")
        val directory = ClientDirectory(listOf(original, other))
        assertEquals(other, findNewMatchingClient(directory, original, original.copy(email = "used@example.ru")))
        assertEquals(other, findNewMatchingClient(directory, null, Client(id = "3", email = "used@example.ru")))
    }
}
