#!/usr/bin/env bash
# Données 4G : vérifie qu'aucune classe de l'APK n'utilise d'API réseau, hors bibliothèques de la radio d'origine
# (Glide, Gson, AndroidX), qui ne téléchargent que si la radio leur donne une adresse, et FmLogo (logos FM, #210,
# plafonds testés dans FmLogoTest). Une nouvelle classe qui
# s'y met (SAIC, Radio Dash) fait échouer la CI.
# Usage: scripts/check_network.sh <apk>   (APKTOOL = jar d'apktool 2.10.0)
set -euo pipefail
apk="${1:?usage: check_network.sh <apk>}"
: "${APKTOOL:?APKTOOL must point to apktool 2.10.0}"
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
java -jar "$APKTOOL" d -r -f -o "$out/d" "$apk" > /dev/null
allowed='^(androidx/|com/bumptech/glide/|com/google/gson/|app/mg4dash/radiodash/FmLogo(\$[A-Za-z0-9]+)?\.smali)'
bad="$(grep -rlE 'Ljava/net/(HttpURLConnection|URL|URLConnection|Socket);|Ljavax/net/ssl/|Lokhttp3/|Landroid/app/DownloadManager;|Landroid/webkit/WebView;' "$out/d"/smali* \
  | sed -E 's#^.*/smali[^/]*/##' | grep -vE "$allowed" || true)"
if [ -n "$bad" ]; then
  echo "::error::Network APIs used outside the stock libraries:"
  echo "$bad"
  exit 1
fi
echo "check_network: no network API outside the stock libraries"
