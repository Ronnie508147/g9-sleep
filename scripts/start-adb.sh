#!/usr/bin/env bash
# Optional one-time launch of the advanced edition from an authorized computer.
set -euo pipefail
adb_bin="${ADB:-adb}"
device=("$adb_bin")
if [[ $# == 1 ]]; then device+=(-s "$1"); elif [[ $# != 0 ]]; then
  echo "Usage: $0 [serial]" >&2; exit 2
fi
shell() { "${device[@]}" shell "$@" | tr -d '\r'; }
[[ $(shell getprop ro.product.model) == TB323FU ]] || { echo "Only TB323FU is supported." >&2; exit 1; }
[[ $(shell am get-current-user) == 0 ]] || { echo "Switch to the device owner first." >&2; exit 1; }
shell '
set -e
apk=$(pm path --user 0 app.local.g9sleep | sed -n "1s/^package://p")
case "$apk" in
  /data/app/*/app.local.g9sleep-*/base.apk) ;;
  *) echo "Install G9 Sleep Advanced first." >&2; exit 1 ;;
esac
if ! pidof G9Sleep >/dev/null; then
  CLASSPATH="$apk" app_process /system/bin app.local.g9sleep.Starter
  sleep 2
fi
pidof G9Sleep >/dev/null || { echo "Service did not start." >&2; exit 1; }
echo "G9Sleep is running. Verify its status in the app."
'
