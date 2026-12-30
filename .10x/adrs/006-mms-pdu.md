# ADR-006: A minimal Kotlin MMS PDU codec, with AOSP's parser as the reference

**Status:** Accepted; the codec is in Rust since ADR-017
**Date:** 2026-12-06
**Feature:** bubble-sms-app
**Author:** 10x-Team (SDE, Logic track; slice 12a spike)

## Context
Bubble sends and receives MMS through `SmsManager.sendMultimediaMessage` and `downloadMultimediaMessage` (spec §8). The platform moves the bytes but has no public API to read or write them: the app must parse `m-notification-ind` (from the WAP push) and `m-retrieve-conf` (the downloaded message), and compose `m-send-req`. These are binary PDUs defined by OMA-TS-MMS_ENC (v1.2/1.3) on top of WAP-230-WSP encodings. ADR-003 forbids any network stack, and the spec requires GPL-3.0-compatible dependencies that are F-Droid-friendly.

## Spike findings (checked 2026-12-06)
| Option | What it is | Findings |
|---|---|---|
| AOSP `com.google.android.mms.pdu` | `frameworks/base/telephony/common/…/pdu`, Apache-2.0 | 23 Java files. `PduParser` is 2,027 lines and `PduComposer` 1,230. They are hidden platform classes (`@UnsupportedAppUsage`), so they can't be called, only copied. They import `android.util.Log`, `TextUtils`, `ContentResolver`, `Uri` and `Build`, and `PduPersister` is tied to the provider. A copy brings in ~5k lines of Java, most of it for PDUs Bubble never sees. |
| `klinker41/android-smsmms` | The library QKSMS used | Archived on GitHub. Last release v5.2.5 (2019-10-24). |
| `org.fossify:mmslib` 1.0.1 (`FossifyOrg/mmslib`) | Fossify Messages' maintained fork of klinker's library | Apache-2.0, maintained (last push 2026-10-09), but published only on JitPack (not Maven Central). It has 201 Java files: its own APN HTTP transaction stack on OkHttp 2.5.0 (2015), copies of `android.net`/`com.android.internal.*` classes, a SMIL DOM, and a `FileProvider` merged into our manifest. |

## Decision
Write a small Kotlin codec in `sms/mms/` (pure Kotlin, no Android imports) that covers exactly what Bubble needs:
- parse `m-notification-ind` and `m-retrieve-conf`, including multipart bodies;
- compose `m-send-req` with text and image parts, group recipients and a generated SMIL part.

It is written from the OMA and WSP specs. AOSP's `PduParser` and `PduComposer` are the behavioural reference (header codes, the well-known content-type table, `/TYPE=PLMN` addresses, `<cid>` quoting, `Name` and `Charset` parameter choices), and the source files say so. No AOSP code is copied, so there are no Apache NOTICE obligations.

## Alternatives Considered
| Alternative | Pros | Cons | Why Not |
|---|---|---|---|
| Copy the AOSP PDU classes | Most carrier quirks already handled | ~5k lines of Java we don't need; Android-only APIs make plain JVM tests impossible; mixed Java in a Kotlin-only lint/ktlint setup | Too much unowned code for three PDUs |
| `org.fossify:mmslib` | Maintained; used in production by Fossify | JitPack-only supply chain; ships a second network stack (OkHttp 2.5) that ADR-003 rules out; adds a provider to the merged manifest; we would use under 5% of it | Conflicts with ADR-003 and the dependency policy |
| `klinker41/android-smsmms` | Widely used historically | Archived, unmaintained since 2019 | Dead |

## Consequences
### Positive
- About 500 lines we own, unit-tested on the JVM with hand-built PDUs; no new dependency.
- Malformed input returns `null` instead of throwing, so the WAP push receiver can't crash on a bad PDU.
### Negative
- Rare encodings AOSP tolerates are not handled yet: `Content-Transfer-Encoding` (base64 or quoted-printable) parts, nested multiparts (kept as one opaque part), and charsets other than UTF-8, US-ASCII, ISO-8859-1 and UTF-16.
### Risks
- **A carrier PDU the codec misreads.** Mitigation: device QA with GP, Robi and Banglalink group MMS before v1 ships. A failed parse leaves the message to be downloaded again, never lost. Each new quirk gets a test built from the offending PDU's layout.

## Dependencies
- Depends on: ADR-002 (messages are written to `content://mms`), ADR-003 (no network stack).
- Constrains: slice 12b (receive and send wiring) uses `MmsPduParser.parse` and `SendReqComposer.compose`.
