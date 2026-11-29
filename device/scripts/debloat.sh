#!/bin/zsh
# Debloat for Multilaser M10A-PagSeguro (MT6580/MT8321, Android 6.0).
# Third-party apps are fully uninstalled. System apps are removed for user 0 only
# (Android 6.0 MRA58K denies `pm disable-user` to the shell). The APK path of every
# removed system app is logged to ../backup/removed_paths.txt and APKs living in
# /data/app (updated system apps) are pulled to ../backup/apks so restore.sh can
# bring any of them back. A factory reset also restores all system apps.

UNINSTALL=(
  com.baidu.map.location
  com.fox3d.controller
  com.geeetech.administrator.easyprint
  com.kabacon.octoremote
  com.tools4monitoring.print3d
  com.ultimaker.curaconnect
  com.winzip.android
  de.crysxd.octoapp
  fr.yochi76.printoid.phones.trial
  jp.co.canon.android.printservice.plugin
  com.mxtech.videoplayer.ad
)

REMOVE_USER0=(
  # Vendor / carrier bloat
  com.mediatek.schpwronoff
  com.android.providers.partnerbookmarks
  com.android.wallpapercropper
  br.com.martinlabs.multilaser.runin
  br.com.uol.ps
  br.com.uol.uolhostmail
  br.uol.noticias
  com.yandex.browser
  com.rock.gota
  com.roco.autogen
  com.roco.gsensorcali
  com.example
  # MediaTek extras (voice services compete for the single mic)
  com.mediatek.voicecommand
  com.mediatek.voiceextension
  com.mediatek.voiceunlock
  com.mediatek.mtklogger
  com.mediatek.atci.service
  com.mediatek.lbs.em2.ui
  com.mediatek.ygps
  com.mediatek.nlpservice
  com.mediatek.omacp
  com.mediatek.calendarimporter
  com.mediatek.dataprotection
  com.mediatek.factorymode
  # SIM / eSE stack (no SIM use on a kitchen hub)
  org.simalliance.openmobileapi.service
  org.simalliance.openmobileapi.eseterminal
  org.simalliance.openmobileapi.uicc1terminal
  org.simalliance.openmobileapi.uicc2terminal
  com.android.stk
  com.android.mms
  com.android.dialer
  com.android.calllogbackup
  # AOSP extras
  com.android.browser
  com.android.calendar
  com.android.calculator2
  com.android.contacts
  com.android.email
  com.android.fmradio
  com.android.gallery3d
  com.android.soundrecorder
  com.android.facelock
  com.android.printspooler
  com.android.bookmarkprovider
  com.android.galaxy4
  com.android.noisefield
  com.android.phasebeam
  com.android.wallpaper.holospiral
  com.android.wallpaper.livepicker
  com.android.dreams.phototable
  com.android.dreams.basic
  com.android.wallpaper
  # Google apps + GMS (frozen on 23.04, no longer serves Android 6 well)
  com.google.android.apps.docs
  com.google.android.apps.maps
  com.google.android.apps.photos
  com.google.android.apps.tachyon
  com.google.android.apps.cloudprint
  com.google.android.apps.enterprise.dmagent
  com.google.android.gm
  com.google.android.music
  com.google.android.videos
  com.google.android.youtube
  com.google.android.talk
  com.google.android.feedback
  com.google.android.googlequicksearchbox
  com.google.android.marvin.talkback
  com.google.android.tag
  com.google.android.partnersetup
  com.google.android.onetimeinitializer
  com.google.android.setupwizard
  com.google.android.backuptransport
  com.google.android.configupdater
  com.google.android.syncadapters.calendar
  com.google.android.syncadapters.contacts
  com.google.android.gsf.login
  com.android.vending
  com.google.android.gms
  com.google.android.gsf
)

installed=$(adb shell pm list packages | tr -d '\r' | sed 's/^package://')

for p in $UNINSTALL; do
  grep -qx "$p" <<<"$installed" || continue
  printf '%-55s uninstall: %s\n' "$p" "$(adb shell pm uninstall "$p" | tr -d '\r')"
done

BACKUP_DIR=${0:A:h}/../backup
mkdir -p $BACKUP_DIR/apks
for p in $REMOVE_USER0; do
  grep -qx "$p" <<<"$installed" || continue
  apk=$(adb shell pm path "$p" | tr -d '\r' | head -1 | sed 's/^package://')
  echo "$p $apk" >> $BACKUP_DIR/removed_paths.txt
  [[ $apk == /data/app/* ]] && adb pull "$apk" "$BACKUP_DIR/apks/$p.apk" >/dev/null 2>&1
  adb shell am force-stop "$p" >/dev/null 2>&1
  printf '%-55s %s\n' "$p" "$(adb shell pm uninstall -k --user 0 "$p" | tr -d '\r')"
done
