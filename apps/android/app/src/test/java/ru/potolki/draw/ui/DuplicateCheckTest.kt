package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.Client
import ru.potolki.draw.document.ClientAddress
import ru.potolki.draw.document.ClientDirectory
import ru.potolki.draw.document.ClientKind

class DuplicateCheckTest {
    @Test fun addressesIgnoreCaseAndSpacingButNotApartmentNumbers() {
        val addresses = listOf(ClientAddress("", "г. Калининград, ул. Мира, д. 5"))
        assertTrue(addressAlreadyExists("  Г.  Калининград ,  УЛ. МИРА, Д. 5  ", addresses))
        assertFalse(addressAlreadyExists("г. Калининград, ул. Мира, д. 5, кв. 2", addresses))
        assertFalse(addressAlreadyExists("   ", addresses))
    }

    @Test fun onlyNewDuplicateAddressPairsBlockSaving() {
        fun address(value: String) = ClientAddress("", value)
        val existing = listOf(address("Мира 1"), address("мира  1"))
        assertFalse(hasNewDuplicateAddresses(existing, existing))
        assertTrue(hasNewDuplicateAddresses(existing, existing + address("МИРА 1")))
        assertTrue(hasNewDuplicateAddresses(emptyList(), existing))
        assertFalse(hasNewDuplicateAddresses(existing, listOf(address("Мира 1"), address("Мира 2"))))
    }

    @Test fun clientsMatchStrongIdentifiersAndExcludeThemselves() {
        val original = Client(id = "1", lastName = "Иванов", firstName = "Иван", middleName = "Иванович", phone = "+7 (999) 123-45-67", email = "A@EXAMPLE.RU")
        val directory = ClientDirectory(listOf(original))
        assertNull(findMatchingClient(directory, original.copy(phone = "89991234567")))
        assertEquals(original, findMatchingClient(directory, Client(id = "2", phone = "8 999 123 45 67")))
        assertEquals(original, findMatchingClient(directory, Client(id = "2", email = " a@example.ru ")))
        assertEquals(original, findMatchingClient(directory, Client(id = "2", lastName = "иванов", firstName = "иван", middleName = "иванович")))
        assertNull(findMatchingClient(directory, Client(id = "2", lastName = "Иванов", firstName = "Иван")))
        assertNull(findMatchingClient(directory, Client(id = "2", phone = "123")))
    }

    @Test fun organizationsWithDifferentBranchesAreNotBlockedByInnAlone() {
        val company = Client(id = "1", kind = ClientKind.Organization, organizationName = "Априори", inn = "1234567890", kpp = "123456789")
        val directory = ClientDirectory(listOf(company))
        assertEquals(company, findMatchingClient(directory, Client(id = "2", kind = ClientKind.Organization, inn = company.inn, kpp = company.kpp)))
        assertNull(findMatchingClient(directory, Client(id = "2", kind = ClientKind.Organization, inn = company.inn, kpp = "987654321", organizationName = "Филиал")))
    }
}
