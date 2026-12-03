package ru.potolki.draw.document

import java.time.LocalDate

internal enum class NumberComponent(val label: String) {
    TABLET("Код планшета"), YEAR("Год"), MONTH("Месяц"), SEQUENCE("Номер заказа")
}

internal enum class NumberPeriod(val label: String) {
    CONTINUOUS("Без сброса"), YEAR("Каждый год"), MONTH("Каждый месяц")
}

internal data class OrderNumberFormat(
    val tabletCode: String = "",
    val components: List<NumberComponent> = listOf(NumberComponent.TABLET, NumberComponent.SEQUENCE),
    val separators: List<String> = listOf("-"),
    val period: NumberPeriod = NumberPeriod.CONTINUOUS,
    val sequenceWidth: Int = 1,
    val yearWidth: Int = 4,
    val startingNumber: Int = 1,
) {
    val effectivePeriod: NumberPeriod
        get() = when {
            NumberComponent.MONTH in components -> NumberPeriod.MONTH
            NumberComponent.YEAR in components -> NumberPeriod.YEAR
            else -> NumberPeriod.CONTINUOUS
        }

    fun effectivePeriodKey(date: LocalDate): String = copy(period = effectivePeriod).periodKey(date)

    fun isValid(): Boolean =
        tabletCode.matches(Regex("[0-9]{1,8}")) &&
            components.distinct().size == components.size &&
            NumberComponent.TABLET in components && NumberComponent.SEQUENCE in components &&
            separators.size == components.size - 1 &&
            separators.all { it in listOf("-", "/", ".", "_") } &&
            sequenceWidth in 1..8 && yearWidth in listOf(2, 4) && startingNumber > 0

    fun periodKey(date: LocalDate): String = when (period) {
        NumberPeriod.CONTINUOUS -> "all"
        NumberPeriod.YEAR -> date.year.toString()
        NumberPeriod.MONTH -> "%04d-%02d".format(java.util.Locale.ROOT, date.year, date.monthValue)
    }

    fun format(date: LocalDate, sequence: Int): String {
        require(isValid())
        val values = components.map {
            when (it) {
                NumberComponent.TABLET -> tabletCode
                NumberComponent.YEAR -> if (yearWidth == 2) (date.year % 100).toString().padStart(2, '0') else date.year.toString().padStart(4, '0')
                NumberComponent.MONTH -> date.monthValue.toString().padStart(2, '0')
                NumberComponent.SEQUENCE -> sequence.toString().padStart(sequenceWidth, '0')
            }
        }
        return buildString {
            values.forEachIndexed { index, value ->
                if (index > 0) append(separators[index - 1])
                append(value)
            }
        }
    }
}
