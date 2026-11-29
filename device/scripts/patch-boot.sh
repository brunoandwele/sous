#!/bin/zsh
# Patches the stock boot image with Magisk on the tablet itself (magiskboot is an ARM binary).
# usage: patch-boot.sh [stock_boot.img]   -> writes ../backup/boot_magisk.img
# Magisk v30.7 is the last release with minSdk 23 (v31+ requires Android 7).
set -euo pipefail
DEV=${0:A:h}/..
APK=$DEV/tools/magisk/Magisk-v30.7.apk
BOOT=${1:-$DEV/backup/partitions/boot.bin}
OUT=$DEV/backup/boot_magisk.img
STAGE=$(mktemp -d)
R=/data/local/tmp/magisk_patch

unzip -oq $APK 'assets/*' 'lib/armeabi-v7a/*' -d $STAGE
mkdir $STAGE/push
cp $STAGE/assets/{boot_patch.sh,util_functions.sh,stub.apk} $STAGE/push/
for b in magiskboot magiskinit magisk init-ld busybox; do
  cp $STAGE/lib/armeabi-v7a/lib$b.so $STAGE/push/$b
done
cp $BOOT $STAGE/push/boot.img

adb shell "rm -rf $R && mkdir -p $R"
adb push -q $STAGE/push/. $R/
adb shell "cd $R && chmod 755 * && KEEPVERITY=true KEEPFORCEENCRYPT=true sh ./boot_patch.sh boot.img" | tr -d '\r'
adb pull -q $R/new-boot.img $OUT
adb shell "rm -rf $R"
rm -rf $STAGE

shasum -a 256 $BOOT $OUT
echo "patched: $OUT"
