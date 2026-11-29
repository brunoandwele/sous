#!/system/bin/sh
# Runs late_start: after the stock /enableswap.sh created its 640 KB zram (654312 bytes instead of KB).
MODDIR=${0%/*}
BB=/data/adb/magisk/busybox
LOG=$MODDIR/last_boot.log
exec >"$LOG" 2>&1
set -x

until [ "$(getprop sys.boot_completed)" = 1 ]; do sleep 2; done

# zram: 768 MB, lz4 when the kernel offers it.
ZRAM=/sys/block/zram0
if [ -e $ZRAM ]; then
  swapoff /dev/block/zram0 || $BB swapoff /dev/block/zram0
  echo 1 >$ZRAM/reset
  grep -q lz4 $ZRAM/comp_algorithm && echo lz4 >$ZRAM/comp_algorithm
  [ -e $ZRAM/max_comp_streams ] && echo 4 >$ZRAM/max_comp_streams
  echo $((768 * 1024 * 1024)) >$ZRAM/disksize
  $BB mkswap /dev/block/zram0
  $BB swapon /dev/block/zram0
fi
echo 100 >/proc/sys/vm/swappiness
echo 0 >/proc/sys/vm/page-cluster
echo 100 >/proc/sys/vm/vfs_cache_pressure

# LMK (pages of 4 KB): 72/90/108/126/216/315 MB. Leaves room for the launcher + WebView.
LMK=/sys/module/lowmemorykiller/parameters
[ -w $LMK/minfree ] && echo 18432,23040,27648,32256,55296,80640 >$LMK/minfree

# eMMC: deadline has lower latency than cfq for interactive use on this flash.
for q in /sys/block/mmcblk0/queue; do
  grep -q deadline $q/scheduler && echo deadline >$q/scheduler
  echo 512 >$q/read_ahead_kb
  echo 0 >$q/iostats
  echo 0 >$q/add_random
done

cat /proc/swaps

# MTK debug/log/GPS daemons: no use on a kitchen hub, they cost CPU wakeups and eMMC writes.
for svc in mobile_log_d mdlogger netdiag emsvr_user agpsd mnld slpd wifi2agps vtservice; do
  stop $svc
done

# No SIM: keep the modem powered off (airplane mode for the cellular radio only)
# and make sure Wi-Fi is always on.
settings put global airplane_mode_radios cell
settings put global airplane_mode_toggleable_radios bluetooth,wifi,nfc
if [ "$(settings get global airplane_mode_on)" != 1 ]; then
  settings put global airplane_mode_on 1
  am broadcast -a android.intent.action.AIRPLANE_MODE --ez state true
fi
sleep 5
svc wifi enable
set +x

# Charge limit: the tablet lives on the charger, so hold the battery between 50% and 80%.
# MTK battery driver: "<usb_current_unlimited> <cmd_discharging>"; 1 = charger IC off.
CMD=/proc/mtk_battery_cmd/current_cmd
CAP=/sys/class/power_supply/battery/capacity
STOP_AT=80
RESUME_AT=50
[ -w $CMD ] || exit 0
state=charging
echo "0 0" >$CMD
while true; do
  cap=$(cat $CAP)
  if [ $state = charging ] && [ "$cap" -ge $STOP_AT ]; then
    echo "0 1" >$CMD && state=holding
    echo "$(date '+%F %T') cap=$cap -> holding" >>"$LOG"
  elif [ $state = holding ] && [ "$cap" -le $RESUME_AT ]; then
    echo "0 0" >$CMD && state=charging
    echo "$(date '+%F %T') cap=$cap -> charging" >>"$LOG"
  fi
  sleep 60
done
