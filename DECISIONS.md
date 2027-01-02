# Decisions referred to in the code

Comments in this app cite decisions as `D-0xx`. The full log lives in Chapar's server repository, which is
not public; this file lists, in one or two lines each, every decision the app's code refers to.

| Code | Decision |
|---|---|
| D-021 | The app's interface was English only; replaced by D-057. |
| D-038 | Two modes: **Iran** (the default) and **Tor**; this app has only Iran since D-080. Older links named "Free" are Iran mode. |
| D-039 | The service is named Chapar; the package ID is `org.chapar.vpn`. The server names its links exactly `Chapar-Iran` and `Chapar-Tor`. |
| D-041 | Sign-in only with a verified `@gmail.com` Google account. The server checks this from the verified token, uses the email address only for that check, and never stores it. |
| D-042 | Android app only. The user signs in and taps Connect; the app gets its connection settings from our API. No QR codes, share links, subscriptions, other clients, or importing from other apps. |
| D-043 | Every Connect gets a new connection key; the server cancels the previous one at the same moment. One device per account at a time. When the API cannot be reached at all, the app retries with its last key. |
| D-046 | In Iran mode, traffic leaves through a server in Iran, so sites see an Iranian address (every site since D-061 of the main project; before that only Iranian destinations). The app has no part in this; it is server routing. |
| D-047 | Fixes after a review: links from Connect are checked before import, the local SOCKS port is random and password-protected, the routing preset sends everything through the VPN, no backup and no cleartext, Connect cannot get stuck, the "Block leaks" hint, and "Apps that skip the VPN". |
| D-056 | Settings → "Send a message": a problem, an idea, or anything else, sent to the admin with the account's nickname and, only if the user chooses, the connection report. The server keeps messages 30 days and deletes them with the account; at most 5 a day. |
| D-057 | The app is in English and Persian; Settings → Language chooses. It followed the phone's language at first; since D-080 it starts in English. |
| D-068 | After a start, a mode switch, or a network change, the app checks that the internet answers through the VPN (a small Google test page; the country is asked since D-080), reloads the core once if not, and then says so. UDP (name lookups) shares one connection to the server; TCP keeps Vision without mux. |
| D-080 | No Tor mode in this app: the Tor link from the server is checked and left out. While connected, a card welcomes the user to the city of the exit and shows the country websites see (asked from Cloudflare's trace page through the VPN; only the country is read, never stored or reported), the speed, and the bytes of this connection. Glass look. The app starts in English; Settings → Language still offers Persian and the phone's language. |
| D-086 | The app asks the website's `/version.json` for the newest version, when it is opened (at most once an hour) and once a day in the background. A newer one gives one notification and a card; the button opens our own download address in the browser, and the user installs it. The request carries nothing about the user. |
| D-089 | The app says when our server is the problem. `GET /api/v1/status` answers one word, the same for everyone and without an account: `ok`, `maintenance` or `trouble`. When the server does not answer at all, the app tells "our server does not answer" and "this phone has no internet" apart with Android's own check. It asks only while it is on the screen: when it opens, at every Connect, and once a minute (every 20 seconds while something is wrong). A working VPN is never called broken. |
| D-092 | When Iran is cut off from the rest of the internet, the VPN still works for Iranian sites. If Google's test page does not answer within 5 seconds, the app also asks a second one and a small public page of an Iranian shop (Digikala), through the VPN. Only the Iranian one answers: the title stays "Connected" and a notice says that access to foreign websites from Iran is cut off and to disconnect for other sites; nothing is reloaded. Asked again at each Connect, when the app comes back to the screen, and with "Try again". Our own website (only that name, only HTTPS) opens without the VPN, so that the app reaches our server when the link to Iran is down. |
| D-093 | Tor is gone from the servers too: `Chapar-Iran` is the only link they send. The app still accepts and leaves out an old `Chapar-Tor` link. |

## Files named in comments that are not in this repository

Some comments name `SECURITY.md`, `ARCHITECTURE`, `backend/chapar/…`, or `server/main/…`. These are in the
server repository. What they say about the app's side is in [README.md](README.md): what the app sends, to
whom, and what it keeps on the phone.
