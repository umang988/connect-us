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

## [Unreleased]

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

[Unreleased]: https://github.com/umang988/connect-us/compare/v1.0.0...HEAD
[1.0.0]: https://github.com/umang988/connect-us/releases/tag/v1.0.0
