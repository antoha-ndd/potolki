package ru.potolki.draw.document

import org.junit.Assert.*
import org.junit.Test

class OrderPdfDetailsTest {
    @Test fun filenameIncludesClientNumberAndDrawingWithoutForbiddenCharacters() {
        val order = Order(number = 12, numberDisplay = "1/12")
        val client = Client(firstName = "Анна", lastName = "Иванова")
        val name = orderPdfFilename(order, client, DrawingDocument(title = "Зал: кухня"))
        assertTrue(name.contains("Иванова Анна"))
        assertTrue(name.contains("1_12"))
        assertTrue(name.contains("Зал_ кухня"))
        assertFalse(name.contains('/'))
        assertTrue(name.endsWith(".pdf"))
    }

    @Test fun includesOrderAndClientFields() {
        val order = Order(number = 12, comment = "Комментарий", status = "Новый", address = "Адрес заказа")
        val client = Client(firstName = "Анна", phone = "123", email = "a@example.ru", addresses = listOf(ClientAddress("Дом", "Другой адрес")))
        val rows = orderPdfFields(order, client).joinToString("\n") { "${it.first}: ${it.second}" }
        listOf("12", "Комментарий", "Новый", "Адрес заказа", "Анна", "123", "a@example.ru", "Другой адрес").forEach { assertTrue(rows.contains(it)) }
    }
}
