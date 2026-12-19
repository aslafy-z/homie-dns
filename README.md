<div align="center">

<img src="docs/icon.png" width="128" alt="Homie DNS icon">

# Homie DNS

**Pick the DNS server your Android TV uses, from the sofa, with the remote.**

[![CI](https://github.com/aslafy-z/homie-dns/actions/workflows/ci.yml/badge.svg)](https://github.com/aslafy-z/homie-dns/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/aslafy-z/homie-dns?include_prereleases&sort=semver)](https://github.com/aslafy-z/homie-dns/releases)
[![License](https://img.shields.io/github/license/aslafy-z/homie-dns)](LICENSE)
![Android 8+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Android TV](https://img.shields.io/badge/Android%20TV-ready-0F766E)

</div>

Homie DNS sends every DNS lookup of your TV (or phone) to the server you choose: the one your router hands out, a public resolver, or your own. Arrows, OK and Back are all it needs, the text reads from 3 m, and it keeps about 7 MB of memory on a 2 GB TV.

<table>
  <tr>
    <td><img src="docs/screenshots/home.png" alt="Home: on, where lookups go, DNS servers offered by the network"></td>
    <td><img src="docs/screenshots/picker.png" alt="DNS server picker: router, public resolvers, your own"></td>
  </tr>
  <tr>
    <td align="center">Home: on or off, where lookups go, what the network offers</td>
    <td align="center">DNS server: router, public resolvers or your own</td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/recent.png" alt="Recent queries"></td>
    <td><img src="docs/screenshots/query.png" alt="One query with its answer records"></td>
  </tr>
  <tr>
    <td align="center">Recent queries, in memory only</td>
    <td align="center">Every record of an answer</td>
  </tr>
</table>

## Why

Many routers hand out a good IPv4 DNS server by DHCP (a Pi-hole, a home lab resolver that knows your local names), while the same network also advertises IPv6 DNS servers through router advertisements. Android uses both, so some lookups skip your resolver: local names fail and filtering leaks. Android TV has no setting to pick a DNS server, and Private DNS takes only a DNS-over-TLS hostname.

Homie DNS fixes that with one choice: **Router, IPv4 only** uses the DHCP server and ignores the IPv6 ones. The home screen shows every DNS server the network offers and which ones are in use.

## Features

- **On and off** with one button; it comes back on by itself after a reboot or an update.
- **DNS server**:
  - Router, IPv4 only (DHCP), or Router, all servers, read live from the network.
  - Cloudflare, Quad9, AdGuard, each over standard DNS, DNS-over-TLS or DNS-over-HTTPS.
  - Your own: an IPv4 address typed with the arrows or the remote's digit keys, or with the keyboard: an IPv6 address, a DNS-over-TLS hostname, a DNS-over-HTTPS URL.
- **One DNS per network** (under Advanced): each network you save keeps its own choice (home goes to your home lab, elsewhere stays as the network sets it). Networks are recognized by Wi-Fi name when you allow it, otherwise by their router's address; wired networks as Ethernet. Every other network uses the common choice; pick "As the network sets it" there to leave them alone.
- **Recent queries**: the last 100 lookups, their answer records, time and latency; kept in memory only, never on disk, and cleared with one button.
- **Phones and tablets too**: the same app works by touch, in one column on a narrow screen.
- No blocklists: filtering, if you want it, is the DNS server's job.

## How it works

Homie DNS is a VPN that carries DNS only. It tells Android to use a virtual DNS server (`10.111.222.1` and `fd00:c0c4:d25::1`) and routes only those two addresses into the tunnel, so the rest of the TV's traffic never touches it. Each query read from the tunnel is sent to the chosen server from a socket bound to the physical network (Wi-Fi or Ethernet), and the answer is written back. A query that fails gets a quick SERVFAIL, so apps do not hang.

The VPN runs in its own process with no UI code in use; the screen is a separate process that Android reclaims once you leave it.

| What | Value |
|---|---|
| Plain DNS | UDP to port 53, TCP when the answer is truncated, servers tried in order |
| DNS-over-TLS | RFC 7858, port 853, certificate checked against the hostname, connections reused |
| DNS-over-HTTPS | RFC 8484, POST `application/dns-message` |
| Android | 8.0 (API 26) or later; checked on Android TV 12 (API 31) |

## Memory

The VPN runs in its own small process; the screen's process exits as soon as you leave it, so only the VPN stays in memory. Measured on the Android TV 12 emulator (x86, 2 GB), release builds, after the same lookups, app in the background:

| App | Memory (PSS) |
|---|---|
| Homie DNS, VPN process | 7 MB |
| personalDNSfilter 1.50.61 (filter engine and UI in one process) | 34 MB |

A full DNS filter engine (blocklists, cache, its own UI kept in memory) is not needed when the DNS server does the filtering, so Homie DNS keeps only a forwarder: the decision behind writing it rather than reusing personalDNSfilter's engine.

## Install

Download the APK from the [latest release](https://github.com/aslafy-z/homie-dns/releases/latest) and install it with `adb install homie-dns-X.Y.Z.apk`, or with a file manager on the TV. It installs beside personalDNSfilter (package `casa.nerds.homie`), but Android runs one VPN at a time: turn the other one off first.

The first time you turn it on, Android asks to allow the VPN connection: press OK.

## Build

Requirements: JDK 17 or later (CI uses 25), the Android SDK with platform 37.2.

```sh
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is `app/build/outputs/apk/debug/app-debug.apk`, package `casa.nerds.homie.debug`, so it installs beside a release build. With [mise](https://mise.jdx.dev): `mise run test`, `mise run build`, `mise run install`.

To check on an emulator: `dev/tv-avd.sh` creates an Android TV 12 emulator (1080p, 2 GB), and `dev/screenshots.sh` retakes the README pictures with D-pad key events.

## Releases

CI (`.github/workflows/ci.yml`) runs the unit tests and builds the debug and release APKs on every pull request and push to `main`; the debug APK is kept as an artifact for 14 days.

A tag `vX.Y.Z` runs `.github/workflows/release.yml`: tests, then the release APK signed with your key, attached to a GitHub release with its SHA-256 and the signing certificate's fingerprint. The versionCode is `X*10000 + Y*100 + Z`.

The release job needs four repository secrets (Settings, Secrets and variables, Actions):

| Secret | Value |
|---|---|
| `HOMIE_KEYSTORE_BASE64` | the keystore, base64 on one line: `base64 -w0 release.jks` |
| `HOMIE_KEYSTORE_PASSWORD` | the keystore password |
| `HOMIE_KEY_ALIAS` | the key alias, e.g. `homie` |
| `HOMIE_KEY_PASSWORD` | the key password (the same as the keystore's for a PKCS12 keystore) |

To make a key once, and keep it safe outside the repository (losing it means users must uninstall to update):

```sh
keytool -genkeypair -keystore release.jks -storetype PKCS12 -alias homie \
  -keyalg EC -groupname secp256r1 -validity 10000 -dname "CN=Homie DNS"
gh secret set HOMIE_KEYSTORE_BASE64 --body "$(base64 -w0 release.jks)"
gh secret set HOMIE_KEYSTORE_PASSWORD
gh secret set HOMIE_KEY_ALIAS --body homie
gh secret set HOMIE_KEY_PASSWORD
```

Without the secrets the release job stops before building, rather than publishing an APK signed with a throwaway key. Dependencies are kept current by Renovate (`renovate.json`).

## Permissions

| Permission | Why |
|---|---|
| VPN (asked by Android once) | to carry the device's DNS lookups; nothing else is routed into the tunnel |
| Location (optional) | Android shows Wi-Fi names only to apps allowed to use the location; Homie DNS reads the name to tell networks apart and nothing else. Without it, networks are recognized by their router's address. |
| Run at startup, foreground service | to come back on after a reboot or an update |

## Limits

- DNS over TCP from apps to the virtual server is not answered; the system resolver uses UDP and only falls back to TCP for truncated answers, which the forwarder avoids by fetching the full answer itself.
- With the system's Private DNS set to automatic, Android also tries DNS-over-TLS to the virtual server, fails, and keeps using plain DNS through the tunnel. Lookups are unaffected.
- One VPN at a time: Homie DNS cannot run beside a traffic VPN app.

## Artwork

[Android icons, TV banners, editable sources and concept boards](docs/brand/README.md)

## Credits

Written as a TV-first replacement for [personalDNSfilter](https://github.com/IngoZenz/personaldnsfilter) (GPL-2.0), whose DNS-only VPN approach it follows. No code was taken from it.

## License

[Apache License 2.0](LICENSE).
