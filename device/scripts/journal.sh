#!/bin/zsh
# Prints the app's crash journal (files/crash-journal.txt) and retraces obfuscated frames.
# Usage: journal.sh [mapping.txt]   (default: the last local release build's mapping)
#        journal.sh --clear         (deletes the journal on the tablet)
# Release builds are not debuggable, so reading needs root (Magisk shell su); debug builds use run-as.
set -eu
PKG=br.com.andwele.sous
FILE=/data/data/$PKG/files/crash-journal.txt
ROOT=${0:A:h:h:h}

if [[ ${1:-} == --clear ]]; then
  adb shell "su -c 'rm -f $FILE'" || adb shell run-as $PKG rm -f files/crash-journal.txt
  echo "journal cleared"
  exit 0
fi

journal=$(adb exec-out "su -c 'cat $FILE 2>/dev/null'" 2>/dev/null || true)
[[ -z $journal ]] && journal=$(adb exec-out run-as $PKG cat files/crash-journal.txt 2>/dev/null || true)
if [[ -z $journal ]]; then
  echo "no crash journal on the device (no crash recorded, or no root/run-as access)"
  exit 0
fi

mapping=${1:-$ROOT/app/build/outputs/mapping/release/mapping.txt}
retrace=$(command -v retrace || true)
[[ -z $retrace && -n ${ANDROID_HOME:-} ]] && retrace=$(ls $ANDROID_HOME/cmdline-tools/*/bin/retrace 2>/dev/null | head -1 || true)

if [[ -n $retrace && -f $mapping ]]; then
  print -r -- "$journal" | "$retrace" "$mapping"
else
  print -r -- "$journal"
  echo "(not retraced: needs the 'retrace' tool from Android cmdline-tools and $mapping of the installed build)" >&2
fi
