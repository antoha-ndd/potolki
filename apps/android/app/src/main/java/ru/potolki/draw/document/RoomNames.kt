package ru.potolki.draw.document

/**
 * Room names offered by EasyCeiling Mobile 3.4.0 in «Выбрать из заготовок»: a tab of private
 * rooms and a tab of commercial ones. The lists were read from that screen; the app also lets a
 * surveyor add their own preset, so typing a name here stays possible too.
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
