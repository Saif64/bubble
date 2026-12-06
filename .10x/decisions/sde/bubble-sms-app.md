# SDE · bubble-sms-app

## Slice 0 (2026-12-06): PR #1 (0a) and PR #2 (0b, stacked)

**Built**
- Gradle 9.9.3 wrapper (checksum pinned); AGP 9.5.3 with built-in Kotlin, aligned to 2.5.0 by the Compose compiler plugin; version catalog.
- `:app` (`io.github.saif64.bubble`, minSdk 33, compileSdk 37.1, targetSdk 37), edge-to-edge activity.
- `check<Variant>NoInternet` gate via `SingleArtifact.MERGED_MANIFEST`, proven by a negative check.
- Roborazzi harness with goldens in `app/src/test/screenshots`; CI with build, tests, screenshots, lint, gates, and ktlint 1.8.0 (checksum-verified).
- `BubbleColors`, `BubbleShapes`, `BubbleType`, `BubbleTheme` (always black); `BubbleIcons` (Lucide `lucide_ic_*` drawables).
- `WelcomeScreen` (screen 11) with 5 goldens; `MainActivity` shows it.

**Deviations from the plan**
- `compileSdk` is **37.1** (`release(37) { minorApiLevel = 1 }`): Compose BOM 2026.12.00 (Compose 1.13.1) requires it. Gradle installed SDK Platform 37.1 under the already-accepted SDK license.
- **Robolectric tests render on SDK 35** (`app/src/test/resources/robolectric.properties`): Robolectric 4.18.1 needs Java 21 for SDK 36 and 37, and the toolchain is Java 17. Moving to Java 21 later lets tests move to 37.
- `createComposeRule` comes from `androidx.compose.ui.test.junit4.v2` (the v1 one is deprecated).
- `settings.gradle.kts` landed in Task 1 (the plugin repositories were needed to resolve the root plugins), and `include(":app")` in Task 2.
- **Floating components** (`FloatingCircleButton`, `FloatingPill`) moved to slice 1, where the inbox first uses them, so no unused code ships.
- Added `.editorconfig` (ktlint official style plus a `@Composable` naming exemption) and a ktlint checksum pin (security review finding).

**Tech debt**
- `WelcomeScreen(onSetDefault = {})` is a no-op until slice 1 (marked `shortcut:` in `MainActivity`).
- GitHub Actions are pinned by major tag, not commit SHA (low risk; see the security review).

## Slice 6a (2026-12-06, Logic track): smart classifier, on `main`

**Built** (`app/src/main/kotlin/io/github/saif64/bubble/smart/`, pure Kotlin, no Android imports, no logging)
- `SmartClassifier.classify(sender, body, isKnownContact, hasOutgoing): SmartResult(category, code, amountMinor, direction)`. Order Codes → Money → Promos → Unknown → People; overrides and block rules stay with the caller.
- `normalizeDigits(text)`: public, Bangla `০–৯` → ASCII, same length, so slice 7 search can use it on index and query.
- `CodeExtractor`: 4–8 digits or `123 456` / `123-456` within 40 chars of `code/OTP/PIN/verification/one-time/কোড/ওটিপি/পিন/ভেরিফিকেশন`. Rejects amounts, times, dates, decimals, masked accounts, hotlines (`call 16247`), TrxIDs, USSD and "promo/voucher/zip code".
- `MoneyParser`: `Tk`/`Tk.`/`BDT`/`Taka`/`৳` before or `টাকা`/`Tk`/`/-` after; lakh and international commas; exact poisha (`12.345` → no amount rather than a guess); skips fee/charge/VAT/balance amounts; direction from the first in/out verb (English and Bangla).
- `Senders`: MFS, bank and OTP-service IDs compared as lowercase letters and digits; any ID containing "bank" counts as a bank.

**Decisions within the spec**
- "Known OTP sender format" = a known bank, MFS or OTP service may have the code further than 40 chars from the keyword, or use wording such as "valid for 3 minutes" instead. This keeps bank OTPs that quote an amount out of Money.
- A money sender's SMS with offer wording and no transaction marker (TrxID, balance, "successful", সফল) is a Promo, so bKash/Nagad offers don't add to Money totals.
- "No reply possible" = alphanumeric sender or a numeric short code of up to 6 digits.
- Regexes avoid repeated groups: Java's engine recursed per repetition and threw `StackOverflowError` on a 60k-char body (caught by a test).

**For the UI track (6b)**
- Spec order puts Codes before People, so a saved contact texting "Gate code 4821" is a Code and would be auto-deleted after 24 h. Consider skipping auto-delete for known contacts.
- Catch any `Throwable` from `classify` in the receiver and fall back to People (spec §8 step 3); none is expected.

## Slice 12a (2026-12-06, Logic track): MMS PDU codec, on `main`

**Built** (`app/src/main/kotlin/io/github/saif64/bubble/sms/mms/`, pure Kotlin, no logging). Choice and spike evidence: ADR-006.
- `MmsPduParser.parse(pdu: ByteArray): MmsPdu?` returns `NotificationInd(transactionId, contentLocation, from, subject, messageSize)` or `RetrieveConf(transactionId, messageId, from, to, cc, subject, date, contentType, parts)`. Malformed input or other message types give `null`; it never throws. Addresses lose their `/TYPE=PLMN` suffix.
- `SendReqComposer.compose(transactionId, to, parts, subject = null): ByteArray` writes an MMS 1.2 `m-send-req`: insert-address From, one To per recipient (numbers become `+digits/TYPE=PLMN`, e-mail kept), Message-Class Personal, `multipart.related` with a generated SMIL first part (`start=<smil>`). Parts get a default name (`text_N.txt` / `part_N`) and Content-ID when none is given. It throws `IllegalArgumentException` for no recipients, no parts, or an address with no digits and no `@`.
- `MmsPart(contentType, data, charset, name, contentId, contentLocation)`, `MmsPart.text(String)` for UTF-8 text, and `part.text()` to decode.

**Decisions**
- Encoded strings with a charset are bounded by their length rather than a NUL, so UCS-2/UTF-16 subjects survive.
- No Date, Delivery-Report or Read-Report headers in `m-send-req` (all optional; the MMSC stamps the date). Add Delivery-Report when the "Delivery reports" setting is wired.
- The part-count check (`count <= remaining / 3`) stops a hostile PDU from allocating a huge list.

**Not handled (see ADR-006):** Content-Transfer-Encoding parts, nested multiparts (one opaque part), charsets other than UTF-8, US-ASCII, ISO-8859-1 and UTF-16. Not tested against real carrier PDUs: no phone connected.

**For the UI track (12b):** pass `transactionId` from an injected random source ("T" plus hex). Use `RetrieveConf.from + to + cc` minus the phone's own number for group membership. Write `contentType` to `ct_t` and each part to `content://mms/part`.
