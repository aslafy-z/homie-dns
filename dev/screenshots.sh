#!/bin/sh
# Takes the README screenshots on the device named by ANDROID_SERIAL (the TV emulator from
# dev/tv-avd.sh), with the VPN on and "Router, IPv4 only" chosen. Drives the app with D-pad key
# events only, as a remote would. PKG picks the build (default: the debug one).
set -eu
: "${ANDROID_SERIAL:?set ANDROID_SERIAL to the emulator, e.g. emulator-5554}"
out=docs/screenshots
pkg=${PKG:-casa.nerds.homie.debug}
mkdir -p "$out"
key() { adb shell input keyevent "$1"; sleep 0.8; }
shot() { adb exec-out screencap -p > "$out/$1.png"; }

# Some lookups for the recent list.
for host in example.com wikipedia.org github.com kernel.org; do
  adb shell ping -c 1 -W 2 "$host" >/dev/null 2>&1 || true
done
# No force-stop (-S): it would kill the VPN process too.
adb shell am start -n "$pkg/casa.nerds.homie.ui.MainActivity" >/dev/null
sleep 3
shot home
key DPAD_RIGHT
key DPAD_UP
key DPAD_CENTER
shot picker
key BACK
key DPAD_DOWN
key DPAD_CENTER
shot recent
key DPAD_CENTER
shot query
key BACK
key BACK
echo "Saved to $out"
