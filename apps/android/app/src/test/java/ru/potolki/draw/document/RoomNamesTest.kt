package ru.potolki.draw.document

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Room name presets read from EasyCeiling Mobile 3.4.0 «Выбрать из заготовок».
 * The point of the test is to keep both lists intact and searchable after edits.
 */
class RoomNamesTest {
    @Test
    fun `private list is the observed one`() {
        assertEquals(
            listOf(
                "Гостиная", "Спальня", "Кухня", "Ванная", "Туалет", "Коридор", "Прихожая", "Детская",
                "Кабинет", "Балкон", "Лоджия", "Кладовка", "Гардеробная", "Столовая", "Котельная",
                "Прачечная", "Гараж", "Холл",
            ),
            RoomNames.private,
        )
    }

    @Test
    fun `commercial list is the observed one`() {
        assertEquals(
            listOf(
                "Кабинет", "Общий офис", "Оупенспейс", "Переговорная", "Конференц-зал", "Ресепшн",
                "Мини-кухня", "Кафетерий", "Зона отдыха", "Комната ожидания", "Учебный класс",
                "Техническое помещение", "Архив", "Копировальная", "Лаборатория", "Серверная",
                "Лифт", "Санузел", "Коридор", "Склад",
            ),
            RoomNames.commercial,
        )
    }

    @Test
    fun `no name is empty and none repeats inside a tab`() {
        for (list in listOf(RoomNames.private, RoomNames.commercial)) {
            assertTrue("пустое название недопустимо", list.none { it.isBlank() })
            assertEquals("названия внутри вкладки не должны повторяться", list.size, list.distinct().size)
        }
    }

    @Test
    fun `search ignores case and finds a substring`() {
        assertEquals(listOf("Кухня"), RoomNames.matching("кух", commercialTab = false))
        assertEquals(listOf("Мини-кухня"), RoomNames.matching("КУХ", commercialTab = true))
        // Keys read from that screen are Russian, so the query is a Russian key.
        assertEquals(listOf("Гардеробная"), RoomNames.matching("роб", commercialTab = false))
        // Surrounding spaces must not stop the match.
        assertEquals(listOf("Гардеробная"), RoomNames.matching("  роб  ", commercialTab = false))
    }

    @Test
    fun `an empty query returns the whole tab`() {
        assertEquals(RoomNames.private, RoomNames.matching("", commercialTab = false))
        assertEquals(RoomNames.commercial, RoomNames.matching("   ", commercialTab = true))
    }

    @Test
    fun `an unmatched query returns nothing rather than everything`() {
        assertTrue(RoomNames.matching("космодром", commercialTab = false).isEmpty())
        assertTrue(RoomNames.matching("космодром", commercialTab = true).isEmpty())
    }

    @Test
    fun `both tabs share names but stay separate lists`() {
        // Кабинет and Коридор appear in both tabs of the reference app.
        assertTrue(RoomNames.private.any { it == "Кабинет" })
        assertTrue(RoomNames.commercial.any { it == "Кабинет" })
        assertTrue(RoomNames.private.any { it == "Коридор" })
        assertTrue(RoomNames.commercial.any { it == "Коридор" })
        // Commercial-only rooms must not leak into the private tab.
        assertTrue(RoomNames.private.none { it == "Ресепшн" })
        assertTrue(RoomNames.matching("Ресепшн", commercialTab = false).isEmpty())
    }
}
