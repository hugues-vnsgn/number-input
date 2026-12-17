package dev.viethung.numberinput

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class NumberInputTextBindingTest {

    private val fake = FakeLocaleNumberFormatter()

    private fun textBound(
        initialText: String = "",
        significantDigits: Int = 6,
        minimumFractionDigits: Int? = 2,
        locale: String = "en-US",
        allowNegative: Boolean = false,
    ) = NumberInputState(
        formatter = fake,
        config = NumberInputConfig(
            significantDigits = significantDigits,
            locale = locale,
            allowNegative = allowNegative,
            minimumFractionDigits = minimumFractionDigits,
        ),
        initialText = initialText,
    ).also { it.onFocusChanged(true) }

    private fun NumberInputState.type(keys: String) =
        keys.forEach { onTextChange(rawText + it) }

    @Test
    fun an_eighteen_digit_amount_survives_the_commit() {
        val s = textBound()

        s.type("999999999999.999999")
        s.onFocusChanged(false)

        assertEquals("999999999999.999999", s.rawText)
    }

    @Test
    fun a_value_bound_field_still_rounds_the_same_amount_through_a_double() {
        val s = NumberInputState(
            formatter = fake,
            config = NumberInputConfig(significantDigits = 6, allowNegative = false),
        ).also { it.onFocusChanged(true) }

        s.type("999999999999.999999")
        s.onFocusChanged(false)

        assertEquals("1000000000000.000000", s.rawText)
    }

    @Test
    fun a_rate_finer_than_the_minimum_keeps_every_typed_digit() {
        val s = textBound()

        s.type("0.0825")
        s.onFocusChanged(false)

        assertEquals("0.0825", s.rawText)
    }

    @Test
    fun the_commit_pads_the_fraction_to_the_minimum() {
        val s = textBound()

        s.type("2.5")
        s.onFocusChanged(false)

        assertEquals("2.50", s.rawText)
        assertEquals(2.5, s.value)
    }

    @Test
    fun a_whole_number_gains_the_minimum_fraction() {
        val s = textBound()

        s.type("50")
        s.onFocusChanged(false)

        assertEquals("50.00", s.rawText)
    }

    @Test
    fun a_whole_number_field_with_no_minimum_stays_as_typed() {
        val s = textBound(significantDigits = 0, minimumFractionDigits = 0)

        s.type("25000")
        s.onFocusChanged(false)

        assertEquals("25000", s.rawText)
    }

    @Test
    fun the_commit_drops_a_trailing_separator() {
        val s = textBound(minimumFractionDigits = 0)

        s.type("12.")
        s.onFocusChanged(false)

        assertEquals("12", s.rawText)
    }

    @Test
    fun the_commit_adds_a_leading_zero() {
        val s = textBound(minimumFractionDigits = 0)

        s.type(".5")
        s.onFocusChanged(false)

        assertEquals("0.5", s.rawText)
    }

    @Test
    fun a_lone_separator_commits_as_empty() {
        val s = textBound()

        s.type(".")
        s.onFocusChanged(false)

        assertEquals("", s.rawText)
        assertNull(s.value)
    }

    @Test
    fun a_seed_past_the_cap_opens_and_commits_as_given() {
        val s = textBound(initialText = "50.55", significantDigits = 0, minimumFractionDigits = 0)

        s.onFocusChanged(false)

        assertEquals("50.55", s.rawText)
    }

    @Test
    fun a_seed_past_the_cap_refuses_a_further_keystroke() {
        val s = textBound(initialText = "50.55", significantDigits = 0, minimumFractionDigits = 0)

        s.onTextChange("50.556")

        assertEquals("50.55", s.rawText)
    }

    @Test
    fun a_seed_past_the_cap_can_be_corrected_by_deleting() {
        val s = textBound(initialText = "50.55", significantDigits = 0, minimumFractionDigits = 0)

        s.onTextChange("50.5")
        s.onTextChange("50.")
        s.onTextChange("50")

        assertEquals("50", s.rawText)
        assertEquals(50.0, s.value)
    }

    @Test
    fun a_comma_keystroke_in_an_en_US_field_becomes_a_point() {
        val s = textBound()

        s.type("2,5")

        assertEquals("2.5", s.rawText)
    }

    @Test
    fun a_pasted_grouped_thousand_reads_as_one_thousand() {
        val s = textBound()

        s.onTextChange("1,000")

        assertEquals("1000", s.rawText)
        assertEquals(1000.0, s.value)
    }

    @Test
    fun a_paste_with_two_decimal_points_is_refused() {
        val s = textBound(initialText = "7")

        s.onTextChange("1.2.3")

        assertEquals("7", s.rawText)
    }

    @Test
    fun a_typed_fraction_digit_past_the_cap_is_refused() {
        val s = textBound(significantDigits = 2)

        s.type("1.234")

        assertEquals("1.23", s.rawText)
    }

    @Test
    fun a_minus_is_refused_when_negatives_are_off() {
        val s = textBound(initialText = "5")

        s.onTextChange("-5")

        assertEquals("5", s.rawText)
    }

    @Test
    fun a_second_minus_is_refused() {
        val s = textBound(allowNegative = true)

        s.type("--")
        s.onFocusChanged(false)

        assertEquals("", s.rawText)
    }

    @Test
    fun a_minus_after_a_digit_is_refused() {
        val s = textBound(allowNegative = true)

        s.type("12-3")
        s.onFocusChanged(false)

        assertEquals("123.00", s.rawText)
    }

    @Test
    fun a_leading_minus_is_kept_when_negatives_are_on() {
        val s = textBound(allowNegative = true)

        s.type("-12")
        s.onFocusChanged(false)

        assertEquals("-12.00", s.rawText)
    }

    @Test
    fun a_negative_seed_can_be_deleted_when_negatives_are_off() {
        val s = textBound(initialText = "-5")

        s.pressBackspace()
        s.pressBackspace()

        assertEquals("", s.rawText)
    }

    @Test
    fun the_sign_toggle_flips_the_text_without_reformatting_it() {
        val s = textBound(allowNegative = true)
        s.type("999999999999.999999")

        s.toggleSign()

        assertEquals("-999999999999.999999", s.rawText)
    }

    @Test
    fun the_decimal_separator_follows_the_locale() {
        val s = textBound(locale = "de-DE")

        s.type("1234.5")
        s.onFocusChanged(false)

        assertEquals("1234,50", s.rawText)
    }

    @Test
    fun an_external_text_is_ignored_mid_edit() {
        val s = textBound(initialText = "1")
        s.type("2")

        s.syncExternalText("99")

        assertEquals("12", s.rawText)
    }

    @Test
    fun an_external_text_lands_as_given_while_idle() {
        val s = textBound(initialText = "1")
        s.onFocusChanged(false)

        s.syncExternalText("38.5")

        assertEquals("38.5", s.rawText)
        assertEquals(38.5, s.value)
    }

    @Test
    fun a_state_cannot_be_seeded_with_both_a_value_and_a_text() {
        assertFailsWith<IllegalArgumentException> {
            NumberInputState(formatter = fake, initialValue = 1.0, initialText = "1")
        }
    }

    @Test
    fun a_value_bound_state_refuses_an_external_text() {
        val s = NumberInputState(formatter = fake)

        assertFailsWith<IllegalStateException> { s.syncExternalText("1") }
    }

    @Test
    fun a_text_bound_state_refuses_an_external_value() {
        val s = textBound()

        assertFailsWith<IllegalStateException> { s.syncExternalValue(1.0) }
    }
}
