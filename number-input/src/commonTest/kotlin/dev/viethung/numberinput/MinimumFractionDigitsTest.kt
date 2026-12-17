package dev.viethung.numberinput

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class MinimumFractionDigitsTest {

    private val fake = FakeLocaleNumberFormatter()

    private fun valueBound(initialValue: Double?, minimumFractionDigits: Int?) = NumberInputState(
        formatter = fake,
        initialValue = initialValue,
        config = NumberInputConfig(significantDigits = 6, minimumFractionDigits = minimumFractionDigits),
    )

    @Test
    fun no_minimum_keeps_the_fixed_width() {
        assertEquals("2.500000", valueBound(2.5, minimumFractionDigits = null).rawText)
    }

    @Test
    fun a_value_bound_field_trims_the_formatter_zeros_to_the_minimum() {
        assertEquals("2.50", valueBound(2.5, minimumFractionDigits = 2).rawText)
    }

    @Test
    fun a_value_bound_field_keeps_significant_fraction_digits_past_the_minimum() {
        assertEquals("0.0825", valueBound(0.0825, minimumFractionDigits = 2).rawText)
    }

    @Test
    fun a_minimum_of_zero_drops_the_separator_of_a_whole_value() {
        assertEquals("25000", valueBound(25000.0, minimumFractionDigits = 0).rawText)
    }

    @Test
    fun a_value_bound_commit_trims_to_the_minimum() {
        val s = valueBound(null, minimumFractionDigits = 2)
        s.onFocusChanged(true)

        "2.5".forEach { s.onTextChange(s.rawText + it) }
        s.onFocusChanged(false)

        assertEquals("2.50", s.rawText)
    }

    @Test
    fun the_minimum_may_equal_the_cap() {
        NumberInputConfig(significantDigits = 2, minimumFractionDigits = 2)
    }

    @Test
    fun a_minimum_above_the_cap_is_refused() {
        assertFailsWith<IllegalArgumentException> {
            NumberInputConfig(significantDigits = 2, minimumFractionDigits = 3)
        }
    }

    @Test
    fun a_negative_minimum_is_refused() {
        assertFailsWith<IllegalArgumentException> {
            NumberInputConfig(minimumFractionDigits = -1)
        }
    }
}
