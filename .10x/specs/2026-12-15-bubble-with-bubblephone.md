# Bubble next to bubblePhone and bubbleMail

**Status:** agreed with the owner on 2026-12-15: the apps don't sync, and Bubble gets the two small changes below. Nothing is built.
Anything marked **(my call)** was not decided by the owner. Correct any of them.

## Decided by the owner

- One phone only: no internet sync and no second phone.
- No sync between the apps either, as long as bubblePhone's call screens work without it at no real battery or CPU cost. They do: Android lets the default phone app read texts, so bubblePhone looks things up itself (its ADR-005).
- A number is blocked through Android's own list, accepting that Android deletes its texts.

## To build in Bubble

Two separate PRs, in any order. Neither needs bubblePhone.

| Change | Why it is useful | Cost on the phone |
|---|---|---|
| 1. Open the existing chat | Text in Contacts, a dialer or bubblePhone lands in the conversation, not on an empty New message sheet | One lookup when you tap Text |
| 2. Block once | Blocking a number stops its calls and texts, in every app | None. Android does the check, and a blocked text no longer wakes Bubble |

### 1. Open the existing chat
- A request from another app for **one number, with no words of its own**, opens that number's chat if there is one. Otherwise the New message sheet opens as today, so nothing typed or shared is lost.
- Looking up the chat must not create an empty thread.
- Where: `MainActivity.routeOf` and the code that opens its route.
- **Done when** Text on a contact with a chat opens it, and a new number, several numbers, or a request with words opens the sheet.

### 2. Block once
**Before building:** write ADR-013, since this changes where blocks live (012 is kept for Google Play). Redraw the block sheet and show the owner.

- **Phone numbers** go to Android's list (`BlockedNumberContract`), which the default SMS app may use.
- **Their new texts are deleted before Bubble sees them, codes included, and can't be recovered.** The sheet says "They aren't deleted" today (`block_number_note`). It must warn of this instead.
- **Business names** stay on Bubble's own list, silent and kept in Spam & blocked. Names can't call, and Android matches them letter for letter, so a new spelling would get through. **(my call)**
- **Numbers blocked before the update** stay as they are: silent and kept. Moving them would delete texts nobody agreed to lose. Unblock and block again to change one. **(my call)**
- A number blocked in another app shows as blocked in Bubble. Unblocking clears both lists, also from "Move to" in the inbox.
- If Android's list can't be used (another user on the phone, or Bubble isn't the default SMS app), Bubble's own list is used as today.
- Where: `BlockRepository`, `ProfileViewModel`, `InboxViewModel.move`, `strings.xml`. No database change.
- **Done when**, on the owner's phone, a number blocked in Bubble can neither call nor text, one blocked in the dialer shows as blocked in Bubble, and unblocking in either app brings both back.

After a call to emergency services, Android turns blocking off for a while. Bubble can't change that.

## Why not sync

| Route | Why not |
|---|---|
| A private link between the apps | Not needed. It would also need each app to trust the other's signing certificate, and could stop working when the phone refuses to wake the other app |
| Calls inside a Bubble chat | Google doesn't list the call log for SMS apps, and Bubble is going to Google Play |
| Same Wi-Fi | Needs `INTERNET`, which ADR-003 bans |
| Google's Nearby Connections | Closed-source Play services |
| Bluetooth | Our own pairing, encryption and conflict handling, for a second phone nobody asked for |
| Google Drive through bubbleMail | "Messages never leave this phone" |

Nothing from texts or calls may reach bubbleMail: it is the one app that goes online. Bubble already opens it through `mailto:`.

## Sources (read 2026-12-15)
[Phone role permissions](https://android.googlesource.com/platform/packages/modules/Permission/+/refs/heads/main/PermissionController/res/xml/roles.xml) · [Blocked numbers](https://developer.android.com/reference/android/provider/BlockedNumberContract) · [How Android drops a blocked text](https://android.googlesource.com/platform/frameworks/opt/telephony/+/refs/heads/main/src/java/com/android/internal/telephony/InboundSmsHandler.java) · [How it matches a sender](https://android.googlesource.com/platform/packages/providers/BlockedNumberProvider/+/refs/heads/main/src/com/android/providers/blockednumber/BlockedNumberProvider.java) · [Play SMS and call log policy](https://support.google.com/googleplay/android-developer/answer/10208820) · [Local network permission](https://developer.android.com/privacy-and-security/local-network-permission) · [Nearby Connections](https://developers.google.com/nearby/connections/overview)
