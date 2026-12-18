# Pont radio de Radio Dash, jumeau Windows de scripts/build_bridge.sh (mêmes étapes, mêmes outils), appelé par
# build.ps1 : construit les petites APK qui remplacent les applis radio d'origine des SWI68 et SWI133.
#  - radiodash-bridge-swi68.apk, radiodash-bridge-swi133.apk : paquet com.saicmotor.service.radio (le nom du service
#    radio d'origine), qui répond à l'accueil, à la barre système et au combiné avec l'état de Radio Dash et lui passe
#    leurs commandes. Celle du SWI133 partage l'uid system, comme le service d'origine.
#  - radiodash-shortcut.apk : paquet com.saicmotor.hmi.radio (le nom de l'écran radio d'origine), qui ouvre Radio Dash.
# Elles s'installent comme mises à jour des applis d'origine : versionCode 1 comme elles (plus haut, le retrait de la
# mise à jour effacerait les données de la radio d'origine). versionName radiodash-bridge-N ou radiodash-shortcut-N,
# N dans bridge\VERSION (Radio Dash ne les remplace que quand N change).
# Étapes : javac (tout avertissement est une erreur), d8, projet apktool avec un classes.dex brut, apktool b, zipalign,
# signature avec la clé plateforme (comme les applis d'origine).
# Résultat : dist\bridge\*.apk, que build.ps1 embarque dans les assets de Radio Dash.
param(
    [string]$Apktool = "$PSScriptRoot\..\..\tools\apktool.jar",
    [string]$KeyDir = "$PSScriptRoot\..\..\MG4Launcher\keys"
)
$ErrorActionPreference = "Stop"
$root = Split-Path $PSScriptRoot -Parent
$jdk = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { "C:\Program Files\Microsoft\jdk-17.0.20.101-hotspot" }
$java = "$jdk\bin\java.exe"
$sdk = "$env:LOCALAPPDATA\Android\Sdk"
$bt = Get-ChildItem "$sdk\build-tools" -Directory | Sort-Object Name -Descending | Select-Object -First 1
$androidJar = "$sdk\platforms\android-28\android.jar"
$n = (Get-Content -Raw "$root\bridge\VERSION").Trim()
if ($n -notmatch '^[0-9]+$') { throw "bridge\VERSION doit être un nombre entier, pas '$n'" }
$work = Join-Path $root "build\bridge"
$out = Join-Path $root "dist\bridge"
foreach ($d in $work, $out) { if (Test-Path $d) { Remove-Item -Recurse -Force $d } }
New-Item -ItemType Directory -Force $work, $out | Out-Null
$shared = Join-Path $root "helper\src\app\mg4dash\radiodash"

# Sources Java d'une appli, plus les fichiers partagés avec Radio Dash (le protocole ; la table d'origine pour le
# service) → build\bridge\<partie>\dex\classes.dex
function Compile-Part([string]$part) {
    $d = Join-Path $work $part
    New-Item -ItemType Directory -Force "$d\classes", "$d\dex" | Out-Null
    $src = @(Get-ChildItem "$root\bridge\$part\src" -Recurse -Filter *.java | ForEach-Object FullName)
    $src += "$shared\BridgeProtocol.java"
    if ($part -eq "service") { $src += "$shared\BridgeTable.java" }
    & "$jdk\bin\javac.exe" --release 8 -encoding UTF-8 -Xlint:all -Xlint:-options -Werror -cp $androidJar -d "$d\classes" $src
    if ($LASTEXITCODE -ne 0) { throw "Échec de compilation du pont ($part)" }
    & "$jdk\bin\jar.exe" cf "$d\classes.jar" -C "$d\classes" .
    if ($LASTEXITCODE -ne 0) { throw "Échec de l'archive des classes du pont ($part)" }
    & "$($bt.FullName)\d8.bat" --min-api 28 --lib $androidJar --output "$d\dex" "$d\classes.jar"
    if ($LASTEXITCODE -ne 0) { throw "Échec de d8 sur le pont ($part)" }
}

# Projet apktool : manifeste, ressources, classes.dex brut, apktool.yml avec la version → build\bridge\<nom>\project
function New-Project([string]$name, [string]$part, [string]$versionName) {
    $p = Join-Path $work "$name\project"
    New-Item -ItemType Directory -Force $p | Out-Null
    Copy-Item "$root\bridge\$part\AndroidManifest.xml" "$p\AndroidManifest.xml"
    Copy-Item -Recurse "$root\bridge\$part\res" "$p\res"
    Copy-Item "$work\$part\dex\classes.dex" "$p\classes.dex"
    $yml = "version: 2.10.0`napkFileName: $name.apk`nisFrameworkApk: false`nusesFramework:`n  ids:`n  - 1`n  tag: null`n" +
        "sdkInfo:`n  minSdkVersion: 28`n  targetSdkVersion: 28`npackageInfo:`n  forcedPackageId: 127`n" +
        "  renameManifestPackage: null`nversionInfo:`n  versionCode: 1`n  versionName: $versionName`n" +
        "resourcesAreCompressed: false`nsharedLibrary: false`nsparseResources: false`ndoNotCompress:`n- resources.arsc`n"
    [IO.File]::WriteAllText("$p\apktool.yml", $yml)
    return $p
}

# apktool b, zipalign, signature → dist\bridge\<nom>.apk
function Build-Apk([string]$name) {
    $d = Join-Path $work $name
    & $java -jar $Apktool b -o "$d\built.apk" "$d\project" | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "Échec apktool b ($name)" }
    & "$($bt.FullName)\zipalign.exe" -f -p 4 "$d\built.apk" "$d\aligned.apk"
    if ($LASTEXITCODE -ne 0) { throw "Échec zipalign ($name)" }
    & "$($bt.FullName)\apksigner.bat" sign --key "$KeyDir\platform.pk8" --cert "$KeyDir\platform.x509.pem" `
        --v1-signing-enabled true --v2-signing-enabled true --out "$out\$name.apk" "$d\aligned.apk"
    if ($LASTEXITCODE -ne 0) { throw "Échec de la signature ($name)" }
    Write-Host "APK : dist\bridge\$name.apk"
}

Compile-Part "service"
Compile-Part "shortcut"

New-Project "radiodash-bridge-swi68" "service" "radiodash-bridge-$n" | Out-Null
$swi133 = New-Project "radiodash-bridge-swi133" "service" "radiodash-bridge-$n"
$manifestPath = "$swi133\AndroidManifest.xml"
$manifest = [IO.File]::ReadAllText($manifestPath)
$changed = ([regex]'(<manifest\b[^>]*?)\s*>').Replace($manifest, '$1 android:sharedUserId="android.uid.system">', 1)
if ($changed -eq $manifest) { throw "sharedUserId non ajouté au manifeste du SWI133" }
[IO.File]::WriteAllText($manifestPath, $changed)

$shortcut = New-Project "radiodash-shortcut" "shortcut" "radiodash-shortcut-$n"
# Icône de Radio Dash, celle de la radio sur laquelle elle est construite
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [IO.Compression.ZipFile]::OpenRead("$root\apk\Radio_patched_signed.apk")
$icons = 0
try {
    foreach ($e in $zip.Entries) {
        if ($e.FullName -match '^res/mipmap-[^/]+/ic_launcher\.png$') {
            $dest = Join-Path $shortcut ($e.FullName -replace '/', '\')
            New-Item -ItemType Directory -Force (Split-Path $dest -Parent) | Out-Null
            [IO.Compression.ZipFileExtensions]::ExtractToFile($e, $dest, $true)
            $icons++
        }
    }
} finally {
    $zip.Dispose()
}
if ($icons -eq 0) { throw "Icône de Radio Dash introuvable dans apk\Radio_patched_signed.apk" }

Write-Host "Version du pont : $n"
foreach ($name in "radiodash-bridge-swi68", "radiodash-bridge-swi133", "radiodash-shortcut") {
    Build-Apk $name
}
