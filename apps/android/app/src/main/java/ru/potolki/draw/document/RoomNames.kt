package ru.potolki.draw.document

/**
 * Room name presets are grouped into private and commercial spaces. Surveyors can also enter
 * a custom name.
 */
object RoomNames {
    val private: List<String> = listOf(
        "Гостиная", "Спальня", "Кухня", "Ванная", "Туалет", "Коридор", "Прихожая", "Детская",
        "Кабинет", "Балкон", "Лоджия", "Кладовка", "Гардеробная", "Столовая", "Котельная",
        "Прачечная", "Гараж", "Холл",
    )

    val commercial: List<String> = listOf(
        "Кабинет", "Общий офис", "Оупенспейс", "Переговорная", "Конференц-зал", "Ресепшн",
        "Мини-кухня", "Кафетерий", "Зона отдыха", "Комната ожидания", "Учебный класс",
        "Техническое помещение", "Архив", "Копировальная", "Лаборатория", "Серверная",
        "Лифт", "Санузел", "Коридор", "Склад",
    )

    /** Names containing [query], ignoring case; an empty query returns the whole list. */
    fun matching(query: String, commercialTab: Boolean): List<String> {
        val source = if (commercialTab) commercial else private
        val needle = query.trim()
        if (needle.isEmpty()) return source
        return source.filter { it.contains(needle, ignoreCase = true) }
    }
}
