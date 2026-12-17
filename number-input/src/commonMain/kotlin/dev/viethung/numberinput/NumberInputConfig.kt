package dev.viethung.numberinput

/**
 * Behavioural configuration for a number input.
 *
 * @param significantDigits the most digits a person may type after the decimal point. A
 *   value-bound field also formats to this many, rounded half-to-even. `0` makes the field
 *   integer-only and rejects the decimal separator outright. Range `0..9`.
 * @param locale BCP-47 language tag used for separators and parsing.
 * @param allowNegative when `false`, a negative [NumberInputState] seed is clamped to `0.0` and
 *   sign toggling is a no-op.
 * @param placeholder shown when the field is empty.
 * @param useBuiltInKeypad opt in to the library's own keypad instead of the system keyboard.
 *
 *   Off by default, because the system keyboard is what users expect and it brings dictation, paste
 *   and every accessibility affordance the OS provides for free. Turning this on trades those away
 *   for two things the system keyboard cannot give: a decimal key that shows *this field's* separator
 *   rather than the device region's, and identical input on both platforms.
 *
 *   The keypad draws in Compose on both platforms and each suppresses its own keyboard —
 *   so it needs [NumberInputHost] to sit above the safe area, exactly as the Android toolbar does.
 *   Without a host it falls back to rendering inline beneath the field.
 * @param keypadHaptics fire a light haptic on each accepted built-in-keypad press.
 *
 *   On by default: the keypad replaces the system keyboard, and a replacement that does not respond
 *   to touch reads as broken next to the one it stands in for. Ignored on the system-keyboard path,
 *   where the OS provides its own feedback. During a held backspace it fires once, on the initial
 *   press — at the repeat interval a tick per delete is a continuous buzz rather than feedback, and
 *   the platform generators are not built to be driven that fast.
 * @param minimumFractionDigits the fewest fraction digits a commit leaves, padding with zeros: with
 *   `2`, `2.5` commits as `2.50` and `0.0825` stays `0.0825`. A value-bound field trims the zeros
 *   its formatter wrote past this minimum; a text-bound field pads the typed text and never removes
 *   a typed digit. `null`, the default, means [significantDigits], the fixed width 2.4.1 always
 *   wrote. Range `0..significantDigits`.
 */
data class NumberInputConfig(
    val significantDigits: Int = 3,
    val locale: String = "en-US",
    val allowNegative: Boolean = true,
    val placeholder: String = "",
    val useBuiltInKeypad: Boolean = false,
    val keypadHaptics: Boolean = true,
    val minimumFractionDigits: Int? = null,
) {
    init {
        require(significantDigits in 0..9) {
            "significantDigits must be in 0..9, got $significantDigits"
        }
        require(minimumFractionDigits == null || minimumFractionDigits in 0..significantDigits) {
            "minimumFractionDigits must be in 0..$significantDigits, got $minimumFractionDigits"
        }
    }

    internal val committedFractionDigits: Int get() = minimumFractionDigits ?: significantDigits
}
