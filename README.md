<h1 align="center">
  <img src="docs/readme/hero.png" width="100%" alt="HomieDNS">
</h1>

<p align="center">
  <b>Pick the DNS server your Android TV uses, from the sofa, with the remote.</b>
</p>

<p align="center">
  <a href="https://github.com/aslafy-z/homie-dns/actions/workflows/release.yml"><img src="https://github.com/aslafy-z/homie-dns/actions/workflows/release.yml/badge.svg" alt="Build"></a>
  <a href="https://github.com/aslafy-z/homie-dns/releases"><img src="https://img.shields.io/github/v/release/aslafy-z/homie-dns?include_prereleases&amp;sort=semver" alt="Release"></a>
  <a href="LICENSE"><img src="https://img.shields.io/github/license/aslafy-z/homie-dns" alt="License"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&amp;logoColor=white" alt="Android 8+">
  <img src="https://img.shields.io/badge/Android%20TV-ready-0F766E" alt="Android TV">
</p>

<p align="center">
  <a href="#screens">Screens</a> ·
  <a href="#why">Why</a> ·
  <a href="#features">Features</a> ·
  <a href="#install">Install</a> ·
  <a href="#how-it-works">How it works</a> ·
  <a href="#build">Build</a>
</p>

HomieDNS sends the system's DNS lookups of your TV (or phone) to the server you choose: the one your router hands out, a public resolver, or your own. Arrows, OK and Back are all it needs, the text reads from 3 m, and it keeps about 7 MB of memory on a 2 GB TV.

## Screens

<p align="center">
  <img src="docs/readme/screen-home.png" width="49%" alt="Home: on or off with one switch, where the system's DNS goes, and the way to the DNS server, the recent queries and the advanced settings">
  <img src="docs/readme/screen-picker.png" width="49%" alt="DNS server: the router's, a public resolver or your own">
</p>
<p align="center">
  <img src="docs/readme/screen-protocol.png" width="49%" alt="Protocol of a public resolver: standard DNS, DNS-over-TLS or DNS-over-HTTPS">
  <img src="docs/readme/screen-ip.png" width="49%" alt="Your own address, typed with the arrows or the remote's digit keys">
</p>
<p align="center">
  <img src="docs/readme/screen-recent.png" width="49%" alt="Recent queries: all-time, session and since-Clear counts beside the last 100 lookups; one row is open on its four answer records">
  <img src="docs/readme/screen-advanced.png" width="49%" alt="Advanced: a DNS per network, and the DNS servers the network offers">
</p>

<p align="center">
  <sub>Home · DNS server · Protocol · Your own address · Recent queries, one row open on its answer records · Advanced</sub>
</p>

## Why

Many routers hand out a good IPv4 DNS server by DHCP (a Pi-hole, a home lab resolver that knows your local names), while the same network also advertises IPv6 DNS servers through router advertisements. Android uses both, so some lookups skip your resolver: local names fail and filtering leaks. Android TV has no setting to pick a DNS server, and Private DNS takes only a DNS-over-TLS hostname.

<p align="center">
  <img src="docs/readme/why.png" width="100%" alt="Without HomieDNS, the TV sends lookups both to the IPv4 DNS server from DHCP and to the IPv6 DNS servers from router advertisements. With Router, IPv4 only, every lookup goes to the IPv4 DNS server from DHCP and the IPv6 ones are ignored.">
</p>

HomieDNS fixes that with one choice: **Router, IPv4 only** uses the DHCP server and ignores the IPv6 ones. The Advanced screen shows every DNS server the network offers and which ones are in use.

## Features

- **On and off** with one switch; it comes back on by itself after a reboot or an update. The home screen says where the system's DNS goes, and says so plainly when it does not: no network, no usable DNS server, Android taking the VPN away or blocking it.
- **Steps aside for another VPN**: Android runs one VPN at a time. While another app's VPN is on (Tailscale, a work VPN), HomieDNS never cuts it: it reads Off, says which app holds the VPN when it can tell (Tailscale), and turns back on by itself once that VPN is off. **Use HomieDNS instead**, under the warning, takes the VPN over on purpose.
- **DNS server**:
  - Router, IPv4 only (DHCP), or as the network sets it (every server it offers), read live from the network.
  - Cloudflare, Quad9, AdGuard, each over standard DNS, DNS-over-TLS or DNS-over-HTTPS.
  - Your own: an IPv4 address typed with the arrows or the remote's digit keys, or with the keyboard: an IPv6 address, a DNS-over-TLS hostname, a DNS-over-HTTPS URL.
- **One DNS per network** (under Advanced): each network you save keeps its own choice (home goes to your home lab, elsewhere stays as the network sets it). Networks are recognized by Wi-Fi name when you allow it, otherwise by their router's address; wired networks as Ethernet. A network can be added before you are on it, by its Wi-Fi name or its router's address. Every other network uses the common choice; pick "As the network sets it" there to leave them alone.
- **Recent queries**: the last 100 lookups, their time and latency; a row opens on its answer records. The list is kept in memory only, never on disk, and cleared with one button. Beside it, three counts of queries and failures: since the app was installed, since HomieDNS was turned on, and since the last Clear. Only the first one is saved, as two numbers in the app's private storage: no name, no time, no answer.
- **Updates itself** from this repository's releases: checked when you open it and once a day, downloaded on Wi-Fi or Ethernet, checked against its SHA-256, and installed without a prompt on Android 12 or later once it has installed itself once. Can be turned off under Advanced.
- **Phones and tablets too**: the same app works by touch, in one column on a narrow screen.
- No blocklists: filtering, if you want it, is the DNS server's job.

## Install

Download the APK of the [latest release](https://github.com/aslafy-z/homie-dns/releases/latest) (package `casa.nerds.homie`), or [`homie-dns-edge.apk`](https://github.com/aslafy-z/homie-dns/releases/download/edge/homie-dns-edge.apk), built from every change to `main` (HomieDNS Edge, package `casa.nerds.homie.edge`, installed next to the stable app). Install it with `adb install`, or with a file manager on the TV. Android runs one VPN at a time: while another VPN is on, HomieDNS waits for it to be off.

After that the app keeps itself up to date from the channel it came from (edge or tagged releases). The first update asks to allow installs from HomieDNS and to confirm; from then on, on Android 12 or later, updates install without a prompt.

The first time you turn it on, a short setup walks through what Android must allow, one step per page and only the steps your device needs: the VPN connection (press OK when Android asks), access to the local network on Android 17 or later, no battery restriction, unrestricted data when Data Saver is on and, optionally, the Wi-Fi name. Every step but the VPN one has a Skip and none of them keeps the VPN from turning on. **Advanced**, then **Android permissions**, opens the setup again.

If Android still refuses the connections lookups are forwarded from (they fail at once with `EPERM`), the home screen says so in amber, with a button to the setting that lifts the restriction.

## How it works

<p align="center">
  <img src="docs/readme/how-it-works.png" width="100%" alt="Apps send their DNS lookups to a virtual DNS server, 10.111.222.1 and fd00:c0c4:d25::1. HomieDNS, a VPN that carries DNS only, forwards them from its own small process over Wi-Fi or Ethernet to the DNS server you chose, on port 53, DNS-over-TLS or DNS-over-HTTPS. The rest of the traffic never enters the tunnel.">
</p>

HomieDNS is a VPN that carries DNS only. It tells Android to use a virtual DNS server (`10.111.222.1` and `fd00:c0c4:d25::1`) and routes only those two addresses into the tunnel, so the rest of the TV's traffic never touches it. Each query read from the tunnel is sent to the chosen server from a socket bound to the physical network (Wi-Fi or Ethernet), and the answer is written back. A query that fails gets a quick SERVFAIL, so apps do not hang.

The VPN runs in its own process with no UI code in use; the screen is a separate process that Android reclaims once you leave it.

| What | Value |
|---|---|
| Plain DNS | UDP to port 53, TCP when the answer is truncated, servers tried in order |
| DNS-over-TLS | RFC 7858, port 853, certificate checked against the hostname, connections reused |
| DNS-over-HTTPS | RFC 8484, POST `application/dns-message` |
| Android | 8.0 (API 26) or later; checked on Android TV 12 (API 31) |

## Memory

<p align="center">
  <img src="docs/readme/memory.png" width="100%" alt="Two processes: the screen, which exits as soon as you leave it, and the VPN, a DNS forwarder of about 7 MB, the only one that stays.">
</p>

The VPN runs in its own small process. On a TV the screen's process exits as soon as you leave it, so only the VPN stays in memory; on a phone the app stays in Recents and Android reclaims the screen's memory when it needs to. Measured on the Android TV 12 emulator (x86, 2 GB) with a release build, after lookups and with the app in the background, the VPN process takes 7 MB (PSS). While another app's VPN is on, the same process stays, without a tunnel, to notice when that VPN is off.

## Permissions

| Permission | Why |
|---|---|
| VPN (asked by Android once) | to carry the device's DNS lookups; nothing else is routed into the tunnel |
| Location (optional) | Android shows Wi-Fi names only to apps allowed to use the location; HomieDNS reads the name to tell networks apart and nothing else. Without it, networks are recognized by their router's address. |
| Run at startup, foreground service | to come back on after a reboot or an update |
| Nearby devices: local network (Android 17 and later) | to reach a DNS server on your own network, such as your router or a home lab resolver; Android refuses those connections otherwise. Asked in the setup when the chosen DNS server is on the local network. |
| No battery restriction (optional) | so Android does not stop the VPN or cut its network access while it runs in the background. Asked in the setup, on devices that have the setting (most TVs do not). |
| Unrestricted data (optional) | the same, while Data Saver is on. The setup opens that setting only then. |
| Install apps | to install its own updates; it only ever installs APKs from this repository's releases that match their published SHA-256 |

## Limits

- DNS over TCP from apps to the virtual server is not answered; the system resolver uses UDP and only falls back to TCP for truncated answers, which the forwarder avoids by fetching the full answer itself.
- With the system's Private DNS set to automatic, Android also tries DNS-over-TLS to the virtual server, fails, and keeps using plain DNS through the tunnel. Lookups are unaffected.
- One VPN at a time: HomieDNS cannot run beside a traffic VPN app. It waits while one is on, and resumes within a few seconds once it is off (within 30 s for a VPN that leaves HomieDNS out of its routes). After a reboot it starts 10 s late, so a VPN app that connects at boot comes first; one that takes longer to connect can still lose the VPN to HomieDNS.
- Android does not tell which app another VPN belongs to. HomieDNS names Tailscale (installed, and the VPN has an address in Tailscale's `fd7a:115c:a1e0::/48`) and says "Another app" otherwise.- An app that resolves names itself, over its own DNS-over-HTTPS, does not ask the system's DNS: its lookups do not go through HomieDNS.

## Build

Requirements: JDK 17 or later (CI uses 25), the Android SDK with platform 37.2.

```sh
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is `app/build/outputs/apk/debug/app-debug.apk`: HomieDNS Dev, package `casa.nerds.homie.dev`, installed next to the stable and edge apps (pull request builds are this one). With [mise](https://mise.jdx.dev): `mise run test`, `mise run build`, `mise run install`.

To check on an emulator: `dev/tv-avd.sh` creates an Android TV 12 emulator (1080p, 2 GB), `dev/screenshots.sh` retakes the README screenshots with D-pad key events, and `node dev/readme-art.mjs` frames them and redraws the other README pictures.

## Releases

Two channels, both built by `.github/workflows/release.yml`:

- **edge**: every push to `main` replaces the `edge` prerelease. Its APK is a separate app, HomieDNS Edge (`casa.nerds.homie.edge`), so it installs next to the stable one; `-Phomie.channel=edge` builds it.
- **stable**: a tag `vX.Y.Z` creates the release of that tag, which becomes the latest release.

Each release carries the APK, `version.json` (versionCode, versionName, channel, APK name, SHA-256, size, signer) and `SHA256SUMS`. The versionCode is 100 plus the workflow's run number for both channels, so a later build always installs over an earlier one. The app follows the channel of the build it runs; a local build (versionName `dev`) follows none.

CI (`.github/workflows/ci.yml`) runs the unit tests and builds both APKs on every pull request and keeps them as artifacts for 14 days.

Builds are signed with the repository's debug key (`dev/debug.keystore`, password `android`), so every build installs over the last one. To sign with your own key instead, set four repository secrets (Settings, Secrets and variables, Actions). Changing the key changes the signature: installed builds then need one uninstall before they can update again.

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

Dependencies are kept current by Renovate (`renovate.json`).

## Artwork

[Android icons, TV banners, README pictures and editable sources](docs/brand/README.md)

## License

[Apache License 2.0](LICENSE).
