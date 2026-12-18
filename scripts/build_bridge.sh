#!/usr/bin/env bash
# Radio Dash bridge: builds the small APKs that stand in for the stock radio apps on SWI68 and SWI133.
#  - radiodash-bridge-swi68.apk, radiodash-bridge-swi133.apk: package com.saicmotor.service.radio (the stock radio
#    service's name), which answers the home screen, the system bar and the cluster with Radio Dash's state and passes
#    their commands to Radio Dash. The SWI133 one shares the system uid, like the stock service there.
#  - radiodash-shortcut.apk: package com.saicmotor.hmi.radio (the stock radio screen's name), which opens Radio Dash.
# They install as updates of the stock apps, so they keep versionCode 1 like them: a higher one would wipe the stock
# radio's data (stations, settings) when the update is removed. versionName is radiodash-bridge-N or
# radiodash-shortcut-N, N from bridge/VERSION (Radio Dash replaces them only when N changes).
# Steps: javac with every warning as an error, d8, apktool project with a raw classes.dex, apktool b, zipalign, then
# signing when a key is given (the platform key, like the stock apps).
# Output: dist/bridge/*.apk (signed) or dist/bridge/*-unsigned.apk.
# Usage: scripts/build_bridge.sh [--key platform.pk8 --cert platform.x509.pem]
# Needs: JDK 17, ANDROID_HOME with platforms/android-28 and a build-tools, APKTOOL (apktool 2.10.0 jar).
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
key="" cert=""
while [ $# -gt 0 ]; do
  case "$1" in
    --key) key=$2; shift 2 ;;
    --cert) cert=$2; shift 2 ;;
    *) echo "Unknown argument: $1" >&2; exit 2 ;;
  esac
done
: "${ANDROID_HOME:?ANDROID_HOME is not set}"
: "${APKTOOL:?APKTOOL must point to apktool 2.10.0}"
bt=${BUILD_TOOLS:-$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)}
android_jar="$ANDROID_HOME/platforms/android-28/android.jar"
test -f "$android_jar" || { echo "Missing $android_jar" >&2; exit 1; }
n=$(tr -d '[:space:]' < "$root/bridge/VERSION")
case "$n" in ''|*[!0-9]*) echo "bridge/VERSION must be a whole number, not '$n'" >&2; exit 1 ;; esac
work="$root/build/bridge"
out="$root/dist/bridge"
rm -rf "$work" "$out" && mkdir -p "$work" "$out"
shared="$root/helper/src/app/mg4dash/radiodash"

# Java sources of one app, plus the files shared with Radio Dash (the protocol; the stock table for the service)
# → $work/<part>/dex/classes.dex
compile() {
  local part=$1 d="$work/$1"
  mkdir -p "$d/classes" "$d/dex"
  { find "$root/bridge/$part/src" -name '*.java'; echo "$shared/BridgeProtocol.java"
    if [ "$part" = service ]; then echo "$shared/BridgeTable.java"; fi; } > "$d/sources.txt"
  javac --release 8 -encoding UTF-8 -Xlint:all -Xlint:-options -Werror -cp "$android_jar" -d "$d/classes" @"$d/sources.txt"
  (cd "$d/classes" && zip -qr "$d/classes.jar" .)
  "$bt/d8" --min-api 28 --lib "$android_jar" --output "$d/dex" "$d/classes.jar"
}

# apktool project: manifest, resources, raw classes.dex, apktool.yml with the version → $work/<name>/project
project() {
  local name=$1 part=$2 version_name=$3 p="$work/$1/project"
  mkdir -p "$p"
  cp "$root/bridge/$part/AndroidManifest.xml" "$p/AndroidManifest.xml"
  cp -a "$root/bridge/$part/res" "$p/res"
  cp "$work/$part/dex/classes.dex" "$p/classes.dex"
  cat > "$p/apktool.yml" <<EOF
version: 2.10.0
apkFileName: $name.apk
isFrameworkApk: false
usesFramework:
  ids:
  - 1
  tag: null
sdkInfo:
  minSdkVersion: 28
  targetSdkVersion: 28
packageInfo:
  forcedPackageId: 127
  renameManifestPackage: null
versionInfo:
  versionCode: 1
  versionName: $version_name
resourcesAreCompressed: false
sharedLibrary: false
sparseResources: false
doNotCompress:
- resources.arsc
EOF
}

# apktool b, zipalign, signing → dist/bridge/<name>.apk (or <name>-unsigned.apk without a key)
package() {
  local name=$1 d="$work/$1"
  java -jar "$APKTOOL" b -o "$d/built.apk" "$d/project" > /dev/null
  "$bt/zipalign" -f -p 4 "$d/built.apk" "$d/aligned.apk"
  if [ -n "$key" ]; then
    "$bt/apksigner" sign --key "$key" --cert "$cert" --v1-signing-enabled true --v2-signing-enabled true \
      --out "$out/$name.apk" "$d/aligned.apk"
    echo "APK: dist/bridge/$name.apk"
  else
    cp "$d/aligned.apk" "$out/$name-unsigned.apk"
    echo "APK: dist/bridge/$name-unsigned.apk"
  fi
}

compile service
compile shortcut

project radiodash-bridge-swi68 service "radiodash-bridge-$n"
project radiodash-bridge-swi133 service "radiodash-bridge-$n"
python3 - "$work/radiodash-bridge-swi133/project/AndroidManifest.xml" <<'PY'
import re, sys
path = sys.argv[1]
m = open(path, encoding='utf-8').read()
m, k = re.subn(r'(<manifest\b[^>]*?)\s*>', r'\1 android:sharedUserId="android.uid.system">', m, count=1)
if k != 1:
    sys.exit('sharedUserId not added to the SWI133 manifest')
open(path, 'w', encoding='utf-8').write(m)
PY

project radiodash-shortcut shortcut "radiodash-shortcut-$n"
# Radio Dash's own launcher icon, from the radio it is built on
(cd "$work/radiodash-shortcut/project" && unzip -o -q "$root/apk/Radio_patched_signed.apk" 'res/mipmap-*/ic_launcher.png')
ls "$work"/radiodash-shortcut/project/res/mipmap-*/ic_launcher.png > /dev/null

echo "Bridge version: $n"
for name in radiodash-bridge-swi68 radiodash-bridge-swi133 radiodash-shortcut; do
  package "$name"
done
