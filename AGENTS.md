# Agent notes

Homie DNS: an Android TV app that sends the TV's DNS lookups to a server the user picks, through
a local VPN that carries DNS only. Kotlin, Compose for TV (`androidx.tv:tv-material`), no other
runtime dependency.

## Build and check

- `./gradlew testDebugUnitTest assembleDebug` is the local gate; CI also runs `assembleRelease` (R8).
- Gate on the Gradle exit code, never on filtered output.
- Logic lives in plain Kotlin under `dns/`, `config/` and `slot/` and is tested on the JVM; keep
  Android types out of those packages (`dns/Net.kt` is the seam for sockets bound to a network).
- UI changes: check on the TV emulator (`dev/tv-avd.sh`) with D-pad key events only
  (`adb shell input keyevent DPAD_*`). Every screen must be usable with arrows, OK and Back.

## Architecture rules

- The VPN service runs in the `:vpn` process. The screen talks to it through a `Messenger`
  (`vpn/Status.kt` is the wire format) and through the config file (`config/ConfigStore.kt`).
  Never share in-memory state between the two processes.
- Only the virtual DNS addresses are routed into the tunnel. Do not add a default route: the
  app is not a traffic VPN, and the forwarder only speaks UDP port 53.
- Never take the VPN from another app on its own: `VpnService.prepare()` does that, silently,
  once the user consented to HomieDNS. Check `net/Vpns.kt` first; while another app's VPN is up
  the service waits (`State.PAUSED`) and resumes when it is gone. Only the user's press of
  "Use HomieDNS instead" takes it.
- Upstream sockets are bound to the physical network (`net/AndroidNet.kt`) and the app is
  excluded from its own VPN, so a query can never loop back into the tunnel.
- Nothing about a query is written to disk: no name, no time, no answer. The recent list and
  the counts of the session are in memory in the VPN process. The one file about queries is
  `files/stats.txt` (`dns/Totals.kt`), written by the VPN process and read by the screen when
  it opens: the all-time totals, two numbers (queries, failures) and nothing else.

## Conventions

- Conventional commits with a scope, English only.
- Text on screen: sized for 3 m (body 18 sp or more), no hidden gestures, one focused element
  that is obvious at a glance.
