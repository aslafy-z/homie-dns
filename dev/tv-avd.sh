#!/bin/sh
# Creates the Android TV emulator used for checks and screenshots: Android 12 (API 31, as on
# the Philips TVs this app was written for), 1080p at 320 dpi (960 x 540 dp), 2 GB of RAM.
set -eu
image="system-images;android-31;android-tv;x86"
yes | sdkmanager --install "$image" >/dev/null
echo no | avdmanager create avd -n tv-homie -k "$image" -d tv_1080p --force
echo "Start it with: emulator -avd tv-homie"
