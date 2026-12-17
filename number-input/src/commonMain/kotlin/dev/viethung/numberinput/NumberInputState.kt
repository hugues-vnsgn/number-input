package dev.viethung.numberinput

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class NumberInputPhase { Idle, Editing }

/**
 * Observable state and event handling for a number input.
 *
 * A plain class rather than a `ViewModel`: the component is a field, not a screen, so it carries no
 * lifecycle dependency and can be held either by `remember` at the call site (the default) or
 * hoisted into a consumer's own ViewModel / DI graph.
 *
 * State updates are synchronous — there is no coroutine hop between a keystroke and the resulting
 * text, so ordering is guaranteed and tests need no dispatcher control.
 *
 * Seeding [initialText] instead of [initialValue] makes the state **text-bound** (2.5.0): [rawText]
 * is the binding, and no `Double` stands between what a person typed and what [commit] leaves. A
 * value-bound state rewrites its buffer from [value] on commit, and a `Double` holds about fifteen
 * significant digits, so `999999999999.999999` came back as `1000000000000.000000`. A text-bound
 * commit only drops a trailing separator, adds a leading zero and pads to
 * [NumberInputConfig.minimumFractionDigits]. The seed text is kept exactly as given, even past the
 * fraction cap, because the cap applies to keystrokes: a stored amount must open as it was stored.
 */
class NumberInputState(
    private val formatter: LocaleNumberFormatter = newLocaleNumberFormatter(),
    initialValue: Double? = null,
    val config: NumberInputConfig = NumberInputConfig(),
    initialText: String? = null,
) {
    init {
        require(initialText == null || initialValue == null) {
            "Seed a NumberInputState with initialValue or initialText, not both"
        }
    }

    private val isTextBound: Boolean = initialText != null

    private val seed: Double? =
        if (initialText != null) parseText(initialText) else clampToAllowed(initialValue)

    var value: Double? by mutableStateOf(seed)
        private set

    var rawText: String by mutableStateOf(initialText ?: plain(seed))
        private set

    private var replaceZeroOnKeypadInput by mutableStateOf(seed == 0.0)

    private val keypadText: String get() = if (replaceZeroOnKeypadInput) "0" else rawText

    var phase: NumberInputPhase by mutableStateOf(NumberInputPhase.Idle)
        private set

    val isEmpty: Boolean get() = value == null && rawText.isEmpty()

    val clearEnabled: Boolean get() = NumberInputToolbarRules.clearEnabled(rawText, value)

    val signEnabled: Boolean get() = NumberInputToolbarRules.signEnabled(config.allowNegative, value)

    fun onFocusChanged(focused: Boolean) {
        if (focused) {
            if (phase != NumberInputPhase.Editing) phase = NumberInputPhase.Editing
        } else {
            commit()
        }
    }

    fun onTextChange(rawInput: String) {
        val newRawText = resolveInput(rawInput) ?: return
        if (exceedsFractionCap(newRawText) && !isTextBoundDeletion(newRawText)) return
        if (repeatsDecimalSeparator(newRawText)) return
        if (isTextBound && misplacesMinus(newRawText) && !isTextBoundDeletion(newRawText)) return
        val parsed = formatter.parse(newRawText, config.locale)
        value = when {
            newRawText.isBlank() -> null
            isTextBound -> parsed
            parsed == null -> value
            !config.allowNegative && parsed < 0.0 -> value
            else -> parsed
        }
        rawText = newRawText
        replaceZeroOnKeypadInput = false
        phase = NumberInputPhase.Editing
    }

    // ----- Built-in keypad -------------------------------------------------------------------
    //
    // Every press routes through onTextChange rather than assigning rawText directly, which is the
    // whole point: the fraction cap, the repeated-separator guard and the keystroke filter already
    // live there, and a keypad that wrote the buffer itself would have to restate all three and then
    // keep them in step. A press is a keystroke that happens to originate in-process.

    /** The character the decimal key should show — this locale's separator, not whatever "." implies. */
    val decimalKeyLabel: String get() = formatter.decimalSeparator(config.locale)

    val digitEnabled: Boolean
        get() = NumberInputKeypadRules.digitEnabled(
            keypadText,
            formatter.decimalSeparator(config.locale),
            config.significantDigits,
        )

    val decimalEnabled: Boolean
        get() = NumberInputKeypadRules.decimalEnabled(
            keypadText,
            formatter.decimalSeparator(config.locale),
            config.significantDigits,
        )

    val backspaceEnabled: Boolean get() = NumberInputKeypadRules.backspaceEnabled(rawText)

    fun pressDigit(digit: Int) {
        require(digit in 0..9) { "digit must be in 0..9, got $digit" }
        onTextChange(if (keypadText == "0") digit.toString() else keypadText + digit)
    }

    /**
     * Append this locale's decimal separator.
     *
     * Appends the separator itself rather than a "." for the keystroke translation to convert: the
     * keypad is in-process and already knows the locale, so there is no device region to disagree
     * with. The translation still runs and is a no-op, since the character already matches.
     */
    fun pressDecimalSeparator() {
        onTextChange(keypadText + formatter.decimalSeparator(config.locale))
    }

    /**
     * Delete the last character — exactly one press per visible character, including the separator, so
     * "1.5" goes to "1." and then to "1".
     *
     * The separator is dropped as a unit rather than by one character. Every locale reports a
     * single-character separator in practice, which makes this identical to dropping one; it is written
     * this way so a multi-character separator would not leave half of one behind.
     */
    fun pressBackspace() {
        if (rawText.isEmpty()) return
        val decSep = formatter.decimalSeparator(config.locale)
        onTextChange(
            if (decSep.isNotEmpty() && rawText.endsWith(decSep)) {
                rawText.dropLast(decSep.length)
            } else {
                rawText.dropLast(1)
            },
        )
    }

    fun toggleSign() {
        if (!config.allowNegative) return
        val current = value ?: return
        val toggled = -current
        value = toggled
        rawText = if (isTextBound) flippedSign(rawText) else plain(toggled)
        replaceZeroOnKeypadInput = toggled == 0.0
        phase = NumberInputPhase.Editing
    }

    fun clear() {
        value = null
        rawText = ""
        replaceZeroOnKeypadInput = false
        phase = NumberInputPhase.Editing
    }

    fun commit() {
        if (isTextBound) {
            rawText = committedText(rawText)
            value = parseText(rawText)
        } else {
            rawText = plain(value)
        }
        replaceZeroOnKeypadInput = value == 0.0
        phase = NumberInputPhase.Idle
    }

    /**
     * Re-seed from a value pushed by the parent (e.g. a network re-fetch). Ignored while the user is
     * editing so an external push never clobbers an in-progress edit, and a no-op when the value
     * already matches — which is what breaks the outward/inward binding loop.
     */
    fun syncExternalValue(value: Double?) {
        check(!isTextBound) { "A text-bound state takes syncExternalText, not syncExternalValue" }
        if (phase == NumberInputPhase.Editing) return
        val next = clampToAllowed(value)
        if (next == this.value) return
        this.value = next
        rawText = plain(next)
        replaceZeroOnKeypadInput = next == 0.0
        phase = NumberInputPhase.Idle
    }

    /**
     * Re-seed a text-bound state from text pushed by the parent. Ignored while the user is editing,
     * and a no-op when the text already matches, which breaks the binding loop exactly as
     * [syncExternalValue] does. The text is taken as given, like [initialText].
     */
    fun syncExternalText(text: String) {
        check(isTextBound) { "A value-bound state takes syncExternalValue, not syncExternalText" }
        if (phase == NumberInputPhase.Editing) return
        if (text == rawText) return
        rawText = text
        value = parseText(text)
        replaceZeroOnKeypadInput = value == 0.0
        phase = NumberInputPhase.Idle
    }

    private fun parseText(text: String): Double? =
        if (text.isBlank()) null else formatter.parse(text, config.locale)

    /**
     * A deletion in a text-bound field passes the fraction cap, so a seed stored with more digits
     * than the cap allows can still be corrected one keystroke at a time. A value-bound buffer never
     * exceeds the cap, so it keeps 2.4.1's check unchanged.
     */
    private fun isTextBoundDeletion(newRawText: String): Boolean =
        isTextBound && insertion(newRawText, rawText) == null

    /**
     * A text-bound field allows a minus only as the first character, and only when negatives are on.
     * Its commit keeps the typed text instead of rewriting it from a `Double`, so a minus that
     * [isNumericKeystroke] lets through mid-buffer would be committed: `12-3` as `12-3.00`.
     */
    private fun misplacesMinus(text: String): Boolean =
        if (config.allowNegative) text.indexOf('-', startIndex = 1) >= 0 else '-' in text

    private fun flippedSign(text: String): String =
        if (text.startsWith("-")) text.drop(1) else "-$text"

    /**
     * The text a text-bound commit leaves: `12.` becomes `12`, `.5` becomes `0.5`, and the fraction
     * is padded to [NumberInputConfig.committedFractionDigits]. Every typed digit stays, and text
     * with no digit left commits as empty.
     */
    private fun committedText(text: String): String {
        val decSep = formatter.decimalSeparator(config.locale)
        val sign = if (text.startsWith("-")) "-" else ""
        val unsigned = text.removePrefix("-")
        val decIdx = if (decSep.isEmpty()) -1 else unsigned.indexOf(decSep)
        val whole = if (decIdx < 0) unsigned else unsigned.substring(0, decIdx)
        val fraction = if (decIdx < 0) "" else unsigned.substring(decIdx + decSep.length)
        if (whole.isEmpty() && fraction.isEmpty()) return ""
        val padded = fraction.padEnd(config.committedFractionDigits, '0')
        return sign + whole.ifEmpty { "0" } + if (padded.isEmpty()) "" else decSep + padded
    }

    /** Clamp a negative seed to `0.0` when negatives are disallowed. */
    private fun clampToAllowed(value: Double?): Double? =
        if (!config.allowNegative && value != null && value < 0.0) 0.0 else value

    /**
     * Canonical *ungrouped* text for a value: formatted to `significantDigits` with the locale's
     * decimal separator but no grouping separators. On Android grouping is applied for display by
     * [NumberGroupingVisualTransformation], so the edit buffer must never carry it.
     */
    private fun plain(value: Double?): String =
        value?.let {
            val formatted = formatter.format(it, config.significantDigits, config.locale)
                .replace(formatter.groupingSeparator(config.locale), "")
            val minimum = config.minimumFractionDigits ?: return@let formatted
            withoutFractionZerosPast(minimum, formatted, formatter.decimalSeparator(config.locale))
        }.orEmpty()

    /**
     * The keyboard's decimal key follows the device region, not [NumberInputConfig.locale], so the
     * character that arrives may be either "." or ",". Diff the new text against the previous buffer
     * to isolate the character just inserted; if it is a decimal key, substitute this locale's
     * separator. The buffer is ungrouped, so this diff is clean.
     *
     * This runs for every locale, including those whose separator is already ".". Skipping them was
     * the original defect: an en-US field on a ","-region device had its keystroke read as a
     * *grouping* separator and dropped, so `2500,8` committed as `25008`.
     */
    private fun substituteTypedDecimal(newRawText: String, previousRaw: String): String {
        val decSep = formatter.decimalSeparator(config.locale)
        if (decSep.isEmpty()) return newRawText
        return substituteInsertedDecimalKey(newRawText, previousRaw, decSep)
    }

    /**
     * Resolve an incoming buffer to canonical ungrouped text, or `null` to reject the edit and leave
     * the field untouched.
     *
     * One keystroke is resolved by *what* arrived; anything longer has to be resolved by *where* its
     * separators sit, so the two take different paths. A paste, dictation result, autocomplete, or
     * any input method that delivers a whole number at once lands on the second.
     *
     * Rejecting matters more than it looks. Passing an uninterpretable paste through used to leave
     * `rawText` holding the pasted string verbatim — separators and all — which both breaks the
     * always-ungrouped invariant and lets the parser read a number the user never pasted: `1234,5`
     * in an en-US field committed 12345, off by a factor of ten and silent about it.
     */
    private fun resolveInput(rawInput: String): String? {
        val decSep = formatter.decimalSeparator(config.locale)
        if (decSep.isEmpty()) return rawInput
        val inserted = insertion(rawInput, rawText)
        return if (inserted != null && inserted.text.length > 1) {
            interpretWholeNumber(rawInput, decSep, formatter.groupingSeparator(config.locale))
                ?.let { withoutFractionZerosPast(config.significantDigits, it, decSep) }
        } else {
            if (inserted != null && !isNumericKeystroke(inserted.text, decSep)) return null
            substituteTypedDecimal(rawInput, rawText)
        }
    }

    /**
     * True when a single inserted character is one a number can contain: a digit, either decimal key,
     * or the minus sign.
     *
     * A whole number that arrives at once is already validated by [interpretWholeNumber], so a pasted
     * "abc" is refused. A *typed* letter was not, and reached `rawText` verbatim — a numeric field
     * briefly displaying a letter, and `rawText` holding text that is not canonical numeric text,
     * which is the invariant it exists to keep.
     *
     * What the value did next depended on the formatter, which is how this stayed hidden. Real
     * `DecimalFormat` parses a leading number and ignores the trailing garbage, so typing "a" after
     * "12" produced `value = 12.0` for `rawText = "12a"`; the deterministic test double returns null
     * for the same text, leaving the previous value in place, so `commonTest` saw nothing wrong.
     * Neither outcome is right, and the two paths disagreeing on identical characters is the same
     * defect shape as passing a paste through unresolved.
     *
     * The decimal pad cannot emit a letter, so this needs a hardware keyboard, an autocomplete, or a
     * one-character paste to reach — all of which the field is handed regardless.
     *
     * Minus is permitted anywhere rather than only at the start: where a sign is *valid* is the
     * parser's business, and mid-buffer text is transient while the user is still typing.
     */
    private fun isNumericKeystroke(inserted: String, decimalSeparator: String): Boolean {
        // Only a single character is judged here; anything longer took the whole-number path, and a
        // deletion has no insertion to judge.
        val c = inserted.singleOrNull() ?: return true
        if (c in '0'..'9' || c == '-') return true
        // Either decimal key, whichever the device region emits, plus this locale's own separator for
        // the regions whose key is neither — Arabic-Indic "٫", say, which arrives already correct.
        return c.toString() in DECIMAL_KEY_CANDIDATES || c.toString() == decimalSeparator
    }

    /**
     * Drop fraction digits past [keep] while they are zeros, and the separator too if nothing is
     * left after it. A paste keeps [NumberInputConfig.significantDigits]; a value-bound commit keeps
     * [NumberInputConfig.minimumFractionDigits], so `2.500000` from the formatter reads `2.50`.
     *
     * A number that arrives whole carries the precision of wherever it was copied from, which need
     * not match this field's. `1.500` pasted into a two-digit field would otherwise be refused for
     * overflowing the cap by one digit — even though `1.500` and `1.50` are the same number, so
     * there is nothing to refuse.
     *
     * Only zeros are dropped. Trimming `1.567` to `1.56` would change the value the user supplied,
     * and silently changing it is the thing this whole path exists to prevent — so that still fails
     * the cap and is rejected, visibly.
     */
    private fun withoutFractionZerosPast(keep: Int, text: String, decimalSeparator: String): String {
        if (decimalSeparator.isEmpty()) return text
        val decIdx = text.indexOf(decimalSeparator)
        if (decIdx < 0) return text
        val fractionStart = decIdx + decimalSeparator.length
        var end = text.length
        while (end - fractionStart > keep && text[end - 1] == '0') end--
        return if (end == fractionStart) text.substring(0, decIdx) else text.substring(0, end)
    }

    /**
     * True when [newRawText] carries more fraction digits than allowed. With `significantDigits = 0`
     * the field is integer-only, so any decimal separator is rejected outright.
     */
    /**
     * True when [newRawText] carries a second decimal separator. [exceedsFractionCap] counts only
     * the digits following the *first* one, so "1.2.3" clears the cap, fails to parse, and would be
     * stored anyway — leaving `rawText` holding text that no `value` corresponds to and that
     * `commit()` cannot round-trip. A field accepts one separator or none.
     */
    private fun repeatsDecimalSeparator(newRawText: String): Boolean {
        val decSep = formatter.decimalSeparator(config.locale)
        if (decSep.isEmpty()) return false
        val first = newRawText.indexOf(decSep)
        return first >= 0 && newRawText.indexOf(decSep, first + decSep.length) >= 0
    }

    private fun exceedsFractionCap(newRawText: String): Boolean {
        val decSep = formatter.decimalSeparator(config.locale)
        val decIdx = newRawText.indexOf(decSep)
        if (decIdx < 0) return false
        if (config.significantDigits == 0) return true
        val fractionDigits = newRawText.substring(decIdx + decSep.length).count { it in '0'..'9' }
        return fractionDigits > config.significantDigits
    }
}
