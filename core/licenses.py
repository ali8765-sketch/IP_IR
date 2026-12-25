#!/usr/bin/env python3
"""Writes V2rayNG/app/src/main/assets/licenses.html: the licences of everything native in the APK.

The Java and Kotlin libraries have their own page (open_source_licenses.html, from the Gradle licence plugin).
Usage: core/licenses.py MODULES
MODULES is the list that build-core.sh writes (modules.txt): "path|version|folder" per line,
with the folder of the licence files next to the list.
"""

import html
import sys
from pathlib import Path

APP = Path(__file__).resolve().parent.parent
OUT = APP / "V2rayNG/app/src/main/assets/licenses.html"
NAMES = ("LICENSE*", "LICENCE*", "License*", "COPYING*", "NOTICE*")
HEV = APP / "hev-socks5-tunnel"


def texts(folder):
    files = sorted({f for name in NAMES for f in Path(folder).glob(name) if f.is_file()})
    return "\n\n".join(f.read_text(encoding="utf-8", errors="replace").strip() for f in files)


def main():
    parts = [
        ("Chapar and v2rayNG (GPL-3.0)", (APP / "LICENSE").read_text(encoding="utf-8")),
        ("AndroidLibXrayLite (LGPL-3.0)", (APP / "AndroidLibXrayLite/LICENSE").read_text(encoding="utf-8")),
        ("hev-socks5-tunnel", texts(HEV)), ("hev-socks5-core", texts(HEV / "src/core")),
        ("hev-task-system", texts(HEV / "third-part/hev-task-system")), ("lwIP", texts(HEV / "third-part/lwip")),
        ("libyaml", texts(HEV / "third-part/yaml")),
    ]
    modules = Path(sys.argv[1])
    for line in sorted(set(modules.read_text().split("\n")) - {""}):
        path, version, folder = line.split("|")
        parts.append((f"{path} {version}", texts(modules.parent / folder)))
        if path == "golang.org/x/crypto":  # a module of its own in the same repository, under the same licence
            parts.append(("golang.org/x/crypto/x509roots/fallback", texts(modules.parent / folder)))
    missing = [name for name, text in parts if not text]
    if missing:
        sys.exit("no licence text: " + ", ".join(missing))
    groups = {}  # one copy of a text that several libraries share
    for name, text in parts:
        groups.setdefault(text, []).append(name)
    body = "".join(f"<h2>{'<br>'.join(map(html.escape, names))}</h2><pre>{html.escape(text)}</pre>\n" for text, names in groups.items())
    OUT.write_text(
        '<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width">'
        "<title>Licences</title><style>body{font-family:sans-serif;margin:16px;color:#1d1a3d;background:#fff}h2{font-size:1rem;margin:2em 0 .5em}"
        "pre{white-space:pre-wrap;overflow-wrap:anywhere;font-size:.75rem}a{color:#3f36a3}"
        "@media(prefers-color-scheme:dark){body{color:#f2f0fc;background:#14122b}a{color:#ffc76b}}</style></head><body>\n"
        "<p>Chapar is free software under the GPL-3.0, without any warranty. It is a changed version of v2rayNG. The complete source code, "
        "also of the parts below, and how to build it: https://github.com/ali8765-sketch/IP_IR</p>\n"
        '<p><a href="open_source_licenses.html">Licences of the Android libraries</a></p>\n' + body + "</body></html>\n", encoding="utf-8")
    print(f"{len(parts)} components, {len(groups)} different texts, {OUT.stat().st_size // 1024} KB")


if __name__ == "__main__":
    main()
