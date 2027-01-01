#!/bin/bash
# Builds V2rayNG/app/libs/libv2ray.aar: AndroidLibXrayLite at the pinned commit with exactly the Xray version it
# names, but with newer libraries (security fixes) and a newer Go. The changes are core/dependencies.txt.
# Needs Docker only; downloads the Android NDK (about 700 MB) once. Usage: core/build-core.sh [output folder]
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(realpath -m "${1:-core/out}")
commit=b5a377087e74eaa34e86718710b04c50f4b767f5 # v26.11.9
[ "$(git -C AndroidLibXrayLite rev-parse HEAD)" = "$commit" ] || { echo "AndroidLibXrayLite is not at $commit" >&2; exit 1; }
mkdir -p "$out"
docker run --rm -v "$PWD/AndroidLibXrayLite:/lib-src:ro" -v "$PWD/core:/core:ro" -v "$out:/out" \
  -v chapar-ndk:/ndk -v chapar-go-mod:/go/pkg/mod -v chapar-go-build:/root/.cache/go-build -e OWNER="$(id -u):$(id -g)" \
  golang:1.27.5-bookworm@sha256:d545147393d9f53226bb60624f0f53a6173493c9d3eb456ec800e15b9152036e bash /core/build-inside.sh
