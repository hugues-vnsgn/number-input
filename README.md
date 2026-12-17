# number-input

[![Maven Central](https://img.shields.io/maven-central/v/io.github.hugues-vnsgn/number-input)](https://central.sonatype.com/artifact/io.github.hugues-vnsgn/number-input)
[![License](https://img.shields.io/badge/license-Apache%202.0-blue)](LICENSE)
[![Platforms](https://img.shields.io/badge/platforms-Android%20%7C%20iOS-lightgrey)](#requirements)

A locale-aware numeric text field for **Compose Multiplatform** (Android + iOS), with live thousands
grouping as you type and a Clear / ± / Done toolbar attached to the keyboard.

<p align="center">
  <img src="docs/demo.gif" alt="Typing 2500000 into a vi-VN field: digits group live into 2.500.000, then ± flips the sign and Done commits" width="300">
  &nbsp;&nbsp;&nbsp;
  <img src="docs/screenshot.png" alt="Four fields configured for en-US, vi-VN, de-DE and an unsigned en-US, with the Vietnamese keyboard toolbar" width="300">
</p>

On iOS the toolbar is a real `UIInputAccessoryView` on a native `UITextField` — not a Compose
imitation floating above the keyboard. On Android it rides the IME animation via `imePadding()`.

## Why

Formatting money in a text field is deceptively fiddly: the caret drifts once you insert separators,
`.` on the decimal keypad is wrong on half the world's locales, and "1.234" means a thousand in Berlin
and one-point-two-three-four in Boston. This handles those cases and keeps the parsed `Double` and the
displayed string in agreement.

- **Live grouping** while typing, using the locale's real separators.
- **Locale-correct decimals** — the keypad always emits `.`, which is translated to `,` on de-DE,
  vi-VN and friends.
- **Caret never jumps** on Android; grouping is a display-only transformation with a proper
  `OffsetMapping`.
- **Fixed decimal precision** with `significantDigits`, including `0` for integer-only currencies
  such as the Vietnamese đồng.
- **Keyboard toolbar** with Clear, sign toggle and Done, enabled/disabled by shared rules on both
  platforms.
- **Follows light/dark** for the parts the library draws itself — the keypad and its toolbar row —
  without a theme to read. Set any of those colours explicitly to opt out.
- **No Material dependency** — `compose.runtime` / `foundation` / `ui` only. Styling comes from
  `NumberInputStyle`, so it drops into any design system.

## Requirements

| | |
|---|---|
| Kotlin | 2.2.20 or newer |
| Compose Multiplatform | 1.9.0 or newer |
| Android | `minSdk` 21, JVM target 11 |
| iOS | `iosArm64`, `iosSimulatorArm64`, `iosX64` |

Kotlin klibs have no forward compatibility, so a consumer on an **older** Kotlin than 2.2.20 cannot
resolve the iOS artifacts at all. The floor is deliberately low; it is not a stale number.

## Installation

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        mavenCentral()
        google()
    }
}
```

```kotlin
// shared/build.gradle.kts
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation("io.github.hugues-vnsgn:number-input:2.5.0")
        }
    }
}
```

<details>
<summary>Using a version catalog</summary>

```toml
# gradle/libs.versions.toml
[versions]
numberInput = "2.5.0"

[libraries]
number-input = { module = "io.github.hugues-vnsgn:number-input", version.ref = "numberInput" }
```

```kotlin
commonMain.dependencies {
    implementation(libs.number.input)
}
```
</details>

## Quick start

```kotlin
import dev.viethung.numberinput.NumberInputConfig
import dev.viethung.numberinput.NumberInputField
import dev.viethung.numberinput.NumberInputHost

@Composable
fun AmountScreen() {
    var amount by remember { mutableStateOf<Double?>(null) }

    NumberInputHost {
        Column(Modifier.padding(16.dp)) {
            NumberInputField(
                value = amount,
                onValueChange = { amount = it },
                modifier = Modifier.fillMaxWidth(),
                config = NumberInputConfig(
                    significantDigits = 2,
                    locale = "en-US",
                    placeholder = "Enter amount",
                ),
            )
        }
    }
}
```

`value` is a nullable `Double` — `null` means empty, which is distinct from `0.0`.

`onValueChange` fires only on genuine changes, and pushing a new `value` in from the parent is
ignored while the user is mid-edit, so this binds safely to a ViewModel without feedback loops.

## Android setup (required)

The keyboard toolbar cannot track the IME unless the host Activity opts in. A library cannot set
these for you:

```xml
<!-- AndroidManifest.xml -->
<activity
    android:name=".MainActivity"
    android:windowSoftInputMode="adjustResize" />
```

```kotlin
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()          // required for IME insets
        setContent { AmountScreen() }
    }
}
```

Then wrap your screen in `NumberInputHost`, which renders the toolbar bottom-aligned so Compose can
animate it in lockstep with the keyboard.

Without the host the field still works — it falls back to drawing the toolbar inline directly beneath
itself, so the actions stay reachable, but it will not follow the keyboard.

On **iOS** `NumberInputHost` does nothing; the system attaches the accessory view itself. It is
accepted on both platforms so the same code compiles everywhere.

## Hoisted state

To drive the field from a ViewModel or DI graph, own the `NumberInputState` and use the other
overload:

```kotlin
class CheckoutViewModel : ViewModel() {
    val amount = NumberInputState(
        initialValue = 1_234.5,
        config = NumberInputConfig(significantDigits = 2, locale = "de-DE"),
    )
}

@Composable
fun Checkout(viewModel: CheckoutViewModel) {
    NumberInputHost {
        NumberInputField(state = viewModel.amount)
    }
}
```

`NumberInputState` is a plain class holding Compose snapshot state, not a `ViewModel` — the component
is a field, not a screen. Updates are synchronous, so tests need no dispatcher control.

| Member | Meaning |
|---|---|
| `value: Double?` | Parsed value; `null` when empty |
| `rawText: String` | Edit buffer, **always ungrouped**, using the locale's decimal separator |
| `phase: NumberInputPhase` | `Idle` or `Editing` |
| `clear()` / `toggleSign()` | The toolbar actions |
| `syncExternalValue(v)` | Push a value in; ignored mid-edit |
| `syncExternalText(t)` | Push text into a text-bound state (seeded with `initialText`); ignored mid-edit |

## Configuration

```kotlin
NumberInputConfig(
    significantDigits = 3,       // 0..9, the most fraction digits. 0 = integer-only
    locale = "en-US",            // BCP-47 tag driving separators and parsing
    allowNegative = true,        // false disables ± and clamps a negative seed to 0
    placeholder = "",
    useBuiltInKeypad = false,    // true swaps the system keyboard for this library's keypad
    minimumFractionDigits = null, // 0..significantDigits; null = significantDigits (fixed width)
)
```

`significantDigits = 0` rejects the decimal separator outright rather than merely capping it — which
is what you want for the Vietnamese đồng:

```kotlin
NumberInputConfig(significantDigits = 0, locale = "vi-VN", placeholder = "Nhập số tiền")
// 2500000 renders as 2.500.000, and "," is refused
```

### Built-in keypad

`useBuiltInKeypad = true` replaces the system keyboard with a keypad drawn by this library, identical on
both platforms. Its decimal key shows **this field's** separator rather than the device region's, so a
de-DE field offers `,` on a US phone instead of a `.` that has to be translated after the fact.

```kotlin
NumberInputConfig(significantDigits = 2, locale = "de-DE", useBuiltInKeypad = true)
```

It is off by default deliberately. The system keyboard is what users expect, and it brings dictation,
paste and every accessibility affordance the OS provides; the keypad trades those for a correct decimal
key and identical behaviour across platforms. Keys grey out exactly when a press would be refused — the
decimal key once a separator is present or on an integer-only field, digits once the fraction is full.

**Wrap the screen in `NumberInputHost`.** The keypad is Compose on both platforms, so unlike the default
iOS toolbar it cannot be attached to the system keyboard and needs the host to sit above the safe area.
The keypad carries its own Clear / ± / Done row, so you never get both it and the toolbar.

Without a host, the two platforms degrade differently: Android renders the keypad inline beneath the
field — usable, but it pushes content down and does not animate — while **iOS falls back to the system
keyboard**, because there is nothing to draw a keypad into and suppressing the keyboard anyway would
leave the field impossible to type in. That fallback gives you the device region's decimal key, which is
the one thing the keypad is there to fix. Values stay correct either way. Use a host.

**Reserve space for it.** The keypad overlays your content, so a field low on the screen would sit
behind it. `Modifier.numberInputKeypadPadding()` is the keypad's counterpart to `Modifier.imePadding()`
— apply it to the **scroll container**, before `verticalScroll`:

```kotlin
Column(
    Modifier
        .fillMaxSize()
        .imePadding()                 // the system keyboard, for your other fields
        .numberInputKeypadPadding()   // this library's keypad
        .verticalScroll(scrollState)
) { /* fields */ }
```

Order matters: padding the container shrinks the viewport, which is what lets a focused field scroll up
out from behind the keypad. Padding the content inside it only adds space below and leaves the obscured
region exactly as it was. The padding is zero unless a keypad is showing, so it costs nothing on the
default path.

If you need the raw figure, `LocalNumberInputKeypadHeight` carries it. It animates in step with the
keypad, so key any `LaunchedEffect` on `LocalNumberInputKeypadTargetHeight` instead — that one changes
once per open rather than once per frame.

## Styling and localisation

```kotlin
NumberInputStyle(
    textColor = MaterialTheme.colorScheme.onSurface,
    textSize = 18.sp,
    borderColor = MaterialTheme.colorScheme.outline,
    cornerRadius = 8.dp,
    toolbar = NumberInputToolbarStyle(
        backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
        tint = MaterialTheme.colorScheme.primary,
        clearLabel = "Xoá",      // defaults are English
        signLabel = "±",
        doneLabel = "Xong",
    ),
)
```

Styling is grouped into three objects: the field's own properties sit on `NumberInputStyle`, the
Clear / ± / Done row on `NumberInputToolbarStyle`, and the built-in keypad on
`NumberInputKeypadStyle`. See [Migrating to 2.0.0](#migrating-to-200) if you are coming from 1.x.

> The toolbar labels default to English and will ship to every user that way. Pass localised strings
> from your own resources.

### The field's typeface (2.2.0)

The field takes **two** font values, and which one applies depends on the platform:

```kotlin
NumberInputStyle(
    fontFamily = BeVietnamPro,           // Compose renderer — the Android field
    iosFontName = "BeVietnamPro-Medium", // UIKit renderer — the iOS field, a PostScript name
)
```

They are separate because a Compose `FontFamily` cannot cross into UIKit, and this library cannot
resolve one down to a PostScript name. A single `fontFamily` would style Android and silently do
nothing on iOS — which is why neither existed before 2.2.0. Setting only one is legal and gives the
platform default on the other.

Three things to know before the iOS half works:

- **The font has to be registered with your app**, not just bundled for Compose. Add the files to the
  Xcode target and list them under `UIAppFonts`. Compose resources are invisible to UIKit.
- **`iosFontName` is a PostScript name** (`"BeVietnamPro-SemiBold"`), not a family or a filename.
  Read it out of the font rather than guessing.
- **Both failures are silent.** An unregistered or misspelled name falls back to the system font
  rather than throwing, so check it on a device once instead of trusting that it compiled.

Because a PostScript name already identifies one face, `textWeight` stops selecting a face when
`iosFontName` is set — ask for the weight you want by name. It still applies on the fallback.

The keypad and the toolbar row are Compose on both platforms, so they need only the single
`fontFamily` on `NumberInputKeypadStyle` and `NumberInputToolbarStyle`.

### Light and dark

Most of `NumberInputStyle` defaults to neutral literals, because the field is yours to theme — this
library depends on `compose.foundation`, not Material, so it has no theme to read.

The colours the library draws *itself* are the exception: the keypad's background and its keys'
fills and glyphs, and the toolbar row's background and tint. There is no design system for a consumer
to bring for a stand-in system keyboard, so those default to `Color.Unspecified` and resolve against
the device's light/dark appearance:

```kotlin
NumberInputStyle()                                  // keypad and toolbar follow the OS appearance
NumberInputStyle(                                   // key fill pinned white in both appearances
    keypad = NumberInputKeypadStyle(
        restKey = NumberInputKeyStyle(backgroundColor = Color.White),
    ),
)
```

Setting any of them opts that one colour out and leaves the rest following the appearance. This is
per-colour, not a mode switch. `Color.Transparent` counts as a deliberate choice; only
`Color.Unspecified` — the default — is treated as unset.

They follow the **device**, not the `MaterialTheme` around them, matching the system keyboard they stand
in for. If your app is dark-only or light-only against the platform setting, set the five explicitly.

The **field's** style surface is deliberately small: every property on `NumberInputStyle` itself maps
to *both* a Compose `BasicTextField` and a UIKit `UITextField`. Anything that would work on only one
platform — gradients, arbitrary shapes, `letterSpacing` — is left out rather than accepted and silently
ignored. That is also why there is no `fontFamily` on `NumberInputStyle`: a Compose `FontFamily`
cannot cross into UIKit, so it would style the field on Android and do nothing on iOS.

The keypad and the toolbar row are Compose on *both* platforms, so they are not bound by that rule —
`NumberInputKeypadStyle.fontFamily` and `NumberInputToolbarStyle.fontFamily` do exist, and work
everywhere. You bundle and register the font; the library only accepts the family it is handed.

## Migrating to 2.0.0

2.0.0 groups styling into three objects. The field's own properties stay on `NumberInputStyle`; the
eight keypad and toolbar properties move. Nothing renders differently — an unstyled keypad in 2.0.0 is
pixel-identical to 1.x. The change is mechanical:

| 1.x | 2.0.0 |
|---|---|
| `toolbarBackgroundColor` | `toolbar.backgroundColor` |
| `toolbarTint` | `toolbar.tint` |
| `clearLabel` / `signLabel` / `doneLabel` | `toolbar.clearLabel` / `.signLabel` / `.doneLabel` |
| `keypadBackgroundColor` | `keypad.backgroundColor` |
| `keyBackgroundColor` | `keypad.restKey.backgroundColor` |
| `keyTextColor` | `keypad.restKey.contentColor` |
| `keyTextSize` | `keypad.restKey.textSize` |
| `keyHeight` / `keyCornerRadius` | `keypad.keyHeight` / `keypad.keyCornerRadius` |
| `backspaceLabel` | `keypad.backspaceLabel` |
| `backspaceContentDescription` | `keypad.backspaceContentDescription` |
| `decimalContentDescription` | `keypad.decimalContentDescription` |

`disabledAlpha` stays where it is.

**One behaviour change.** With `allowNegative = false`, the ± button is now **omitted** from the bar
rather than shown permanently greyed — on the Compose row and iOS's native `UIToolbar` alike. A button
that can never become enabled for the life of the field is dead weight. If a UI test asserted on a
disabled `numberInput.toolbar.toggleSign`, it must now assert absence. (The keypad's decimal key on an
integer-only field is deliberately the opposite call: it stays visible and greyed, because hiding it
would leave a hole in a fixed grid.)

The action order also follows ± → Clear → Done now, on both platforms. Every test tag still resolves;
only the left-to-right positions moved.

**Haptics are on by default.** The built-in keypad ticks on each accepted press. Set
`NumberInputConfig(keypadHaptics = false)` to opt out.

### What 2.0.0 adds

Enough styling surface to reproduce a real design spec without the library carrying any brand value:

- **Per-key roles and states.** `keypad.restKey`, `utilityKey`, `pressedKey` and `disabledKey` are
  four `NumberInputKeyStyle` objects — one per swatch in a typical spec. Unset, `utilityKey` falls back
  to `restKey` and `disabledKey` falls back to dimming by `disabledAlpha`, which is 1.x's rendering.
  Pressed and disabled contribute **colours only**; geometry always stays with the role, so a
  bottom-aligned separator stays bottom-aligned in every state.
- **Grid metrics** (`contentPadding`, `keySpacing`), a **hard shadow lip** (`shadowColor`,
  `shadowHeight` — an offset edge, not an elevation shadow), `fontFamily`, `tabularFigures`, and an
  optional `backspaceIcon` for designs whose brand font lacks U+232B.
- **Accessory-bar chrome**: `NumberInputToolbarActionStyle` for the `action`, `done` and `navigation`
  buttons, plus bar `height`, `contentPadding`, `itemSpacing`, `bottomBorderColor` and label
  typography. Every default is "no chrome", i.e. the bare tinted text 1.x drew.
- **A centred `hint`** on the toolbar style, a **`leadingAccessory`** slot on `NumberInputHost` for a
  brand mark, and **`onPrevious` / `onNext`** field-navigation callbacks on `NumberInputField`.
- **Hold-to-repeat backspace**: 400 ms, then a delete every 80 ms until release or an empty buffer.

`onPrevious` / `onNext` render in the **Compose** row only. iOS's system-keyboard path builds a native
`UIToolbar`, and this library exposes no way to move focus into another `UITextField` — so on iOS they
are usable with `useBuiltInKeypad` and a host, where you drive focus yourself.

### What 2.2.0 adds

Three additions, no removals or renames. Every one defaults to the 2.1.0 behaviour, so upgrading is a
version bump — unless you construct `NumberInputStyle` **positionally**, since the two font values sit
with the other text properties rather than at the end of the list. That is a compile error, not a
silent shift, because no adjacent property shares their type. Named arguments, which every example
here uses, are unaffected.

- **A font seam on the field**: `NumberInputStyle.fontFamily` for the Compose renderer and
  `iosFontName` for the UIKit one. See [The field's typeface](#the-fields-typeface-220) — in
  particular why it is two values and what fails silently.
- **A `formatter` parameter on the value-based `NumberInputField`**, so injecting your own number
  formatting no longer means hoisting the state. See [Custom formatting](#custom-formatting).
- **`NumberInputTags` is public**, replacing internal constants your tests had to retype. See
  [Testing](#testing).

### What 2.3.0 fixes

One addition and four rendering fixes. Unlike 2.2.0 this release **changes what you see** — every item
below was the field drawing something other than what the style asked for, so a field that looks
correct today may move. Read the two marked *visible change* before upgrading.

- **`NumberInputStyle.contentPadding`** (`PaddingValues`, default `horizontal = 12.dp, vertical = 10.dp`).
  Until now this was hardcoded to those values on Android and **absent entirely on iOS**, where a
  `UITextField` draws its text flush to its own bounds. *Visible change on iOS:* text moves 12dp
  inward. Pass `PaddingValues(0.dp)` to keep the old iOS rendering. It sits with the other text
  properties, so positional construction is a compile error rather than a silent shift.
- **`textAlign` now works on Android.** It was accepted, passed into the field's `TextStyle`, and
  silently ignored: a single-line `BasicTextField` measures its text at the text's own width, so there
  was nothing for the alignment to happen within, and the value stayed at the leading edge whatever you
  set. iOS was always correct. *Visible change on Android:* any field with `TextAlign.End` or `Center`
  moves to where it was asked to be.
- **`borderWidth = 0.dp` now means no border on Android.** It drew a 1px hairline in `borderColor`,
  because `Modifier.border` admits a zero width and strokes it as a hairline. iOS drew nothing, so the
  same style rendered differently per platform.
- **The field fills the height it is given.** Its background and border wrapped their content, so a
  field with an explicit height — which iOS requires — drew short of its own bounds and sat against the
  top edge. The text is now vertically centred.
- **The built-in keypad's background reaches the physical bottom edge**, with only the keys inset by
  the navigation bar, which is what a system keyboard does. The screen no longer shows through beneath
  it, and `LocalNumberInputKeypadHeight` — previously short by the navigation-bar inset — now reports
  the full height, so `Modifier.numberInputKeypadPadding()` reserves the right amount.
- **iOS rounded fields no longer show white corner notches.** `cornerRadius` rounds the hosted
  `UITextField`'s layer, and the interop container behind it is opaque white, so the corners cut away
  exposed it — invisible on a white surface, four bright notches on any other. The interop view is now
  clipped to the same shape.

**Known limitation, unchanged:** `backgroundColor = Color.Transparent` does not show through on iOS.
The interop container is opaque white and sits above whatever is drawn behind the field, so a
transparent field reads as white rather than as its parent. Give iOS fields an opaque
`backgroundColor`.

### What 2.4.0 adds

One visibility change, nothing else. `NumberInputKeypad` is public.

It finishes what 2.2.0 started. `NumberInputTags` was promoted to public API as a testing contract,
but every composable carrying those tags stayed internal, so a consumer could not mount anything the
contract addresses. In production the keypad is still drawn by `NumberInputHost` when the focused
field requests it, and that is what your app should keep doing — the public constructor is for tests
and previews.

It matters most on iOS, where the host's path cannot be reached from a test at all: the field there is
a hosted `UITextField`, and interop views cannot be created under `runComposeUiTest`
(`LocalInteropContainer not provided`), let alone focused by a Compose test. Composing the keypad
directly against a `NumberInputState` — which is how this library's own semantics tests drive it — is
the supported way to assert on the keypad identifiers and the state they produce.

```kotlin
val state = NumberInputState(config = NumberInputConfig(locale = "de-DE"))
setContent { NumberInputKeypad(state = state, style = NumberInputStyle(), onDone = {}) }

onNodeWithTag(NumberInputTags.keypadDigit(7)).performClick()
onNodeWithTag(NumberInputTags.KEYPAD_DECIMAL).performClick()
assertEquals("7,", state.rawText)   // the decimal key follows the field's locale, not the device's
```

### What 2.5.0 adds

A text binding and a minimum fraction width. A field bound to a `Double` behaves exactly as in 2.4.1.

**Text binding.** Bind the field to text when the number is stored as an exact decimal:

```kotlin
var unitCost by remember { mutableStateOf("2.5") }
NumberInputField(
    text = unitCost,
    onTextChange = { unitCost = it },
    config = NumberInputConfig(significantDigits = 6, minimumFractionDigits = 2, allowNegative = false),
)
// Done leaves "2.50"; "999999999999.999999" and "0.0825" stay exactly as typed.
```

The text is canonical: no grouping, and the locale's decimal separator. The value-bound field commits
by formatting its `Double`, and a `Double` holds about 15 significant digits, so
`999999999999.999999` came back as `1000000000000.000000`. The text-bound commit never goes through
a `Double`. It drops a trailing separator (`12.` becomes `12`), adds a leading zero (`.5` becomes
`0.5`), pads the fraction to `minimumFractionDigits`, and keeps every typed digit.

The seed text is kept as given, even when it has more fraction digits than `significantDigits`
allows. The cap applies to keystrokes, so a stored amount opens as it was stored, a further digit is
refused, and deleting still works. With negatives off, a typed or pasted minus is refused.
Grouping while typing, the decimal-key translation and paste resolution work as in the value-bound
field. To hoist the state, construct `NumberInputState(initialText = "…", config = …)` and push
parent changes with `syncExternalText`.

**`minimumFractionDigits`.** The fewest fraction digits a commit leaves, from `0` to
`significantDigits`. With `significantDigits = 6` and `minimumFractionDigits = 2`, `2.5` commits as
`2.50` instead of `2.500000`. A value-bound field trims its formatter's trailing zeros down to the
minimum, and a text-bound field pads the typed text up to it. `null`, the default, keeps the fixed
width of `significantDigits` that 2.4.1 always wrote.

## Custom formatting

`LocaleNumberFormatter` is public and injectable. If your app already renders numbers its own way,
supply your implementation instead of inheriting this library's — mixing two strategies in one app
produces visibly inconsistent separators.

```kotlin
class MyFormatter : LocaleNumberFormatter {
    override fun format(value: Double, significantDigits: Int, locale: String): String = TODO()
    override fun parse(rawText: String, locale: String): Double? = TODO()
    override fun formatLive(rawText: String, locale: String): String = TODO()
    override fun decimalSeparator(locale: String): String = TODO()
    override fun groupingSeparator(locale: String): String = TODO()
}

NumberInputState(formatter = MyFormatter(), config = config)
```

The defaults are `DecimalFormat` on Android and `NSNumberFormatter` on iOS.

Since 2.2.0 the value-based overload takes one too, so injecting a formatter no longer forces you to
hoist the state and rebuild the outward/inward binding by hand:

```kotlin
val formatter = remember { MyFormatter() }

NumberInputField(
    value = amount,
    onValueChange = { amount = it },
    formatter = formatter,
)
```

Supply a **stable** instance — it keys the field's `remember` alongside `config`, so constructing one
inline rebuilds the state on every recomposition, exactly as an inline `NumberInputConfig` would.
Omitting it keeps the platform formatter.

One reason to reach for this: `significantDigits` is a fixed width to the platform formatters, not a
cap, so they pad. A field configured for three digits shows `4.200` and `0.000` on load. If your
house style trims trailing zeros, that is not reachable by configuration — only by supplying a
formatter, after which the digit count goes back to being just the typing cap.

## Testing

Elements carry stable identifiers — Compose test tags on Android, `accessibilityIdentifier` on iOS.
Since 2.2.0 they are public API on `NumberInputTags`, so your tests can reference the constants
instead of retyping the strings; a rename here then breaks your build rather than your assertions.

| Element | `NumberInputTags` | Identifier |
|---|---|---|
| Field | `FIELD` | `numberInput.field` |
| Clear | `TOOLBAR_CLEAR` | `numberInput.toolbar.clear` |
| Sign toggle | `TOOLBAR_SIGN` | `numberInput.toolbar.toggleSign` |
| Done | `TOOLBAR_DONE` | `numberInput.toolbar.done` |
| Hint | `TOOLBAR_HINT` | `numberInput.toolbar.hint` |
| Logo slot | `TOOLBAR_LOGO` | `numberInput.toolbar.logo` |
| Previous / next | `TOOLBAR_PREVIOUS` / `TOOLBAR_NEXT` | `numberInput.toolbar.previous` / `.next` |
| Keypad | `KEYPAD` | `numberInput.keypad` |
| Decimal key | `KEYPAD_DECIMAL` | `numberInput.keypad.decimal` |
| Backspace | `KEYPAD_BACKSPACE` | `numberInput.keypad.backspace` |
| Digit key | `keypadDigit(n)` | `numberInput.keypad.<n>` |

These identify the *component*, not the instance, so a screen with several fields addresses them by
index. In an iOS accessibility dump they appear as `AXUniqueId`.

The keypad is Compose on both platforms and is therefore drivable from a Compose UI test. The
**field** is not, on iOS: it is a hosted `UITextField`, which Compose can neither type into nor read.
Drive input by tapping keypad identifiers and assert on the value callback rather than on the field's
rendered text.

## How it works

Shared logic lives in `commonMain` and is UI-framework-free; each platform only renders.

- **Android** — a `BasicTextField` whose buffer stays ungrouped. `NumberGroupingVisualTransformation`
  inserts separators for display with an `OffsetMapping` built by construction, so the caret never
  drifts.
- **iOS** — a native `UITextField` via `UIKitView`, because only UIKit can attach a real
  `inputAccessoryView` to the keyboard. Its buffer *is* grouped, so the field converts at the
  boundary.

`rawText` is always ungrouped on both platforms; grouping is display-only. `commit()` is reached only
by losing focus, and both platforms route Done through focus loss, so there is a single commit path.

Since 2.4.0 `NumberInputKeypad` is public, so a test can mount the keypad directly against a
`NumberInputState` and drive those identifiers — the only way to reach it on iOS, where the field is a
hosted `UITextField` that no Compose test harness can create. See [What 2.4.0 adds](#what-240-adds).

## Building

```bash
./gradlew :number-input:testDebugUnitTest      # commonTest + androidTest on the JVM
./gradlew :number-input:iosSimulatorArm64Test  # commonTest + iosTest on a simulator
./gradlew :number-input:allTests               # every target
./gradlew :number-input:publishToMavenLocal    # consume from another project via mavenLocal()
```

<details>
<summary>Releasing to Maven Central (maintainers)</summary>

Releases come from CI, so they do not depend on one laptop holding the keys. Bump `version` in
`number-input/build.gradle.kts`, merge, then push a matching tag:

```bash
git tag -a v2.2.0 -m "2.2.0" && git push origin v2.2.0
```

`.github/workflows/release.yml` tests every target, publishes to Central and opens the GitHub
release. It refuses to publish if the tag and the project version disagree, or if any of the four
secrets below are unset — both before the build rather than after it. Run the workflow manually on a
branch first if you want to prove it out; on a non-tag ref it tests and assembles without publishing.

It needs four repository secrets: `MAVEN_CENTRAL_USERNAME`, `MAVEN_CENTRAL_PASSWORD`,
`SIGNING_IN_MEMORY_KEY` (the ASCII-armoured secret key, **with real newlines** — the `\n` form below
is only for properties files, which cannot hold them) and `SIGNING_IN_MEMORY_KEY_PASSWORD`.

To publish by hand instead, put the same credentials in `~/.gradle/gradle.properties`:

```properties
mavenCentralUsername=<Central Portal token username>
mavenCentralPassword=<Central Portal token password>

signingInMemoryKey=<ASCII-armoured GPG secret key, newlines as \n>
signingInMemoryKeyPassword=<key passphrase>
```

```bash
./gradlew :number-input:publishAndReleaseToMavenCentral
```

Signing is enabled only when a signing key is present, so `publishToMavenLocal` keeps working on a
machine with no GPG key.
</details>

## License

Apache 2.0 — see [LICENSE](LICENSE).
