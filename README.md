# Sous.

A voice-first kitchen companion built on a 2015 Android tablet that was headed for a drawer.

Sous turns a rooted Multilaser M10A (MediaTek MT6580, 4× Cortex-A7 @ 1.3 GHz, 2 GB RAM, Android 6.0)
into an always-on kitchen hub: a launcher you talk to, backed by Gemini, that can play music and video
while you cook.

> **Status:** the device work is done; the app is at its first commit (an Android Studio template renamed
> to Sous). Everything under "Planned" below is a design decision, not shipped code.

## Why this is interesting

Official Spotify, Netflix and YouTube apps dropped Android 6 years ago, the CPU is slower than a 2014
phone, and the stock ROM ships expired root certificates and a time zone database that still applies a
daylight-saving rule abolished in 2019. Making this hardware useful means working at every layer:

| Layer | What was done | Where |
|---|---|---|
| Boot | Full partition backup over MediaTek BROM, Magisk patch, flashed without unlocking (secure boot off) | [`device/README.md`](device/README.md) |
| Kernel / memory | Fixed a stock zram script that wrote bytes instead of KB (640 KB swap → 768 MB), tuned LMK and I/O scheduler | [`device/magisk-module`](device/magisk-module) |
| Power | Charge limiter holding the battery between 50 % and 80 % through the MTK battery driver | [`service.sh`](device/magisk-module/kitchenhub/service.sh) |
| Trust | 82 modern root CAs overlaid into the system store (Let's Encrypt, GTS R1–R4) | Magisk module |
| System | 141 → ~57 packages, GMS removed, modem powered off, ADB over Wi-Fi that survives reboots | [`device/scripts`](device/scripts) |
| Media | WebView 106 (last for Android 6) with Widevine L3; OAuth moved to Chrome after WebView logins were blocked | [`device/README.md`](device/README.md) |

## Planned app architecture

- **Modules:** `:app` (launcher, composition root) → `:feature:*` → `:core:domain`, `:core:ui`.
  Integrations (Gemini, Spotify, audio/AEC, TTS) live in `:gateway:*` and depend only on `:core:domain`.
  Boundaries are checked by architecture tests, not by convention.
- **Dependency injection:** constructor injection with a hand-written container; no reflection at startup.
- **Errors:** gateways turn exceptions into sealed results at the edge.
- **Release builds:** R8 full mode with obfuscation, logging removed at compile time, a small local crash
  journal instead of Logcat.
- **Secrets:** no API key ships inside the APK; credentials are entered on the device and stored with the
  Android Keystore.

## Working with AI agents

This repository is developed with Claude Code under explicit guardrails: change zones, small pull
requests, architecture rules checked in CI and an end-of-task check that feeds findings back to the
agent. See `AGENTS.md` once the governance pull request lands.

## Building

Requires JDK 17 and the Android SDK (API 37). `./gradlew assembleDebug`.

## License

[Apache-2.0](LICENSE). The Magisk module overlays public root certificates from AOSP
(`system/ca-certificates`, Apache-2.0).
