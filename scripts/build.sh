#!/usr/bin/env bash
# Radio Dash, Linux twin of build.ps1 (used by GitHub Actions, same steps and same tools):
#  1. compiles the helper module (helper/src, Java) with every javac warning as an error, then to smali;
#     then builds the radio bridge and shortcut (scripts/build_bridge.sh, same key);
#  2. decodes apk/Radio_patched_signed.apk with apktool;
#  3. lays dash/ (resources, modified smali), the bridge APKs (assets/bridge/) and the helper's smali over it,
#     version from VERSION;
#  4. rebuilds and aligns: dist/Radio_Dash_unsigned.apk, then signs it when a key is given.
# Usage: scripts/build.sh [--key platform.pk8 --cert platform.x509.pem]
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
version=$(tr -d '[:space:]' < "$root/VERSION")
work="$root/build"
rm -rf "$work" && mkdir -p "$work" "$root/dist"

# 1. Helper module → dex → smali
h="$work/helper"
mkdir -p "$h/classes" "$h/dex"
find "$root/helper/src" -name '*.java' > "$h/sources.txt"
javac --release 8 -encoding UTF-8 -Xlint:all -Xlint:-options -Werror -cp "$android_jar" -d "$h/classes" @"$h/sources.txt"
(cd "$h/classes" && zip -qr "$h/classes.jar" .)
"$bt/d8" --min-api 28 --lib "$android_jar" --output "$h/dex" "$h/classes.jar"
(cd "$h/dex" && zip -q "$h/helper.apk" classes.dex)
java -jar "$APKTOOL" d -r -f -o "$h/decoded" "$h/helper.apk" > /dev/null

# 1b. Radio bridge and shortcut, signed with the same key: Radio Dash carries them and installs them over the stock
# radio apps on SWI68 and SWI133 (BridgeInstall). Without a key they stay unsigned, like Radio Dash.
bridge_args=()
if [ -n "$key" ]; then bridge_args=(--key "$key" --cert "$cert"); fi
"$root/scripts/build_bridge.sh" ${bridge_args[@]+"${bridge_args[@]}"}
bridge_n=$(tr -d '[:space:]' < "$root/bridge/VERSION")

# 2. The DAB+ patched radio, decoded
app="$work/radio_src"
java -jar "$APKTOOL" d -f -o "$app" "$root/apk/Radio_patched_signed.apk" > /dev/null

# Keep only the 9 languages supported by MG4Dash (en default + fr, de, es, it, nl, tr, cs, el)
for d in "$app"/res/values-*; do
  [ -d "$d" ] || continue
  base=$(basename "$d")
  case "$base" in
    values-fr|values-de|values-es|values-it|values-nl|values-tr|values-cs|values-el) ;;
    values-[a-z][a-z]|values-[a-z][a-z]-r[A-Z][A-Z]|values-b+*) rm -rf "$d" ;;
  esac
done

# 3. Overlay and the bridge APKs under fixed names, then in the manifest: Radio Dash's version in <application>
# (meta-data "radiodash.version", read by MG4Dash), the bridge's number (meta-data "radiodash.bridge", bridge/VERSION),
# the service the radio bridge binds (BridgeService, exported; it checks the caller's signing key itself), the receiver
# that checks the bridge at start-up and after an update (BridgeReceiver), and the rights to install, remove and
# restart (already the system uid's; declared so that they show).
# The versionName stays the original radio's (MG4Dash uses it for compatibility).
cp -a "$root/dash/." "$app/"
mkdir -p "$app/assets/bridge"
for name in radiodash-bridge-swi68 radiodash-bridge-swi133 radiodash-shortcut; do
  src="$root/dist/bridge/$name.apk"
  [ -f "$src" ] || src="$root/dist/bridge/$name-unsigned.apk"
  cp "$src" "$app/assets/bridge/$name.apk"
done
python3 - "$app/AndroidManifest.xml" "$version" "$bridge_n" <<'PY'
import re, sys
path, version, bridge_n = sys.argv[1], sys.argv[2], sys.argv[3]
m = open(path, encoding='utf-8').read()
perms = ['android.permission.INSTALL_PACKAGES', 'android.permission.DELETE_PACKAGES', 'android.permission.REBOOT']
m = re.sub(r'<meta-data android:name="radiodash\.(version|bridge)"[^>]*/>\s*', '', m)
m = re.sub(r'<service android:name="app\.mg4dash\.radiodash\.BridgeService"[^>]*/>\s*', '', m)
m = re.sub(r'<receiver android:name="app\.mg4dash\.radiodash\.BridgeReceiver".*?</receiver>\s*', '', m, flags=re.S)
for p in perms:
    m = re.sub(r'<uses-permission android:name="%s"\s*/>\s*' % re.escape(p), '', m)
meta = '<meta-data android:name="radiodash.version" android:value="%s"/>' % version
bridge_meta = '<meta-data android:name="radiodash.bridge" android:value="%s"/>' % bridge_n
bridge = '<service android:name="app.mg4dash.radiodash.BridgeService" android:exported="true"/>'
receiver = ('<receiver android:name="app.mg4dash.radiodash.BridgeReceiver" android:exported="false"><intent-filter>'
            '<action android:name="android.intent.action.BOOT_COMPLETED"/>'
            '<action android:name="android.intent.action.MY_PACKAGE_REPLACED"/></intent-filter></receiver>')
added = ''.join('\n        ' + x for x in (meta, bridge_meta, bridge, receiver))
m, n = re.subn(r'(<application\b[^>]*[^/]>)', lambda g: g.group(1) + added, m, count=1)
if n != 1:
    sys.exit('meta-data, the bridge service and its receiver not added to the manifest')
uses = ''.join('<uses-permission android:name="%s"/>\n    ' % p for p in perms)
m, n = re.subn(r'<application\b', lambda g: uses + g.group(0), m, count=1)
if n != 1:
    sys.exit('rights to install, remove and restart not added to the manifest')
m, n = re.subn(r'android:theme="@style/TransparentTheme"', 'android:theme="@style/RadioDashTheme"', m, count=1)
if n != 1:
    sys.exit('RadioDashTheme not applied to the manifest')
open(path, 'w', encoding='utf-8').write(m)
PY
echo "Radio Dash version: $version, bridge $bridge_n"
mkdir -p "$app/smali/app/mg4dash/radiodash"
cp "$h/decoded/smali/app/mg4dash/radiodash/"*.smali "$app/smali/app/mg4dash/radiodash/"

# 4. Rebuild, align, sign
java -jar "$APKTOOL" b -o "$work/radio_unsigned.apk" "$app"
"$bt/zipalign" -f -p 4 "$work/radio_unsigned.apk" "$root/dist/Radio_Dash_unsigned.apk"
echo "APK: dist/Radio_Dash_unsigned.apk"
if [ -n "$key" ]; then
  "$bt/apksigner" sign --key "$key" --cert "$cert" --v1-signing-enabled true --v2-signing-enabled true \
    --out "$root/dist/Radio_Dash_signed.apk" "$root/dist/Radio_Dash_unsigned.apk"
  echo "APK: dist/Radio_Dash_signed.apk"
fi
