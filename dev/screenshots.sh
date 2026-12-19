#!/bin/sh
# Takes the README screenshots on the device named by ANDROID_SERIAL (the TV emulator from
# dev/tv-avd.sh), with the VPN on and "Router, IPv4 only" chosen. Drives the app with D-pad key
# events only, as a remote would. PKG picks the build (default: the debug one). Leave the app on
# its home screen before running this.
# dev/readme-art.mjs then frames the pictures for the README.
set -eu
: "${ANDROID_SERIAL:?set ANDROID_SERIAL to the emulator, e.g. emulator-5554}"
out=docs/screenshots
pkg=${PKG:-casa.nerds.homie.debug}
activity=$pkg/casa.nerds.homie.ui.MainActivity
mkdir -p "$out"
focused() { adb shell dumpsys window | grep mCurrentFocus | grep -q "$activity"; }
# A key sent while another window has the focus would act there: stop instead.
key() {
  focused || { echo "$activity lost the focus before $1" >&2; exit 1; }
  adb shell input keyevent "$1"
  sleep 0.8
}
keys() { for k in "$@"; do key "$k"; done; }
shot() { adb exec-out screencap -p > "$out/$1.png"; }
# The system's VPN toast and the launcher swallow key events: wait until the app has the focus.
open() {
  # No force-stop (-S): it would kill the VPN process too.
  adb shell am start -n "$activity" >/dev/null 2>&1
  n=0
  until focused; do
    n=$((n + 1))
    [ "$n" -lt 30 ] || { echo "$activity never got the focus" >&2; exit 1; }
    sleep 1
  done
  sleep 2
}

open
# Empty the recent list (Recent queries, Clear), so the pictures show only the lookups below.
keys DPAD_LEFT DPAD_RIGHT DPAD_UP DPAD_CENTER DPAD_UP DPAD_CENTER BACK
# AAAA then A for each name; -n skips the reverse lookup of the address.
for host in example.com kernel.org wikipedia.org archlinux.org debian.org openstreetmap.org; do
  adb shell ping6 -n -c 1 -W 1 "$host" >/dev/null 2>&1 || true
  adb shell ping -n -c 1 -W 1 "$host" >/dev/null 2>&1 || true
done
sleep 1

# Home, with the focus on the on/off button.
key DPAD_LEFT
shot home
# DNS server, then Cloudflare's protocols, then an address typed with the remote.
keys DPAD_RIGHT DPAD_UP DPAD_UP DPAD_CENTER
shot picker
keys DPAD_DOWN DPAD_DOWN DPAD_CENTER
shot protocol
keys BACK DPAD_DOWN DPAD_DOWN DPAD_DOWN DPAD_DOWN DPAD_DOWN DPAD_CENTER
shot ip
keys BACK BACK
# Recent queries, with the first row open on its answer records.
keys DPAD_DOWN DPAD_CENTER DPAD_CENTER
shot recent
key BACK
# Advanced.
keys DPAD_DOWN DPAD_CENTER
shot advanced
keys BACK DPAD_LEFT
echo "Saved to $out"
