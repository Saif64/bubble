# Product manager · bubble-sms-app

**Date:** 2026-12-06 · **Spec:** `.10x/specs/2026-12-06-bubble-sms-app-design.md` (screens §7, build order §15)

## Users
- **Owner:** daily driver on a dual-SIM OPPO phone (ColorOS 17). Wants the iOS look, tweakability, and fast OTP handling.
- **Friends:** Android 13+ in Bangladesh. They install from GitHub Releases and expect it to "just work" as their SMS app.

## Problem
Google Messages' UI isn't liked. Textra can't be made to look right. Nothing sorts Bangladeshi OTP, bKash and bank SMS on the device with zero network access.

## Core user stories (v1)
1. As the owner, I set Bubble as my SMS app and immediately see all my existing texts (slices 0–1).
2. I read and reply in an iOS-style chat, on either SIM (slice 2).
3. A code arrives while Bubble is closed: I get a notification and copy the code in one tap (slices 3, 6).
4. I start a new text by name or number, to one person or a group (slices 4, 12).
5. I pin, mute, block, and give people their own colour and sound (slice 5).
6. I see all codes and all money alerts on their own screens (slice 6).
7. I search any word, English or Bangla, across all texts (slice 7).
8. I react, swipe, multi-select, and delete with confirmation (slice 8).
9. I schedule a birthday text for 8 AM tomorrow, or every Friday (slice 9).
10. I lock Bubble with my fingerprint and hide previews on the lock screen (slice 10).
11. I change theme, colours, text size, wallpaper and app icon (slice 11).
12. I send and receive photos and group texts (slice 12).
13. I back up to an encrypted file and restore it on a new phone (slice 13).
14. Friends install and update Bubble from GitHub Releases (slice 14).

## Success criteria
- **Daily use:** after slices 0–3, the owner uses Bubble as their only SMS app for 2 weeks with **zero missed or late OTPs**. An OTP notification appears within 2 seconds of the carrier delivering it.
- **No message loss:** switching to Google Messages and back shows identical threads.
- **UI fidelity:** every screen's screenshot test is approved against `design/screens.html`, and the goldens change only via reviewed PRs.
- **Bangla:** the Bangla SMS corpus tests pass (display, part count, code and amount extraction, search).
- **Privacy:** the release manifest has no `INTERNET` permission (checked in CI).
- **Friends:** at least one friend installs from GitHub Releases without help, using the README.

## Out of scope for v1
RCS, Bangla UI translation, tablets and foldables, Wear OS, cloud backup, the Play Store.
