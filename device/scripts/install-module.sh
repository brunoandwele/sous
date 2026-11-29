#!/bin/zsh
# Installs/updates the kitchenhub Magisk module (needs root granted to shell). Reboot to apply.
set -euo pipefail
SRC=${0:A:h}/../magisk-module/kitchenhub
T=/data/local/tmp/kitchenhub
# The boot animation is generated, not versioned: build it before pushing the module.
python3 ${0:A:h}/bootanimation/gerar.py $SRC/system/media/bootanimation.zip
adb shell "rm -rf $T"
adb push -q $SRC $T
adb shell "su -c 'rm -rf /data/adb/modules/kitchenhub && cp -r $T /data/adb/modules/kitchenhub \
  && chmod 755 /data/adb/modules/kitchenhub/*.sh && chown -R 0:0 /data/adb/modules/kitchenhub \
  && chmod 644 /data/adb/modules/kitchenhub/system/etc/security/cacerts/* \
  && chmod 644 /data/adb/modules/kitchenhub/system/media/bootanimation.zip \
  && chcon -R u:object_r:system_file:s0 /data/adb/modules/kitchenhub/system \
  && rm -rf $T && ls -l /data/adb/modules/kitchenhub'" | tr -d '\r'
