#!/bin/zsh
# Helpers for driving the tablet UI over adb via uiautomator dumps.
# usage: ui.sh dump            -> prints text/desc nodes with center coords
#        ui.sh tap "<regex>"   -> taps first node whose text/content-desc matches
set -e
dump() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml | tr '>' '\n' | grep -oE '(text|content-desc)="[^"]+".*bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' |
    sed -E 's/^(text|content-desc)="([^"]+)".*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]"/\2|\3 \4 \5 \6/' |
    while IFS='|' read -r label b; do
      set -- ${=b}; echo "$label @ $(( ($1+$3)/2 )),$(( ($2+$4)/2 ))"
    done
}
case "$1" in
  dump) dump ;;
  tap)
    line=$(dump | grep -iE "^($2) @" | head -1)
    [ -z "$line" ] && { echo "not found: $2" >&2; exit 1; }
    xy=${line##* @ }; adb shell input tap ${xy%,*} ${xy#*,}; echo "tapped: $line" ;;
esac
