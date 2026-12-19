package ru.nemov.homeaccounting.data

import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale

internal val russian = Locale.forLanguageTag("ru-RU")
internal val dateFormat = DateTimeFormatter.ofPattern("dd.MM.uuuu", russian)
    .withResolverStyle(ResolverStyle.STRICT)

internal fun parseDay(input: String) = runCatching { LocalDate.parse(input, dateFormat) }
    .getOrNull()?.takeIf { it.year in 1..9999 }?.toString()

internal fun hasLeadingZero(input: String): Boolean {
    val digits = input.trim().removePrefix("-")
    return digits.length > 1 && digits[0] == '0' && digits[1] in '0'..'9'
}

/** Ввод в рублях без округления дробных копеек. */
internal fun parseMoney(input: String, opening: Boolean = false): Long? {
    if (hasLeadingZero(input)) return null
    val value = input.trim().replace(',', '.')
    if (!Regex("-?[0-9]{1,12}([.][0-9]{1,2})?").matches(value)) return null
    return BigDecimal(value).movePointRight(2).longValueExact().takeIf { opening || it > 0 }
}

internal fun Long.input() = BigDecimal.valueOf(this, 2).stripTrailingZeros().toPlainString().replace('.', ',')

internal fun balanceOf(opening: Long, rows: List<Entry>) =
    opening + rows.sumOf { if (it.kind == "I") it.row.amountKopecks else -it.row.amountKopecks }

internal fun remaining(limit: Long, spent: Long) = limit - spent
internal fun share(amount: Long, total: Long) = if (total == 0L) 0.0 else amount * 100.0 / total

internal data class Filters(
    val query: String = "", val account: Long = 0, val category: Long = 0,
    val month: String = "", val sort: Int = 0
) {
    fun applyTo(rows: List<Entry>): List<Entry> {
        val result = rows.filter {
            it.row.note.orEmpty().contains(query.trim(), ignoreCase = true) &&
                (account == 0L || account == it.row.accountId) &&
                (category == 0L || category == it.row.categoryId) &&
                it.row.bookedOn.startsWith(month)
        }
        return when (sort) {
            1 -> result.sortedBy { it.row.bookedOn }
            2 -> result.sortedByDescending { it.row.amountKopecks }
            3 -> result.sortedBy { it.row.amountKopecks }
            else -> result.sortedByDescending { it.row.bookedOn }
        }
    }
}
