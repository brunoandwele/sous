#!/bin/zsh
# Restores apps removed for user 0 by debloat.sh.
# usage: restore.sh <pkg>...   (or "all")
# Updated apps are reinstalled from ../backup/apks/<pkg>/ (base + splits);
# factory-only apps are reinstalled from their original /system APK.
BACKUP_DIR=${0:A:h}/../backup
[[ $1 == all ]] && set -- ${(f)"$(cut -d' ' -f1 $BACKUP_DIR/removed_paths.txt | sort -u)"}
for p in "$@"; do
  if [[ -d $BACKUP_DIR/apks/$p ]]; then
    res=$(adb install-multiple -r $BACKUP_DIR/apks/$p/*.apk 2>&1 | tail -1)
  else
    apk=$(grep "^$p " $BACKUP_DIR/removed_paths.txt | tail -1 | cut -d' ' -f2)
    res=$(adb shell "cp '$apk' /data/local/tmp/r.apk && pm install -r /data/local/tmp/r.apk; rm -f /data/local/tmp/r.apk" | tr -d '\r' | tail -1)
  fi
  printf '%-55s %s\n' "$p" "$res"
done
