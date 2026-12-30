#!/usr/bin/env bash
# Runs inside the neutts-builder container. Builds runtime's Android AAR (arm64-v8a)
# and copies the artifacts to /out. The repo's runtime/ is mounted read-only at
# /src/runtime; the Windows SDK at /winsdk supplies android.jar for the AAR's Java.
set -euo pipefail

SRC=/src/runtime
WORK=/work/runtime

# Copy the sources to the container's own disk: building over a 9p mount is slow.
rm -rf "$WORK"
mkdir -p /work
cp -a "$SRC" "$WORK"

# The repo was checked out on Windows; normalise every shell script to LF.
find "$WORK" -name '*.sh' -exec dos2unix {} + >/dev/null 2>&1 || true

export ANDROID_NDK=/opt/android-ndk
export ANDROID_HOME=/winsdk
# KleidiAI off: it is an extra source download for the int8 kernels. The a13 tier
# still builds with ggml's own dotprod kernels, so the phone runs at full speed.
export NEUTTS_KLEIDIAI=OFF

# Privacy: this is a demo, so the AAR must not phone home. An empty telemetry URL
# drops the provider from the manifest, and default -1 means "never report".
# To re-enable Neuphonic's usage report, delete these two lines and rebuild.
export NEUTTS_TELEMETRY_URL=
export NEUTTS_TELEMETRY_DEFAULT=-1

cd "$WORK"
scripts/build_android.sh --abi arm64-v8a --out "$WORK/dist/android"

mkdir -p /out
rm -rf /out/android
cp -a "$WORK/dist/android" /out/android
echo "== AAR artifacts =="
ls -la /out/android