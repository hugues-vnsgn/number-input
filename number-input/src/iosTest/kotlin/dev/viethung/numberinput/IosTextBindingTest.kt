package dev.viethung.numberinput

import kotlin.test.Test
import kotlin.test.assertEquals

class IosTextBindingTest {

    @Test
    fun an_eighteen_digit_amount_survives_the_grouped_buffer_and_the_commit() {
        val field = IosFieldDriver("en-US", significantDigits = 6, minimumFractionDigits = 2, initialText = "")

        field.type("999999999999.999999")
        field.commit()

        assertEquals("999999999999.999999", field.state.rawText)
        assertEquals("999,999,999,999.999999", field.display)
    }

    @Test
    fun a_comma_decimal_key_in_an_en_US_field_shows_a_point_and_pads_on_commit() {
        val field = IosFieldDriver("en-US", significantDigits = 6, minimumFractionDigits = 2, initialText = "")

        field.type("2,5")
        field.commit()

        assertEquals("2.50", field.state.rawText)
        assertEquals("2.50", field.display)
    }

    @Test
    fun a_de_DE_amount_pads_with_its_own_separator() {
        val field = IosFieldDriver("de-DE", significantDigits = 6, minimumFractionDigits = 2, initialText = "")

        field.type("1234.5")
        field.commit()

        assertEquals("1234,50", field.state.rawText)
        assertEquals("1.234,50", field.display)
    }

    @Test
    fun a_seed_past_the_cap_opens_grouped_and_as_given() {
        val field = IosFieldDriver("en-US", significantDigits = 0, minimumFractionDigits = 0, initialText = "5000.55")

        field.commit()

        assertEquals("5000.55", field.state.rawText)
        assertEquals("5,000.55", field.display)
    }
}
