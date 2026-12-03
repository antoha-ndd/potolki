package ru.potolki.draw.document

import java.util.Locale

internal const val MAX_ORDER_NUMBER = Int.MAX_VALUE
internal const val MAX_ORDER_PREFIX_LENGTH = 8
private val orderPrefixPattern = Regex("[A-ZА-ЯЁ0-9]{0,$MAX_ORDER_PREFIX_LENGTH}")

internal fun normalizeOrderPrefix(value: String): String? =
    value.trim().uppercase(Locale.ROOT).takeIf(orderPrefixPattern::matches)

internal data class OrderNumbering(
    val deviceCode: String,
    val prefix: String,
    val nextNumber: Long,
) {
    val nextLabel: String?
        get() = nextNumber.takeIf { it <= MAX_ORDER_NUMBER }
            ?.let { formatOrderNumber(prefix, deviceCode, it.toInt()) }

    fun configure(rawPrefix: String, rawNextNumber: String): OrderNumbering? {
        val newPrefix = normalizeOrderPrefix(rawPrefix) ?: return null
        val newNextNumber = rawNextNumber.toLongOrNull() ?: return null
        if (newNextNumber !in nextNumber..MAX_ORDER_NUMBER.toLong()) return null
        return copy(prefix = newPrefix, nextNumber = newNextNumber)
    }

    fun newOrder(): Order? {
        if (nextLabel == null) return null
        return Order(number = nextNumber.toInt(), numberDeviceCode = deviceCode, numberPrefix = prefix)
    }
}

internal fun orderNumberSeries(prefix: String, deviceCode: String): String =
    when {
        deviceCode.isEmpty() -> ""
        prefix.isEmpty() -> deviceCode
        else -> "$prefix-$deviceCode"
    }

internal fun formatOrderNumber(prefix: String, deviceCode: String, number: Int): String {
    val series = orderNumberSeries(prefix, deviceCode)
    return if (series.isEmpty()) number.toString() else "$series-${number.toString().padStart(4, '0')}"
}

/** Some projects from before numbering have no number at all. Keep any already assigned. */
internal fun List<Order>.withMissingOrderNumbers(): List<Order> {
    if (all { it.number > 0 }) return this
    val usedLegacyNumbers = filter { it.numberDeviceCode.isEmpty() }.mapTo(mutableSetOf()) { it.number }
    var next = 1
    return map { order ->
        if (order.number > 0) order else {
            while (next in usedLegacyNumbers) next++
            order.copy(number = next++)
        }
    }
}
