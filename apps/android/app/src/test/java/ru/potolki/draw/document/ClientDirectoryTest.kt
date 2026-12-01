package ru.potolki.draw.document

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Справочник клиентов: физлицо и организация, поиск, дубли, сохранение. */
class ClientDirectoryTest {
    private val person = Client(
        kind = ClientKind.Person, lastName = "Иванов", firstName = "Иван", middleName = "Петрович",
        phone = "+79001112233", email = "ivanov@mail.ru",
    )
    private val organization = Client(
        kind = ClientKind.Organization, organizationName = "ООО Ромашка", inn = "7701234567", kpp = "770101001",
        legalAddress = "Москва, Ленина 5", contactPerson = "Петров Пётр", phone = "+79004445566",
    )

    @Test
    fun `a person is named by surname and first name`() {
        assertEquals("Иванов Иван", person.shortName)
        assertEquals("Иванов Иван Петрович", person.fullName)
    }

    @Test
    fun `an organization is named by its title and keeps the contact`() {
        assertEquals("ООО Ромашка", organization.shortName)
        assertEquals("ООО Ромашка · Петров Пётр", organization.fullName)
    }

    @Test
    fun `an empty card still has a readable name`() {
        assertEquals("Без имени", Client().shortName)
        assertEquals("Без названия", Client(kind = ClientKind.Organization).shortName)
    }

    @Test
    fun `each kind requires its own field`() {
        // Физлицу нужна фамилия или имя, организации — название.
        assertTrue(!Client().isComplete)
        assertTrue(Client(lastName = "Иванов").isComplete)
        assertTrue(Client(firstName = "Иван").isComplete)
        assertTrue(!Client(kind = ClientKind.Organization).isComplete)
        assertTrue(Client(kind = ClientKind.Organization, organizationName = "ООО Ромашка").isComplete)
        // Название организации не делает карточку физлица заполненной.
        assertTrue(!Client(kind = ClientKind.Person, organizationName = "ООО Ромашка").isComplete)
    }

    @Test
    fun `saving appends and then replaces by id`() {
        var directory = ClientDirectory()
        directory = directory.save(person)
        assertEquals(1, directory.clients.size)
        val edited = person.copy(phone = "+70000000000")
        directory = directory.save(edited)
        assertEquals(1, directory.clients.size)
        assertEquals("+70000000000", directory.find(person.id)?.phone)
    }

    @Test
    fun `search looks in any field`() {
        val directory = ClientDirectory(listOf(person, organization))
        assertEquals(1, directory.search("Иванов").size)
        assertEquals(1, directory.search("ромашка").size)
        assertEquals(1, directory.search("7701234567").size)
        assertEquals(1, directory.search("+7900444").size)
        assertEquals(2, directory.search("").size)
        assertTrue(directory.search("космодром").isEmpty())
    }

    @Test
    fun `removing a client keeps the rest`() {
        val directory = ClientDirectory(listOf(person, organization)).remove(person.id)
        assertEquals(1, directory.clients.size)
        assertEquals(organization.id, directory.clients.single().id)
    }

    @Test
    fun `a duplicate is detected and editing itself is not a duplicate`() {
        val directory = ClientDirectory(listOf(person))
        val same = Client(lastName = "Иванов", firstName = "Иван", middleName = "Петрович",
            phone = "+79001112233", email = "ivanov@mail.ru")
        assertNotEquals(person.id, same.id)
        assertEquals(person.id, directory.findDuplicate(same)?.id)
        // Та же карточка после правки не считается дублем самой себя.
        assertEquals(null, directory.findDuplicate(person.copy(phone = "+70000000000")))
    }

    @Test
    fun `switching the kind keeps the filled fields`() {
        val asOrganization = person.rename(ClientKind.Organization)
        assertEquals(ClientKind.Organization, asOrganization.kind)
        assertEquals("Иванов", asOrganization.lastName)
    }

    @Test
    fun `orders keep a reference and survive the client being removed`() {
        val order = Order(number = 1, clientId = person.id)
        var project = Project(orders = listOf(order)).saveClient(person)
        assertEquals(person.id, project.clientOf(order)?.id)
        // Удаление клиента не ломает заказ: ссылка просто пропадает.
        project = project.removeClient(person.id)
        assertEquals(null, project.clientOf(project.orders.single()))
        assertEquals(0, project.clients.clients.size)
    }

    @Test
    fun `the directory and references survive a round trip through storage`() {
        val order = Order(number = 1, clientId = organization.id)
        val project = Project(orders = listOf(order)).saveClient(organization)
        val restored = ProjectJson.decode(ProjectJson.encode(project))
        assertEquals(1, restored.clients.clients.size)
        assertEquals(organization, restored.clients.clients.single())
        assertEquals(organization.id, restored.orders.single().clientId)
    }

    @Test
    fun `data written before the directory existed still opens`() {
        // Заказ старого вида содержал имя клиента текстом; справочника не было вовсе.
        val json = """{"activeOrderId":"o1","orders":[{"id":"o1","number":1,"date":"2026-01-01",
            "activeCeilingId":"c1","ceilings":[{"id":"c1","title":"Потолок 1","contours":[],"objects":[],
            "notes":[],"seams":[],"formHistory":[],"euroKraabMarks":[],"levels":[]}]}]}"""
        val project = ProjectJson.decode(json)
        assertEquals(1, project.orders.size)
        assertEquals(null, project.orders.single().clientId)
        assertEquals(0, project.clients.clients.size)
    }
}
