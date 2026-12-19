package ru.nemov.homeaccounting.data

import org.junit.Assert.*
import org.junit.Test

class RulesTest {
    @Test fun rejectsLeadingZeros() {
        for (input in listOf("00", "000000", "01234", "00.01", "01,20", "-012", " 001 ")) {
            assertNull(input, parseMoney(input))
            assertNull(input, parseMoney(input, true))
        }
    }

    @Test fun preservesValidAmounts() {
        assertEquals(0L, parseMoney("0", true))
        assertEquals(0L, parseMoney("0,00", true))
        assertNull(parseMoney("0,00"))
        assertEquals(50L, parseMoney("0,50"))
        assertEquals(-50L, parseMoney("-0.50", true))
        assertEquals(123400L, parseMoney("1234"))
    }

    private val purchase = Entry(LedgerEntry(1, 1, 3, "2026-12-14", 65000, "Молоко и хлеб"), "Карта", "Продукты", "E")
    private val salary = Entry(LedgerEntry(2, 2, 4, "2026-11-03", 200000), "Кошелёк", "Работа", "I")
    private val rows = listOf(purchase, salary)

    @Test fun comma() = assertEquals(1234L, parseMoney("12,34"))
    @Test fun dot() = assertEquals(1L, parseMoney("0.01"))
    @Test fun zero() = assertNull(parseMoney("0"))
    @Test fun negative() = assertNull(parseMoney("-2"))
    @Test fun opening() = assertEquals(-200L, parseMoney("-2", true))
    @Test fun extraPlaces() = assertNull(parseMoney("5,001"))
    @Test fun invalidNumber() = assertNull(parseMoney("1e3"))
    @Test fun hugeAmount() = assertNull(parseMoney("999999999999999999999"))
    @Test fun leapDay() = assertEquals("2024-02-29", parseDay("29.02.2024"))
    @Test fun invalidDay() = assertNull(parseDay("29.02.2026"))
    @Test fun balance() = assertEquals(635000L, balanceOf(500000L, rows))
    @Test fun available() = assertEquals(235000L, remaining(300000L, 65000L))
    @Test fun overspent() = assertEquals(-5000L, remaining(60000L, 65000L))
    @Test fun emptyChart() = assertEquals(0.0, share(0, 0), 0.001)
    @Test fun percent() = assertEquals(65.0, share(650, 1000), 0.001)
    @Test fun russianCase() = assertEquals(listOf(purchase), Filters("ХЛЕБ").applyTo(rows))
    @Test fun combined() = assertTrue(Filters("хлеб", 1, 3, "2026-11").applyTo(rows).isEmpty())
    @Test fun chronological() = assertEquals(salary, Filters(sort = 1).applyTo(rows).first())
    @Test fun descending() = assertEquals(salary, Filters(sort = 2).applyTo(rows).first())
    @Test fun ascending() = assertEquals(purchase, Filters(sort = 3).applyTo(rows).first())
}
