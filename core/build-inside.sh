#!/bin/bash
# Runs in the container, called by build-core.sh.
set -euo pipefail
ndk=29.0.14206865 zip=android-ndk-r29-linux.zip sha1=87e2bb7e9be5d6a1c6cdf5ec40dd4e0c6d07c30b
gomobile=v0.0.0-20261011034528-197770444867 # the version upstream used for this release
echo "== tools"
apt-get update -qq && apt-get install -y -qq openjdk-17-jdk-headless unzip >/dev/null
if [ ! -e "/ndk/$ndk/source.properties" ]; then
  curl -fsSL -o "/ndk/$zip" "https://dl.google.com/android/repository/$zip"
  echo "$sha1  /ndk/$zip" | sha1sum -c -
  unzip -q "/ndk/$zip" -d /ndk/unpack && mv /ndk/unpack/* "/ndk/$ndk" && rm -r /ndk/unpack "/ndk/$zip"
fi
grep Pkg.Revision "/ndk/$ndk/source.properties"
# gomobile looks for an SDK platform only for android.jar.
sdk=/tmp/sdk; mkdir -p $sdk/ndk && ln -s "/ndk/$ndk" "$sdk/ndk/$ndk"
export ANDROID_HOME=$sdk ANDROID_NDK_HOME=/ndk/$ndk
if [ ! -e /ndk/platform-35/android.jar ]; then
  curl -fsSL -o /tmp/p.zip https://dl.google.com/android/repository/platform-35_r02.zip
  echo "0bb560a90a7a2cbd0dd8348224d518b638fe7949  /tmp/p.zip" | sha1sum -c -
  unzip -q /tmp/p.zip -d /tmp/p && mkdir -p /ndk/platform-35 && cp "$(find /tmp/p -name android.jar | head -1)" /ndk/platform-35/
fi
mkdir -p $sdk/platforms/android-35 && cp /ndk/platform-35/android.jar $sdk/platforms/android-35/
go install "golang.org/x/mobile/cmd/gomobile@$gomobile" "golang.org/x/mobile/cmd/gobind@$gomobile"
echo "== source"
cp -r /lib-src /tmp/lib && cd /tmp/lib && rm -rf .git
xray=$(go list -m -f '{{.Version}}' github.com/xtls/xray-core)
mapfile -t deps </core/dependencies.txt
go get "${deps[@]}" "golang.org/x/mobile@$gomobile"
go mod tidy
[ "$(go list -m -f '{{.Version}}' github.com/xtls/xray-core)" = "$xray" ] || { echo "the Xray version changed" >&2; exit 1; }
echo "== geo files of the upstream release"
curl -fsSL -o /tmp/up.aar https://github.com/2dust/AndroidLibXrayLite/releases/download/v26.11.9/libv2ray.aar
echo "cdfef146218233a31a8b52c8b1016557730d3b63fc121d4c84cacea50e669155  /tmp/up.aar" | sha256sum -c -
rm -rf assets && unzip -q /tmp/up.aar 'assets/*' -d .
echo "== licence texts"
rm -rf /out/licenses /out/modules.txt
n=0
while IFS='|' read -r path version dir; do
  n=$((n + 1))
  mkdir -p "/out/licenses/$n"
  find "$dir" -maxdepth 1 -type f \( -iname 'licen[sc]e*' -o -iname 'copying*' -o -iname 'notice*' \) -exec cp {} "/out/licenses/$n/" \;
  echo "$path|$version|licenses/$n" >>/out/modules.txt
done < <(GOOS=android GOARCH=arm64 CGO_ENABLED=1 go list -deps -f '{{with .Module}}{{if not .Main}}{{.Path}}|{{.Version}}|{{.Dir}}{{end}}{{end}}' . golang.org/x/mobile/bind | sort -u)
mkdir -p /out/licenses/go && cp "$(go env GOROOT)/LICENSE" /out/licenses/go/ && echo "Go standard library|$(go env GOVERSION)|licenses/go" >>/out/modules.txt
echo "== build, Xray $xray"
gomobile bind -androidapi 24 -trimpath -ldflags='-s -w -buildid= -checklinkname=0' -o /out/libv2ray.aar ./
cp go.mod go.sum /out/
chmod -R u+w,go+rX /out && chown -R "$OWNER" /out
sha256sum /out/libv2ray.aar
