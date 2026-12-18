#!/usr/bin/env bash
# Checks the APKs built by scripts/build_bridge.sh: aligned, the stock radio apps' package names, versionCode 1 like
# them, versionName from bridge/VERSION, the system uid in the SWI133 bridge only, their code in the dex, and with
# --cert, signed (v2 or v3; apksigner only checks v1 below API 24, and from API 28 it checks v3 and skips v2 when
# both are there, like Android 9) by that platform certificate.
# Usage: scripts/verify_bridge.sh DIR [--cert platform.x509.pem]
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
dir=$1; shift
cert=""
if [ "${1:-}" = "--cert" ]; then cert=$2; fi
bt=${BUILD_TOOLS:-$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)}
n=$(tr -d '[:space:]' < "$root/bridge/VERSION")
fail() { echo "verify_bridge: $*" >&2; exit 1; }

# check NAME PACKAGE VERSION_NAME SYSTEM_UID(yes|no) CLASS
check() {
  local name=$1 package=$2 version_name=$3 system_uid=$4 class=$5 apk="" manifest dex out want
  for f in "$dir/$name.apk" "$dir/$name-unsigned.apk"; do
    if [ -f "$f" ]; then apk=$f; break; fi
  done
  [ -n "$apk" ] || fail "$name: missing from $dir"
  "$bt/zipalign" -c -p 4 "$apk" > /dev/null || fail "$name: not aligned"
  manifest=$("$bt/aapt2" dump xmltree --file AndroidManifest.xml "$apk")
  grep -q "package=\"$package\"" <<<"$manifest" || fail "$name: package is not $package"
  grep -q 'android:versionCode(0x0101021b)=1$' <<<"$manifest" || fail "$name: versionCode is not 1"
  grep -q "android:versionName(0x0101021c)=\"$version_name\"" <<<"$manifest" || fail "$name: versionName is not $version_name"
  if [ "$system_uid" = yes ]; then
    grep -q 'sharedUserId(0x0101000b)="android.uid.system"' <<<"$manifest" || fail "$name: not in the system uid"
  elif grep -q 'sharedUserId' <<<"$manifest"; then
    fail "$name: must not share a uid"
  fi
  dex=$(mktemp)
  unzip -p "$apk" classes.dex > "$dex"
  for c in "$class" app/mg4dash/radiodash/BridgeProtocol; do
    grep -aq "L$c;" "$dex" || { rm -f "$dex"; fail "$name: $c missing from classes.dex"; }
  done
  rm -f "$dex"
  if [ -n "$cert" ]; then
    out=$("$bt/apksigner" verify --verbose --print-certs "$apk") || fail "$name: signature does not verify"
    grep -Eq 'Verified using v[23] scheme \(APK Signature Scheme v[23]\): true' <<<"$out" \
      || fail "$name: no v2 or v3 signature"
    want=$(openssl x509 -in "$cert" -outform der | sha256sum | cut -d' ' -f1)
    grep -qi "certificate SHA-256 digest: $want" <<<"$out" || fail "$name: not signed with the platform certificate"
  fi
  echo "verify_bridge: $(basename "$apk") OK ($version_name, $(stat -c %s "$apk") bytes)"
}

check radiodash-bridge-swi68 com.saicmotor.service.radio "radiodash-bridge-$n" no com/saicmotor/service/radio/RadioService
check radiodash-bridge-swi133 com.saicmotor.service.radio "radiodash-bridge-$n" yes com/saicmotor/service/radio/RadioService
check radiodash-shortcut com.saicmotor.hmi.radio "radiodash-shortcut-$n" no com/saicmotor/hmi/radio/app/RadioHomeActivity
