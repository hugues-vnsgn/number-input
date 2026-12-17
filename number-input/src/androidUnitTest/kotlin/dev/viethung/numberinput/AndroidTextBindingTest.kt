package dev.viethung.numberinput

import kotlin.test.Test
import kotlin.test.assertEquals

class AndroidTextBindingTest {

    private fun textBound(locale: String, significantDigits: Int, minimumFractionDigits: Int) =
        NumberInputState(
            config = NumberInputConfig(
                significantDigits = significantDigits,
                locale = locale,
                allowNegative = false,
                minimumFractionDigits = minimumFractionDigits,
            ),
            initialText = "",
        ).also { it.onFocusChanged(true) }

    private fun NumberInputState.typeAndCommit(keys: String): String {
        keys.forEach { onTextChange(rawText + it) }
        onFocusChanged(false)
        return rawText
    }

    @Test
    fun decimal_format_leaves_an_eighteen_digit_amount_as_typed() {
        val s = textBound("en-US", significantDigits = 6, minimumFractionDigits = 2)

        assertEquals("999999999999.999999", s.typeAndCommit("999999999999.999999"))
    }

    @Test
    fun decimal_format_pads_a_dollar_amount_to_cents() {
        val s = textBound("en-US", significantDigits = 6, minimumFractionDigits = 2)

        assertEquals("2.50", s.typeAndCommit("2.5"))
    }

    @Test
    fun decimal_format_keeps_a_whole_dong_amount_whole() {
        val s = textBound("vi-VN", significantDigits = 0, minimumFractionDigits = 0)

        assertEquals("25000", s.typeAndCommit("25000"))
    }

    @Test
    fun decimal_format_pads_with_the_locale_separator() {
        val s = textBound("de-DE", significantDigits = 6, minimumFractionDigits = 2)

        assertEquals("1234,50", s.typeAndCommit("1234.5"))
    }

    @Test
    fun a_value_bound_field_trims_decimal_format_zeros_to_the_minimum() {
        fun seeded(value: Double) = NumberInputState(
            initialValue = value,
            config = NumberInputConfig(significantDigits = 6, minimumFractionDigits = 2),
        ).rawText

        assertEquals("2.50", seeded(2.5))
        assertEquals("0.0825", seeded(0.0825))
    }
}
