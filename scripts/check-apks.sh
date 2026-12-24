#!/usr/bin/env bash
# Inspect the packaged manifest and DEX, not only the Gradle configuration.
set -euo pipefail
cd "$(dirname "$0")/.."
tools="${ANDROID_HOME:-${ANDROID_SDK_ROOT:?Set ANDROID_HOME}}/build-tools/36.0.0"
tmp=$(mktemp -d)
trap 'rm -r "$tmp"' EXIT
for edition in basic advanced; do
  for build in debug release; do
    file="app/build/outputs/apk/$edition/$build/app-$edition-$build"
    if [[ "$build" == release ]]; then file="$file-unsigned"; fi
    file="$file.apk"
    "$tools/aapt" dump xmltree "$file" AndroidManifest.xml >"$tmp/manifest"
    "$tools/aapt" dump badging "$file" >"$tmp/info"
    unzip -p "$file" 'classes*.dex' >"$tmp/code"
    grep -Fq 'android.hardware.usb.host' "$tmp/manifest"
    grep -aFq 'Lapp/local/g9sleep/Lamp;' "$tmp/code"
    grep -aFq 'bilibili://space/185577546' "$tmp/code"
    grep -aFq 'https://space.bilibili.com/185577546' "$tmp/code"
    "$tools/aapt" dump permissions "$file" | grep '^uses-permission' >"$tmp/requested" || true
    if grep -vE "^uses-permission: name='(android[.]permission[.](INTERNET|POST_NOTIFICATIONS|RECEIVE_BOOT_COMPLETED|FOREGROUND_SERVICE|FOREGROUND_SERVICE_SPECIAL_USE)|moe[.]shizuku[.]manager[.]permission[.]API_V23)'$" "$tmp/requested"; then
      echo "Unexpected permission in $file" >&2; exit 1
    fi
    if [[ "$edition" == basic ]]; then
      grep -Fq "package: name='app.local.g9sleep.basic'" "$tmp/info"
      if grep -qE 'uses-permission|E: (receiver|provider|service)' "$tmp/manifest" ||
         grep -aEq 'Lio/github/muntashirakon/adb/|Lrikka/shizuku/|Lapp/local/g9sleep/(Boot|Engine|G9Port|Starter|Bridge|PadNavigation|PadMouse|MouseInput|MousePanel|SpeedAdjuster);' "$tmp/code"; then
        echo "Unexpected advanced components in $file" >&2; exit 1
      fi
    else
      grep -Fq "package: name='app.local.g9sleep'" "$tmp/info"
      grep -Fq 'android.permission.INTERNET' "$tmp/manifest"
      grep -Fq 'android.permission.POST_NOTIFICATIONS' "$tmp/manifest"
      grep -aFq 'Lio/github/muntashirakon/adb/AbsAdbConnectionManager;' "$tmp/code"
      grep -Fq 'moe.shizuku.manager.permission.API_V23' "$tmp/manifest"
      grep -Fq 'android.permission.RECEIVE_BOOT_COMPLETED' "$tmp/manifest"
      grep -Fq 'android.permission.BIND_ACCESSIBILITY_SERVICE' "$tmp/manifest"
      grep -Fq 'android.permission.FOREGROUND_SERVICE_SPECIAL_USE' "$tmp/manifest"
      grep -aFq 'Lapp/local/g9sleep/PadMouse;' "$tmp/code"
      # The release resource optimizer shortens XML paths.
      nav=$("$tools/aapt" dump --values resources "$file" |
        awk -F'"' '/:xml\/pad_navigation: t=/ {getline; print $2}')
      test -n "$nav"
      "$tools/aapt" dump xmltree "$file" "$nav" > "$tmp/nav"
      grep -Eq 'canPerformGestures.*0xffffffff' "$tmp/nav"
      grep -Eq 'canRetrieveWindowContent.*0x0$' "$tmp/nav"
      grep -aFq 'Lapp/local/g9sleep/PadNavigation;' "$tmp/code"
      grep -aFq 'Lapp/local/g9sleep/Engine;' "$tmp/code"
    fi
    if [[ "$build" == debug ]]; then "$tools/apksigner" verify "$file"; fi
    echo "OK $file"
  done
done
