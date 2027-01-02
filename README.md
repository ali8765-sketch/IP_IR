# Chapar for Android

**Download:** [chapar.deepimpact.tech](https://chapar.deepimpact.tech/download), or the
[latest release](https://github.com/ali8765-sketch/IP_IR/releases/latest) here on GitHub.

Chapar is an Android app only. One phone can be connected at a time with an account; a second phone disconnects the first.

## In short

Chapar is a free, open-source VPN app for Iranians who live outside Iran. Your traffic is encrypted between your phone
and our server, also on public Wi-Fi, and we keep no record of the sites you open. There are no ads. It has one server
location, **Iran**, so websites see an Iranian IP address. It is not
meant for use inside Iran, and some sites or payment gateways may not accept our server's address.

**Rules:** do not use Chapar for hacking, attacks, spam or anything illegal. Accounts that break this rule are
blocked permanently. See the [terms](https://chapar.deepimpact.tech/terms) and the
[privacy policy](https://chapar.deepimpact.tech/privacy).

### Early test phase

Chapar is in its **first launch phase**: places are limited for now (sign-up closes for a while when the service is full)
and will grow in later phases. It is **not meant for heavy, continuous downloads** (films, torrents, large
files). We set no speed or data limit for now, but
the real speed depends on the international internet in Iran.

This repository is the complete source code of the Android app, published so that anyone can check what the
app does, build it themselves, and compare it with the APK we publish.

The app is a fork of [v2rayNG](https://github.com/2dust/v2rayNG) 2.3.11 by 2dust and its contributors, and is
licensed under the **GPL-3.0**, like v2rayNG (see [LICENSE](LICENSE)). The servers are run by us and their code
is not part of this repository.

An outside code audit and what we changed after it: [AUDIT-FIXES.md](AUDIT-FIXES.md).

<div dir="rtl" lang="fa">

## چاپار برای اندروید

برنامه‌ی وی‌پی‌ان رایگان و متن‌باز برای ایرانیان خارج از کشور. ترافیک شما بین گوشی و سرور ما رمزگذاری می‌شود، حتی در وای‌فای عمومی، و سایت‌هایی که باز می‌کنید ثبت نمی‌شوند. تبلیغ هم ندارد.

- **ایران:** ترافیک وب از سرور ما در ایران خارج می‌شود و هر سایتی یک آدرس ایرانی می‌بیند. سایت‌هایی که در ایران فیلتر هستند باز نمی‌شوند و شبکه‌ی ایران می‌تواند ببیند چه سایت‌هایی را باز می‌کنید.
- بعد از اتصال، شهر سرور، کشوری که سایت‌ها می‌بینند، و سرعت دانلود و آپلود را می‌بینید.
- برنامه به انگلیسی باز می‌شود؛ فارسی در تنظیمات، بخش Language است.
- چاپار برای استفاده در داخل ایران ساخته نشده است.

[دانلود و راهنمای فارسی](https://chapar.deepimpact.tech/fa/download) · [حریم خصوصی](https://chapar.deepimpact.tech/fa/privacy) · [شرایط استفاده](https://chapar.deepimpact.tech/fa/terms)

</div>

## What the app does

- You sign in with a Google account (a verified `@gmail.com` address) and choose a nickname.
- After connecting, it shows the city of our server, the country websites see, and your download and upload.
- It opens in English; Persian is in Settings, Language.
- After connecting, it checks that the internet really answers through the VPN. If it does not, the app reconnects
  once by itself and then tells you. The VPN stays on meanwhile, so nothing leaves outside it. If only Iranian websites
  answer, because Iran is cut off from the rest of the internet, it says so and stays connected.
- All your web traffic leaves through our server in Iran, so every website sees an Iranian address. Sites that are
  blocked in Iran, such as YouTube, Instagram, and Telegram, do not open, and Iran's network can see which sites
  you visit (not what you do on them).
- Versions before 0.1.7 also had a Tor mode. This app no longer has one.
- You can pick apps that should skip the VPN. Our own website (only that name, over HTTPS) opens without the VPN, so that
  the app reaches our server when the connection to Iran is down (`ChaparRouting.kt`).

## What the app sends, and to whom

The app talks to these places. You can check each one in the code under
`V2rayNG/app/src/main/java/com/v2ray/ang/ui/chapar/`:

| To | What | Where in the code |
|---|---|---|
| Google | Google sign-in on your phone (Android Credential Manager). | `ChaparActivity.kt` |
| Our API (HTTPS only) | `POST /api/v1/auth/google`: the sign-in token from Google and your nickname. The server checks the token, uses the email address once to check it is a verified Gmail address, and stores a hash of your Google account ID, your nickname, and what the [privacy policy](https://chapar.deepimpact.tech/privacy) lists (usage of the month, connection keys, sessions, messages you send). `GET /api/v1/me`: your account status and usage. `POST /api/v1/connect`: a fresh connection key every time you connect. `POST /api/v1/feedback`: only when you send a message from Settings, its text, its kind (problem, idea, other), and, only if you tick the box, the connection report. `POST /api/v1/logout` and `DELETE /api/v1/me`: sign out and delete your account. `GET /api/v1/status`: one word, whether the service works or is under repair; asked while the app is on your screen, without your account or anything about you. | `ChaparApi.kt`, `ChaparRepository.kt` |
| Our VPN server | Your traffic, encrypted (VLESS + REALITY, TLS 1.3). | the Xray core |
| Google, **through the VPN** | The connection check: an empty test page (`generate_204`) after you connect or change networks, and when you come back to the app after more than five minutes. Google sees the VPN's exit address, not yours. | `TunnelCheck.kt`, `CoreServiceManager.kt` |
| Digikala (an Iranian shop), **through the VPN** | Only when Google's page does not answer: its public `robots.txt`, to see whether Iranian websites still open. It sees the VPN's exit address, not yours. | `TunnelMeasure.kt` |
| Cloudflare, **through the VPN** | After a passed check: its trace page (`/cdn-cgi/trace`), to show you which country websites see. Cloudflare sees the VPN's exit address, not yours. The app reads only the country and does not store it. | `ChaparExit.kt` |
| Chapar's website | When you open the app (at most once an hour) and once a day: `/version.json`, the number of the newest version. Nothing about you or your account is sent. | `ChaparUpdate.kt`, `ChaparUpdateWorker.kt` |

Name lookups (DNS), so you know who sees them:

- To reach our API and our VPN server, the phone looks up their name with your network's normal DNS, outside
  the VPN, each time you sign in or connect (`HttpUtil.kt`, `CoreConfigManager.kt`). Your network sees that
  you look up that name.
- While connected, your apps' lookups (sent to `1.1.1.1` on the VPN interface) go **through the VPN** to our
  server, over one shared connection (`ChaparMux.kt`). Our server asks Cloudflare or Google over DNS
  over HTTPS; they see our server's address, not yours.

The app accepts connection settings only from our own API, only for our own server, and only with REALITY
and the exact settings our server sends; anything that would turn off encryption or certificate checks, or
send traffic to another host, is refused (`ChaparLinks.kt`, tested in `ChaparLinksTest.kt`). It does not
accept links, QR codes, or subscriptions from anywhere else. The server names its link
`Chapar-Iran`; an old `Chapar-Tor` link is checked and left out (`ChaparLinks.kt`).

It does **not** contain analytics, ads, trackers, or crash reporting, and it turns the core's connection log
off (`CoreConfigManager.kt`). The "Report a problem" screen shows fixed texts on your phone
(`ChaparDiagnostics.kt`), under a header with the app and Android version, your nickname, and
whether you are connected; nothing is uploaded unless you copy it and send it yourself.

### Permissions

| Permission | Why |
|---|---|
| `INTERNET`, `ACCESS_NETWORK_STATE`, `CHANGE_NETWORK_STATE` | To connect, and to notice network changes. |
| `BIND_VPN_SERVICE` | To be a VPN (Android asks you once). |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS` | To keep the VPN running and show its notification. |
| `BIND_QUICK_SETTINGS_TILE` | The quick-settings tile to connect and disconnect. |
| `WAKE_LOCK` | Added by AndroidX WorkManager (part of v2rayNG); keeps the CPU awake while a background task runs. |
| `USE_BIOMETRIC`, `USE_FINGERPRINT` | Added by the AndroidX Biometric library (part of v2rayNG). Chapar never asks for a fingerprint or face. |
| `org.chapar.vpn.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | Added by AndroidX Core. It belongs to the app itself, so other apps cannot send to its internal receivers. |

Android grants all of these without asking, except the VPN and notification permissions. The app does not ask
for contacts, location, camera, microphone, storage, or phone permissions, and it does not start at boot.
`aapt2 dump badging <apk>` lists the permissions of any APK.

### What you cannot check here

What our servers do is described in the [privacy policy](https://chapar.deepimpact.tech/privacy) (no activity, DNS, or connection
logs; no IP addresses; no email addresses or real names stored). The server code is not public, so for that
part you rely on that policy.

## What we changed in v2rayNG

The first commit of this repository's own work sits directly on top of v2rayNG's `2.3.11` release
(tag `v2rayNG-2.3.11` here), so `git diff v2rayNG-2.3.11 main` shows every change. In short:

- New: the Chapar screens and logic in `ui/chapar/` (sign-in, connect, traffic, settings, apps that skip the VPN),
  their tests in `src/test/.../ui/chapar/`, `handler/ChaparRouting.kt` (tested against the shipped preset in
  `ChaparRoutingTest.kt`), `handler/ChaparMux.kt`, `handler/ChaparExit.kt`, `handler/SocksSession.kt`, `core/TunnelMeasure.kt`, `service/TunnelConfigFile.kt`, `strings_chapar.xml`, the icon, and the build settings
  in `chapar.local.properties.example`.
- Turned off for safety: importing links, QR codes, and URL schemes from other apps (those screens are no longer
  exported, and the camera permission is gone); starting at boot; exported broadcast receivers; cloud backup of
  app data (`backup_rules.xml`, `data_extraction_rules.xml`); cleartext traffic (`network_security_config.xml`).
- Deleted: upstream's scan, switch, and start shortcuts, its URL-scheme importer, the Tasker plugin, the boot
  receiver, and the F-Droid build flavor (sign-in needs Google Play services).
- Changed: the local SOCKS port is random and password-protected, and the core opens it before the tunnel
  connects to it; the core's access log is off; the core's config is never written to a file, and the
  tunnel's config file (which holds the local SOCKS password) is deleted five seconds after the tunnel
  starts; the connection test asks no third party for the address, only Cloudflare for the country, through the VPN;
  the interface stays up and holds the traffic while the core reloads; core starts, stops, and reloads run
  one at a time; the routing sends everything through the VPN except apps you choose.
- Removed upstream files that do not apply to Chapar: the v2rayNG privacy policy, store metadata, and CI
  workflows. Upstream's agent guide is kept as [AGENTS.md](AGENTS.md) with a Chapar section on top; the
  decision codes (`D-0xx`) in comments are explained in [DECISIONS.md](DECISIONS.md).

### Known limits

- The local SOCKS inbound checks the password for TCP only. Xray accepts UDP packets on that port from any app
  on the phone once the tunnel has opened its UDP session; those packets still leave through the VPN, and count
  as your data (`SocksSession.kt`).
- "Apps that skip the VPN" works per Android user ID: an app that shares its ID with a chosen app (rare, mostly
  system apps) skips the VPN too. The screen says so.

## Build it yourself

1. Clone with the native dependencies:
   `git clone --recursive <this repository>`
2. Build the two native parts: `libv2ray.aar` with `core/build-core.sh` (Docker; it uses `AndroidLibXrayLite` at the
   pinned commit, the Xray version that it names, and the newer libraries in `core/dependencies.txt`), then copy it
   into `V2rayNG/app/libs/`; and the tunnel with `./compile-hevtun.sh` (Android NDK). To use your own changed version of
   the LGPL library `AndroidLibXrayLite`, change it there and build again.
   The AAR also carries the routing data (`geoip.dat`, `geosite.dat`, `geoip-only-cn-private.dat`) of that project's
   release; the app has no copy of its own. Compare them with ours with
   `unzip -l <apk> 'assets/*.dat'` and `sha256sum`.
3. Copy `V2rayNG/chapar.local.properties.example` to `V2rayNG/chapar.local.properties` and fill in the API
   address and the Google client ID (the values are in our published APK; anyone can read them there). A
   release build stops with an error without them; debug builds and the tests run without them.
4. With JDK 17: `cd V2rayNG && ./gradlew :app:testPlaystoreDebugUnitTest :app:assemblePlaystoreRelease`.
   This gives unsigned APKs in `app/build/outputs/apk/playstore/release/`. Our releases are these files,
   aligned with `zipalign -P 16 4` and signed with `apksigner`.

## Check our APK

Each release has a tag with its code (this page keeps the two newest versions), the SHA-256 of the APK, and the SHA-256 of our signing
certificate (it stays the same for every release; `apksigner verify --print-certs <apk>` shows it). Your own
build of the same commit is unsigned, so compare contents rather than whole files: for example
[apksigcopier](https://github.com/obfusk/apksigcopier) `compare`, or `diffoscope` on the two APKs. Small
differences can come from different build tools.

## Reporting a security problem

Please open an issue without details and ask for a private contact, or use GitHub's private vulnerability
reporting for this repository.

## Credits

v2rayNG by 2dust and contributors (GPL-3.0); [Xray-core](https://github.com/XTLS/Xray-core) (MPL-2.0) through
[AndroidLibXrayLite](https://github.com/2dust/AndroidLibXrayLite) (LGPL-3.0);
[hev-socks5-tunnel](https://github.com/heiher/hev-socks5-tunnel) (MIT).
