#!/usr/bin/env bash
# Checks a built Radio Dash APK: aligned, the radio's package, the version from VERSION in the manifest, the bridge
# service declared and exported, the bridge's number from bridge/VERSION, its receiver (start-up, update) and the
# rights to install, remove and restart, the bridge APKs in assets/bridge/ (checked by verify_bridge.sh), the helper
# module in the dex, and with --cert, signed (v2 or v3; apksigner only checks v1 below API 24, and from API 28 it
# checks v3 and skips v2 when both are there) by that platform certificate, like the bridge APKs inside.
# Usage: scripts/verify_apk.sh APK [--cert platform.x509.pem]
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
apk=$1; shift
cert=""
if [ "${1:-}" = "--cert" ]; then cert=$2; fi
bt=${BUILD_TOOLS:-$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)}
version=$(tr -d '[:space:]' < "$root/VERSION")
bridge_n=$(tr -d '[:space:]' < "$root/bridge/VERSION")
fail() { echo "verify_apk: $*" >&2; exit 1; }

"$bt/zipalign" -c -p 4 "$apk" || fail "not aligned"
manifest=$("$bt/aapt2" dump xmltree --file AndroidManifest.xml "$apk")
grep -q 'package="com.saicmotor.radio"' <<<"$manifest" || fail "package is not com.saicmotor.radio"
printf '%s' "$manifest" | python3 -c '
import re, sys
text = sys.stdin.read()
m = re.search(r"android:name\([0-9a-fx]+\)=\"radiodash\.version\".*?\n\s*A: \S*android:value\([0-9a-fx]+\)=\"([^\"]*)\"", text, re.S)
sys.exit(0 if m and m.group(1) == sys.argv[1] else 1)
' "$version" || fail "radiodash.version is not $version"
printf '%s' "$manifest" | python3 -c '
import re, sys
text = sys.stdin.read()
for block in re.split(r"\n\s*E: ", text):
    if block.startswith("service") and "\"app.mg4dash.radiodash.BridgeService\"" in block:
        sys.exit(0 if re.search(r"android:exported\([0-9a-fx]+\)=(true|\(type 0x12\)0xffffffff|0xffffffff)", block) else 1)
sys.exit(1)
' || fail "BridgeService is not declared and exported"
printf '%s' "$manifest" | python3 -c '
import re, sys
text = sys.stdin.read()
m = re.search(r"android:name\([0-9a-fx]+\)=\"radiodash\.bridge\".*?\n\s*A: \S*android:value\([0-9a-fx]+\)=(?:\"(\d+)\"|\(type 0x1[01]\)0x([0-9a-f]+)|(\d+))", text, re.S)
value = None
if m:
    value = int(m.group(2), 16) if m.group(2) else int(m.group(1) or m.group(3))
sys.exit(0 if value == int(sys.argv[1]) else 1)
' "$bridge_n" || fail "radiodash.bridge is not $bridge_n"
printf '%s' "$manifest" | python3 -c '
import sys
lines = sys.stdin.read().splitlines()
def depth(line): return len(line) - len(line.lstrip())
for i, line in enumerate(lines):
    if line.strip() != "E: receiver" and not line.strip().startswith("E: receiver "):
        continue
    tree = [line]
    for nxt in lines[i + 1:]:
        if nxt.strip() and depth(nxt) <= depth(line):
            break
        tree.append(nxt)
    tree = "\n".join(tree)
    if "\"app.mg4dash.radiodash.BridgeReceiver\"" in tree:
        sys.exit(0 if all("\"android.intent.action.%s\"" % a in tree for a in ("BOOT_COMPLETED", "MY_PACKAGE_REPLACED")) else 1)
sys.exit(1)
' || fail "BridgeReceiver is not declared for start-up and updates"
for right in INSTALL_PACKAGES DELETE_PACKAGES REBOOT; do
  grep -q "\"android.permission.$right\"" <<<"$manifest" || fail "android.permission.$right is not declared"
done
dex=$(mktemp); bridge=$(mktemp -d); trap 'rm -rf "$dex" "$bridge"' EXIT
listing=$(unzip -Z1 "$apk")
for name in radiodash-bridge-swi68 radiodash-bridge-swi133 radiodash-shortcut; do
  grep -qx "assets/bridge/$name.apk" <<<"$listing" || fail "assets/bridge/$name.apk missing"
done
unzip -q -o "$apk" 'assets/bridge/*' -d "$bridge"
"$root/scripts/verify_bridge.sh" "$bridge/assets/bridge" ${cert:+--cert "$cert"} > /dev/null \
  || fail "the bridge APKs in assets/bridge/ do not pass verify_bridge.sh"
unzip -p "$apk" classes.dex > "$dex"
grep -aq 'Lapp/mg4dash/radiodash/RadioDash;' "$dex" || fail "helper module missing from classes.dex"
grep -aq 'Lapp/mg4dash/radiodash/BridgeService;' "$dex" || fail "bridge service missing from classes.dex"
if [ -n "$cert" ]; then
  out=$("$bt/apksigner" verify --verbose --print-certs "$apk") || fail "signature does not verify"
  grep -Eq 'Verified using v[23] scheme \(APK Signature Scheme v[23]\): true' <<<"$out" || fail "no v2 or v3 signature"
  want=$(openssl x509 -in "$cert" -outform der | sha256sum | cut -d' ' -f1)
  grep -qi "certificate SHA-256 digest: $want" <<<"$out" || fail "not signed with the platform certificate"
fi
echo "verify_apk: $(basename "$apk") OK (Radio Dash $version, bridge $bridge_n, $(stat -c %s "$apk") bytes)"
