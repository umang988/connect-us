# Changelog

All notable changes to Connect Us are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## Versioning

Each release updates three things together:

1. `versionName` in `app/build.gradle.kts`: `MAJOR.MINOR.PATCH`
   - **MAJOR**: breaking changes (for example, an incompatible pairing or protocol change that forces both phones to update)
   - **MINOR**: new features that stay compatible
   - **PATCH**: bug fixes only
2. `versionCode` in `app/build.gradle.kts`: increase by 1 on every release, whatever the version bump.
3. A git tag `vMAJOR.MINOR.PATCH` on the release commit, plus a new section in this file.

Work that is not released yet goes under **Unreleased** at the top.

Then publish the release, so phones can update from Settings › About:

```sh
./gradlew assembleRelease
git push --follow-tags
powershell -ExecutionPolicy Bypass -File scripts/publish-release.ps1
```

The script creates the GitHub release for the tag and attaches the APK as `connect-us-<version>.apk`. The notes are
this file's section for that version, and the app shows them under "What's new", so write them for the people
using the app. Android only updates an app from an APK signed with the same key, so build releases on the
computer whose debug key signed the copies already installed.

## [Unreleased]

## [1.3.0] - 2026-12-11

### Added
- Pick light or dark in Settings › Colors. System, the default, still follows your phone.
- Settings › Reliability now says whether notifications and full-screen call alerts are on, like Background activity already did. Tap one to change it. Full-screen call alerts only appear on Android 14 and later.

### Changed
- You can now close any of the cards at the top of the chat that ask you to turn on notifications, full-screen call alerts, background activity or a TURN relay. Swipe the card away or tap ✕. A closed card stays hidden, and you can still change these in Settings. To see the cards again, tap Hidden chat reminders in Settings › Reliability.

## [1.2.0] - 2026-12-11

### Added
- Swipe a message to the right to reply to it. A reply arrow appears as you swipe. When you've gone far enough your phone gives a little tick, and letting go starts your reply with the keyboard open.
- Swipe a message to the left to delete it. You're asked first: Delete for me, or, for your own messages, Delete for everyone.
- Double-tap a message to react with ❤️. A heart pops up over it. Double-tap again to take the heart back.
- Tap the reaction under a message to open the reactions and change yours: pick another, tap yours again to take it back, or tap + for any emoji.
- React with any emoji. Tap + on the reaction bar to choose from every emoji, sorted into categories, with the ones you've used recently first.
- Edit your messages. Hold one of your messages and tap Edit to fix a typo or change what you said, including a photo's or video's caption. The new text replaces the old one on both phones, marked "edited". Your partner needs this version of the app to see the change.
- Choose your own quick reactions. In Settings › Reactions, tap one to swap or remove it, or tap + to add more (up to 8). You can also hold a reaction on the bar to swap it for another emoji.

### Changed
- Holding a message now shows the reactions right next to it, with Copy and Edit on the other side, instead of at the far end of a menu. Reply and Delete have moved to the swipes. With TalkBack, they're in the message's actions. The message you're holding is lit up so you can see which one it is. Holding the quoted part of a reply now opens this too, instead of jumping to the original message.
- Settings: App updates and How it works now sit together under About, each as one short line. The update row just says whether you're up to date or an update is available, and tapping it still checks, downloads or installs. Tap the ⓘ for the details and what's new. Tap How it works to open or close the explanation.

## [1.1.0] - 2026-12-11

### Added
- Settings › App updates: when a newer version is out on GitHub, tap Update now and Android installs it. It shows what's new, and your chats, pairing and keys stay as they are. The first time, Android asks to allow installs from Connect Us. The app goes to GitHub only to look for and download a new version; nothing about you or your chats is sent.
- Chat wallpaper of faint love doodles (hearts, love letter, ring, rose, moon, balloon and more), in both light and dark themes.
- Seven color palettes to choose from in Settings › Colors: Citrus glow (the new default), Midnight citrus, Rose, Iris, Terracotta, Plum + peach and Navy + marigold. Each has a light and a dark version that follows the phone's setting.

### Changed
- Refreshed look across the app. Citrus glow has a floating top bar, raised cards and soft glows. Every palette gets the new message bubbles, quote boxes, date and call chips, card-style banners, an online dot on the partner's photo, and grouped Settings with icon tiles.
- Restyled welcome and pairing, call and lock screens to match the chosen palette.
- The chat's ⋮ menu (Settings, Clear chat) and the long-press message menu are now rounded cards with icon tiles in the palette's colors, with delete actions in red.
- New app icon: a tangerine chat bubble with a heart on midnight blue, plus a themed (monochrome) icon for Android 13 and later.
- Status bar icons are now dark in light mode, so they stay readable. They also switch when the phone changes between light and dark while the app is open.

### Fixed
- Video calls: the flip-camera button now switches straight between the main front and main back camera. On phones with more than one back lens, it used to step through every lens, so a flip could land on a secondary lens and need extra taps to get back to the front.

## [1.0.0] - 2026-12-11

### Added
- Pairing of two phones by QR code, with an ECDH-derived session key.
- End-to-end encrypted chat (AES-GCM) over a WebRTC data channel.
- Audio and video calls over WebRTC, with a full-screen incoming call screen.
- Voice notes (AAC) and image sharing, with an in-app image viewer.
- Online presence.
- Encrypted MQTT "doorbell" signaling to find the other phone, with fallback brokers.
- Background link service with notifications.
- Biometric app lock; pairing keys protected by the Android Keystore.
- Light and dark themes.

[Unreleased]: https://github.com/umang988/connect-us/compare/v1.3.0...HEAD
[1.3.0]: https://github.com/umang988/connect-us/compare/v1.2.0...v1.3.0
[1.2.0]: https://github.com/umang988/connect-us/compare/v1.1.0...v1.2.0
[1.1.0]: https://github.com/umang988/connect-us/compare/v1.0.0...v1.1.0
[1.0.0]: https://github.com/umang988/connect-us/releases/tag/v1.0.0
