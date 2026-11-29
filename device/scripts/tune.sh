#!/bin/zsh
# No-root system tuning for the kitchen hub (Android 6.0 / MT6580). Idempotent.
s() { adb shell settings put "$1" "$2" "$3"; printf '%-8s %-38s = %s\n' "$1" "$2" "$(adb shell settings get "$1" "$2" | tr -d '\r')"; }

# Window/transition animations off; app animator left at 1.0 so the custom
# launcher (Compose/ValueAnimator) still animates as designed.
s global window_animation_scale 0
s global transition_animation_scale 0
s global animator_duration_scale 1

# Always-on hub: screen stays on while powered, Wi-Fi never sleeps.
s global stay_on_while_plugged_in 3
s global wifi_sleep_policy 2
s system screen_off_timeout 2147483647

# Fixed landscape (panel is natively 1280x800).
s system accelerometer_rotation 0
s system user_rotation 0

# tzdata on this ROM is 2015f and still applies Brazilian DST (abolished in 2019).
# America/Fortaleza is UTC-3 with no DST in those old rules; NTP stays on.
s global auto_time 1
s global auto_time_zone 0
adb shell service call alarm 3 s16 America/Fortaleza >/dev/null
printf '%-8s %-38s = %s\n' prop persist.sys.timezone "$(adb shell getprop persist.sys.timezone | tr -d '\r')"

# Kill background radio scanning and location (weather uses a configured city).
s global wifi_scan_always_enabled 0
s global ble_scan_always_enabled 0
s global wifi_networks_available_notification_on 0
adb shell settings put secure location_providers_allowed -gps >/dev/null
adb shell settings put secure location_providers_allowed -network >/dev/null
printf '%-8s %-38s = %s\n' secure location_providers_allowed "'$(adb shell settings get secure location_providers_allowed | tr -d '\r')'"

# No GMS -> no package verifier; allow sideloading.
s global package_verifier_enable 0
s global verifier_verify_adb_installs 0
s secure install_non_market_apps 1

# Quieter UI.
s system sound_effects_enabled 0
s system lockscreen_sounds_enabled 0
s global heads_up_notifications_enabled 0

# Free cache space and drop leftovers from removed apps.
adb shell pm trim-caches 64G
adb shell 'rm -rf /sdcard/mtklog /sdcard/.WinZip /sdcard/WinZip /sdcard/3DFox /sdcard/UolNoticias /sdcard/Download/* \
  /sdcard/Android/data/com.google.* /sdcard/Android/data/com.rock.gota /sdcard/Android/data/com.winzip.android \
  /sdcard/Android/data/com.yandex.browser /sdcard/Android/data/com.fox3d.controller /sdcard/Android/data/de.crysxd.octoapp \
  /sdcard/Android/obb/com.google.* 2>/dev/null'
echo "storage cleanup done"
