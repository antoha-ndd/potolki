package ru.potolki.draw.document

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.potolki.draw.geometry.DrawingForms

/** Search, filters and sorting of the order table. */
class OrderQueryTest {
    private val ivanov = Client(kind = ClientKind.Person, lastName = "Иванов", firstName = "Иван", phone = "+79001112233")
    private val petrov = Client(kind = ClientKind.Person, lastName = "Петров", firstName = "Пётр")
    private val sidorov = Client(kind = ClientKind.Organization, organizationName = "ООО Сидоров", inn = "7709999999")
    private val lowercaseIvanov = Client(kind = ClientKind.Person, lastName = "иванов", firstName = "иван")
    private val directory = ClientDirectory(listOf(ivanov, petrov, sidorov, lowercaseIvanov))

    private fun order(
        number: Int,
        clientId: String? = null,
        status: String = "",
        date: String = "2026-11-01",
        area: Double = 0.0,
        address: String = "",
        comment: String = "",
        archived: Boolean = false,
    ): Order {
        val ceiling = DrawingDocument(
            title = "Потолок 1",
            base = if (area > 0) DrawingContour(vertices = DrawingForms.rectangle(area, 100.0), closed = true) else null,
        )
        return Order(
            number = number, clientId = clientId, status = status, date = date,
            address = address, comment = comment, archived = archived,
            ceilings = listOf(ceiling), activeCeilingId = ceiling.id,
        )
    }

    private val orders = listOf(
        order(1, clientId = ivanov.id, status = "Замер", date = "2026-11-05", address = "Ленина 5"),
        order(2, clientId = petrov.id, status = "Договор", date = "2026-11-10", area = 400.0),
        order(3, clientId = lowercaseIvanov.id, status = "Замер", date = "2026-11-01", comment = "угол сложный"),
        order(4, clientId = sidorov.id, date = "2026-10-20", area = 200.0),
    )

    private fun visible(query: OrderQuery) = query.apply(orders, directory)

    @Test
    fun `archived orders are hidden from the normal list`() {
        val withArchive = orders + order(5, status = "Замер", archived = true)
        val shown = OrderQuery().apply(withArchive, directory)
        assertEquals(4, shown.size)
        assertEquals(0, shown.count { it.archived })
    }

    @Test
    fun `the archive filter shows only archived orders`() {
        val withArchive = orders + order(5, archived = true) + order(6, archived = true)
        val shown = OrderQuery(archived = true).apply(withArchive, directory)
        assertEquals(2, shown.size)
        assertTrue(shown.all { it.archived })
    }

    @Test
    fun `the archive mode counts as an active filter`() {
        assertTrue(OrderQuery(archived = true).isActive)
        assertTrue(OrderQuery(archived = true).hasSelection)
        assertTrue(!OrderQuery().isActive)
    }

    @Test
    fun `archived flag survives the JSON round trip`() {
        val project = Project(orders = listOf(order(7, archived = true)))
        val restored = ProjectJson.decode(ProjectJson.encode(project))
        assertTrue(restored.orders.single().archived)
    }

    @Test
    fun `search finds orders by the client from the directory`() {
        // Имя клиента лежит в справочнике, но искать по нему нужно.
        assertEquals(2, visible(OrderQuery(text = "иванов")).size)
        assertEquals(1, visible(OrderQuery(text = "Сидоров")).size)
        assertEquals(1, visible(OrderQuery(text = "7709999999")).size)
        assertEquals(1, visible(OrderQuery(text = "7900111")).size)
    }

    @Test
    fun `search looks at the order itself`() {
        assertEquals(1, visible(OrderQuery(text = "Ленина")).size)
        assertEquals(1, visible(OrderQuery(text = "сложный")).size)
        assertEquals(1, visible(OrderQuery(text = "№2")).size)
    }

    @Test
    fun `search ignores case and surrounding spaces`() {
        assertEquals(2, visible(OrderQuery(text = "  ИВАНОВ  ")).size)
    }

    @Test
    fun `an empty query keeps everything`() {
        assertEquals(orders.size, visible(OrderQuery()).size)
    }

    @Test
    fun `an unmatched query returns nothing`() {
        assertTrue(visible(OrderQuery(text = "космодром")).isEmpty())
    }

    @Test
    fun `the status filter keeps only that stage`() {
        val measured = visible(OrderQuery(status = "Замер"))
        assertEquals(2, measured.size)
        assertTrue(measured.all { it.status == "Замер" })
    }

    @Test
    fun `search and status apply together`() {
        assertEquals(2, visible(OrderQuery(text = "иванов", status = "Замер")).size)
        assertTrue(visible(OrderQuery(text = "Петров", status = "Замер")).isEmpty())
    }

    @Test
    fun `the client filter keeps only that client's orders`() {
        // «Иванов» и «иванов» — разные карточки, поэтому фильтр по id даёт ровно один заказ.
        val byClient = visible(OrderQuery(clientId = ivanov.id))
        assertEquals(1, byClient.size)
        assertTrue(byClient.all { it.clientId == ivanov.id })
        assertTrue(visible(OrderQuery(clientId = "missing")).isEmpty())
    }

    @Test
    fun `the client filter combines with search and status`() {
        assertEquals(1, visible(OrderQuery(clientId = ivanov.id, status = "Замер")).size)
        assertTrue(visible(OrderQuery(clientId = ivanov.id, text = "Петров")).isEmpty())
    }

    @Test
    fun `the date range keeps only orders inside the period`() {
        // Даты: 2026-11-05, 2026-11-10, 2026-11-01, 2026-10-20.
        assertEquals(2, visible(OrderQuery(dateFrom = "2026-11-05")).size)
        assertEquals(1, visible(OrderQuery(dateTo = "2026-10-20")).size)
        assertEquals(2, visible(OrderQuery(dateFrom = "2026-11-05", dateTo = "2026-11-10")).size)
    }

    @Test
    fun `date boundaries are inclusive`() {
        // Одна и та же дата как «с» и «по» должна отдать заказ ровно этой даты.
        assertEquals(1, visible(OrderQuery(dateFrom = "2026-11-05", dateTo = "2026-11-05")).size)
        assertTrue(visible(OrderQuery(dateFrom = "2026-11-05", dateTo = "2026-11-05")).all { it.date == "2026-11-05" })
    }

    @Test
    fun `a disabled filter remembers its value but does not filter`() {
        // Клиент задан, но отключён — заказы не сужаются.
        assertEquals(orders.size, visible(OrderQuery(clientId = ivanov.id, clientEnabled = false)).size)
        // Включили — снова фильтрует.
        assertEquals(1, visible(OrderQuery(clientId = ivanov.id, clientEnabled = true)).size)
        // Отключённые статус и даты тоже не применяются.
        assertEquals(orders.size, visible(OrderQuery(status = "Замер", statusEnabled = false)).size)
        assertEquals(orders.size, visible(OrderQuery(dateFrom = "2026-11-01", dateFromEnabled = false)).size)
    }

    @Test
    fun `a disabled filter is not active but is still a selection`() {
        val disabled = OrderQuery(status = "Замер", statusEnabled = false)
        assertTrue(!disabled.isActive)
        assertTrue(disabled.hasSelection)
        assertTrue(!OrderQuery().hasSelection)
    }

    @Test
    fun `sorting by date works in both directions`() {
        val newest = visible(OrderQuery(sort = OrderSort.CreatedDesc))
        assertEquals(listOf("2026-11-10", "2026-11-05", "2026-11-01", "2026-10-20"), newest.map { it.date })
        val oldest = visible(OrderQuery(sort = OrderSort.CreatedAsc))
        assertEquals(listOf("2026-10-20", "2026-11-01", "2026-11-05", "2026-11-10"), oldest.map { it.date })
    }

    @Test
    fun `sorting by client uses the directory names`() {
        val byClient = visible(OrderQuery(sort = OrderSort.Client))
        // Сортировка идёт по имени в нижнем регистре, поэтому оба «Иванова» стоят рядом.
        assertEquals(listOf("иванов иван", "иванов иван", "ооо сидоров", "петров пётр"),
            byClient.map { directory.find(it.clientId)?.shortName?.lowercase() })
    }

    @Test
    fun `sorting by area puts the largest first`() {
        val byArea = visible(OrderQuery(sort = OrderSort.AreaDesc))
        // The helper builds area × 100 cm, so the largest order is the 400 cm one.
        assertEquals(40_000.0, byArea.first().ceilings.first().base!!.areaCm2, 1e-9)
        assertTrue(byArea.first().totalAreaM2 >= byArea.last().totalAreaM2)
    }

    @Test
    fun `sorting by number keeps the newest order first`() {
        assertEquals(listOf(4, 3, 2, 1), visible(OrderQuery(sort = OrderSort.Number)).map { it.number })
    }

    @Test
    fun `sorting does not lose rows`() {
        for (sort in OrderSort.entries) {
            assertEquals("сортировка $sort потеряла строки", orders.size, visible(OrderQuery(sort = sort)).size)
        }
    }

    @Test
    fun `available statuses come from the data only`() {
        assertEquals(listOf("Договор", "Замер"), visible(OrderQuery()).let { OrderQuery().availableStatuses(it) })
        assertTrue(OrderQuery().availableStatuses(listOf(order(9))).isEmpty())
    }

    @Test
    fun `the query reports whether it filters anything`() {
        assertTrue(!OrderQuery().isActive)
        assertTrue(OrderQuery(text = "а").isActive)
        assertTrue(OrderQuery(status = "Замер").isActive)
        assertTrue(OrderQuery(clientId = "c1").isActive)
        assertTrue(OrderQuery(dateFrom = "2026-11-01").isActive)
        assertTrue(OrderQuery(dateTo = "2026-11-30").isActive)
    }

    @Test
    fun `order fields survive a round trip through storage`() {
        val full = Order(
            number = 7, clientId = ivanov.id, address = "Ленина 5", comment = "перезвонить", status = "Замер",
            date = "2026-11-05", surveyDate = "2026-11-07 10:00", installDate = "2026-11-20",
        )
        val project = Project(orders = listOf(full)).saveClient(ivanov)
        val restored = ProjectJson.decode(ProjectJson.encode(project))
        assertEquals(full.copy(ceilings = restored.orders.single().ceilings), restored.orders.single())
        assertEquals(ivanov, restored.clients.clients.single())
    }

    @Test
    fun `an old stored order without the new fields still loads`() {
        // Fields added later must not break data written by the previous version.
        val json = """{"activeOrderId":"o1","orders":[{"id":"o1","date":"2026-01-01",
            "activeCeilingId":"c1","ceilings":[{"id":"c1","title":"Потолок 1","contours":[],"objects":[],
            "notes":[],"seams":[],"formHistory":[],"euroKraabMarks":[],"levels":[]}]}]}"""
        val order = ProjectJson.decode(json).orders.single()
        assertEquals("старому заказу номер присваивается при чтении", 1, order.number)
        assertEquals(null, order.clientId)
        assertEquals("", order.comment)
        assertEquals("", order.status)
        assertEquals(1, order.ceilings.size)
    }
}
