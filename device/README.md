# Device: Multilaser M10A-PagSeguro

MT6580 (reported as MT8321), 4x Cortex-A7 @ 1.3 GHz, armeabi-v7a only, 2 GB RAM, 16 GB eMMC,
10" 1280x800 @ 160 dpi, Android 6.0 (API 23, MRA58K), kernel 3.18.19, SELinux enforcing.
Rooted with Magisk v30.7 (last release with minSdk 23; v31+ needs Android 7).

## Root (2026-11-28)

- Secure boot is off (SBC/SLA = False), so a patched boot image boots without unlocking.
- Full dump (all partitions except userdata) in `backup/partitions/` + `SHA256SUMS`.
  `nvram`/`nvdata`/`protect1`/`protect2` hold calibration and the Wi-Fi MAC — never lose them.
- `backup/boot_magisk.img` = stock `boot.bin` patched by `scripts/patch-boot.sh`.
- BROM mode: power off, hold Vol+ and Vol−, plug USB. Commands wait for it:
  - flash: `scripts/mtk w boot backup/boot_magisk.img`
  - unroot / recover: `scripts/mtk w boot backup/partitions/boot.bin`
- Shell root: Magisk → SuperUsuário → `[SharedUID] Shell` enabled.

### Magisk module `kitchenhub` (`magisk-module/`, install with `scripts/install-module.sh`)

- zram 768 MB lzo (stock `/enableswap.sh` writes `654312` bytes instead of KB → 640 KB zram),
  swappiness 100, page-cluster 0.
- LMK minfree 72/90/108/126/216/315 MB; eMMC scheduler `deadline`, read-ahead 512 KB.
- ADB over Wi-Fi on port 5555 survives reboots.
- Charge limit 50–80 % via `/proc/mtk_battery_cmd/current_cmd` (`"0 1"` = charger off).
- 82 modern root CAs from AOSP `system/ca-certificates` overlaid into `/system/etc/security/cacerts`
  (ISRG Root X1/X2, GTS Root R1–R4, Amazon, DigiCert G5, …): Let's Encrypt sites work in WebView/Chrome
  and Google endpoints survive the GlobalSign R1 expiry (2028-01-28).
- Stops MTK log/engineering/GPS daemons (mobile_log_d, mdlogger, netdiag, emsvr_user, agpsd, mnld,
  slpd, wifi2agps, vtservice).
- No SIM: airplane mode for the cellular radio only (modem powered off), Wi-Fi forced on.
- Boot log: `/data/adb/modules/kitchenhub/last_boot.log`.

### Media apps

- SmartTube stable 32.80 (`org.smarttube.stable`, APK in `tools/apks/`): plays YouTube with HW decode
  (~50 % CPU total in HD); start-up takes ~30 s (SABR streaming).
- WebView 106.0.5249.126 (last for Android 6), Google-signed (same cert as the Play Store build,
  SHA-256 `6faf3c41…6fe5`), splits in `tools/apks/webview-106/`
  (`adb install-multiple -r tools/apks/webview-106/*.apk`). Factory WebView 53 stays in /system.
  With a desktop Chrome UA, open.spotify.com renders fully (layout was broken on 95).
- Logins inside a WebView: Google sign-in is refused ("browser may not be secure") and
  accounts.spotify.com email login fails ("Ops! Algo deu errado") with any UA. The same Spotify login
  works in Chrome 95. An integrated Spotify player is not planned: Spotify documents only HTTPS or
  `127.0.0.1` redirects, and its [developer policy](https://developer.spotify.com/policy) bars voice
  control (III.3) and overlapping its audio with other audio (III.7). What remains is opening Spotify
  in Chrome 95 by touch.

## Current state (2026-11-28)

- 0 accounts, 0 device admins, screen lock = none (Device Owner–ready).
- 141 → 57 packages (incl. Magisk, SmartTube, WebView Probe). GMS, GSF, Play Store and all Google apps removed for user 0.
  Kept: Chrome 95 (OAuth/browser), WebView 106, Google TTS (2022), Gboard 5.1 (factory), Launcher3.
- MemAvailable at idle: 1.14 GB → 1.63 GB. Clean boot in ~63 s, no crash loops.
- Settings: window/transition animations 0, animator 1.0, stay on while plugged, Wi-Fi never sleeps,
  fixed landscape, location off, background scans off, sideloading on, package verifier off.

## Scripts

| Script | Purpose |
|---|---|
| `scripts/debloat.sh` | Removes bloat (re-runnable, e.g. after a wipe). Logs to `backup/removed_paths.txt`. |
| `scripts/restore.sh <pkg>… \| all` | Reinstalls removed apps (`backup/apks/<pkg>/` base+splits, or the /system APK). |
| `scripts/tune.sh` | No-root settings tuning (idempotent). |
| `scripts/ui.sh dump \| tap "<regex>"` | Drives the Settings UI via uiautomator. |
| `scripts/setup-mtkclient.sh` / `scripts/mtk` | Installs and runs MTKClient (BROM access). |
| `scripts/patch-boot.sh [boot.img]` | Patches a boot image with Magisk on the tablet → `backup/boot_magisk.img`. |
| `scripts/install-module.sh` | Installs the `kitchenhub` Magisk module (reboot to apply). |

Android 6.0 MRA58K denies `pm disable-user` to the shell, so removal uses `pm uninstall -k --user 0`.
`com.mediatek.voicecommand` is persistent: it crash-loops right after removal until the next reboot.

## Hardware facts that constrain the app

- Video HW decode: H.264 ≤ 1920x1088, VP9/HEVC/VP8 ≤ 1280x720. Widevine L3 only (SD).
- Wi-Fi 2.4 GHz only (MT6580 CONSYS). USB host (OTG) supported.
- Single microphone (`ro.mtk_dual_mic_support=0`). AEC available: AOSP WebRTC pre-processing
  (`libwebrtc_audio_preprocessing.so`) and MTK speech enhancement (`libspeech_enh_lib.so`,
  active with `AudioSource.VOICE_COMMUNICATION`).
- RAM: ~1.6 GB available at idle + 768 MB zram (lzo only, no lz4 in this kernel).
- WebView 106 / Chrome 95: MSE + Widevine EME (L3) work. AV1 is advertised but software-decoded —
  reject `av01` in `MediaSource.isTypeSupported`. Let's Encrypt (ISRG) roots are not trusted.
- TLS: TLS 1.2 native. Modern roots come from the Magisk module (see above); without root, ship
  GTS Root R1–R4 / ISRG X1 in a custom `TrustManager` (Network Security Config is API 24+).
- Time: tzdata 2015f — timezone is America/Fortaleza (UTC-3) to avoid the obsolete Brazilian DST.
  Use `ZoneId.of("America/Fortaleza")`-equivalent offsets or rely on the device default zone.
- Official Spotify (Android 7+), Netflix (Android 9+) and YouTube apps no longer support Android 6.
  Viable: SmartTube / own Media3 player for YouTube. librespot (Spotify Connect receiver) is out: it needs
  Premium and its own README calls the use "probably forbidden".
- Charging from a computer USB port (~470 mA) loses against screen-on load: use a 2 A wall charger.
