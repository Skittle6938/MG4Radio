# MG4-Radio-Dash : construit l'APK radio redessinée à partir de l'APK patchée DAB+ d'origine.
#  1. compile le module d'aide (helper/src, Java) en smali, puis construit le pont radio et le raccourci
#     (scripts\build_bridge.ps1, même clé) ;
#  2. décode apk/Radio_patched_signed.apk avec apktool ;
#  3. applique les fichiers de dash/ (ressources, smali modifiés), les APK du pont (assets\bridge\) et le smali du
#     module ;
#  4. reconstruit et signe avec la clé plateforme AOSP (comme l'appli SAIC d'origine).
# Résultat : dist\Radio_Dash_signed.apk
param(
    [string]$Apktool = "$PSScriptRoot\..\tools\apktool.jar",
    [string]$KeyDir = "$PSScriptRoot\..\MG4Launcher\keys"
)
$ErrorActionPreference = "Stop"
$root = $PSScriptRoot
$jdk = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { "C:\Program Files\Microsoft\jdk-17.0.20.101-hotspot" }
$java = "$jdk\bin\java.exe"
$sdk = "$env:LOCALAPPDATA\Android\Sdk"
$bt = Get-ChildItem "$sdk\build-tools" -Directory | Sort-Object Name -Descending | Select-Object -First 1
$androidJar = "$sdk\platforms\android-28\android.jar"
$work = Join-Path $root "build"

# 1. Module d'aide → dex → smali
$h = Join-Path $work "helper"
New-Item -ItemType Directory -Force "$h\classes", "$h\dex" | Out-Null
$src = Get-ChildItem "$root\helper\src" -Recurse -Filter *.java | ForEach-Object FullName
& "$jdk\bin\javac.exe" --release 8 -encoding UTF-8 -cp $androidJar -d "$h\classes" $src
if ($LASTEXITCODE -ne 0) { throw "Échec de compilation du module d'aide" }
# Les classes passent à d8 dans un seul jar : la liste des fichiers .class dépassait la longueur de commande de Windows
& "$jdk\bin\jar.exe" cf "$h\classes.jar" -C "$h\classes" .
if ($LASTEXITCODE -ne 0) { throw "Échec de l'archive des classes du module d'aide" }
& "$($bt.FullName)\d8.bat" --min-api 28 --lib $androidJar --output "$h\dex" "$h\classes.jar"
if ($LASTEXITCODE -ne 0) { throw "Échec de d8 sur le module d'aide" }
Compress-Archive -Force -Path "$h\dex\classes.dex" -DestinationPath "$h\helper.zip"
Copy-Item "$h\helper.zip" "$h\helper.apk" -Force
& $java -jar $Apktool d -r -f -o "$h\decoded" "$h\helper.apk" | Out-Null

# 1b. Pont radio et raccourci, signés avec la même clé : Radio Dash les embarque et les installe par-dessus les applis
# radio d'origine des SWI68 et SWI133 (BridgeInstall).
& "$root\scripts\build_bridge.ps1" -Apktool $Apktool -KeyDir $KeyDir
$bridgeN = (Get-Content -Raw "$root\bridge\VERSION").Trim()

# 2. Décodage de l'APK patchée DAB+
$app = Join-Path $work "radio_src"
& $java -jar $Apktool d -f -o $app "$root\apk\Radio_patched_signed.apk" | Out-Null

# Garde uniquement les 9 langues supportées par MG4Dash (en par défaut + fr, de, es, it, nl, tr, cs, el)
$keptLangs = @('values-fr', 'values-de', 'values-es', 'values-it', 'values-nl', 'values-tr', 'values-cs', 'values-el')
Get-ChildItem "$app\res" -Directory -Filter "values-*" | Where-Object {
    ($_.Name -cmatch '^values-([a-z]{2}($|-r[A-Z]{2}$)|b\+)') -and ($keptLangs -notcontains $_.Name)
} | Remove-Item -Recurse -Force

# 3. Superposition, puis les APK du pont sous des noms fixes
Copy-Item -Recurse -Force "$root\dash\*" $app
New-Item -ItemType Directory -Force "$app\assets\bridge" | Out-Null
foreach ($name in "radiodash-bridge-swi68", "radiodash-bridge-swi133", "radiodash-shortcut") {
    Copy-Item -Force "$root\dist\bridge\$name.apk" "$app\assets\bridge\$name.apk"
}
# Dans le manifeste : la version de Radio Dash (fichier VERSION) dans <application>, meta-data « radiodash.version »,
# lue par MG4Dash ; le numéro du pont (bridge\VERSION), meta-data « radiodash.bridge » ; le service relié par le pont
# radio (BridgeService, exporté : il vérifie lui-même la clé de l'appelant) ; le récepteur qui vérifie le pont à
# l'allumage et après une mise à jour (BridgeReceiver) ; les droits d'installer, de retirer et de redémarrer (l'uid
# system les a déjà, déclarés pour qu'ils se voient).
# Le versionName reste celui de la radio d'origine (MG4Dash s'en sert pour la compatibilité).
$version = (Get-Content -Raw "$root\VERSION").Trim()
$perms = "android.permission.INSTALL_PACKAGES", "android.permission.DELETE_PACKAGES", "android.permission.REBOOT"
$manifestPath = Join-Path $app "AndroidManifest.xml"
$manifest = [IO.File]::ReadAllText($manifestPath)
$manifest = ([regex]'<meta-data android:name="radiodash\.(version|bridge)"[^>]*/>\s*').Replace($manifest, '')
$manifest = ([regex]'<service android:name="app\.mg4dash\.radiodash\.BridgeService"[^>]*/>\s*').Replace($manifest, '')
$manifest = ([regex]'(?s)<receiver android:name="app\.mg4dash\.radiodash\.BridgeReceiver".*?</receiver>\s*').Replace($manifest, '')
foreach ($p in $perms) {
    $manifest = ([regex]('<uses-permission android:name="' + [regex]::Escape($p) + '"\s*/>\s*')).Replace($manifest, '')
}
$meta = '<meta-data android:name="radiodash.version" android:value="' + $version + '"/>'
$bridgeMeta = '<meta-data android:name="radiodash.bridge" android:value="' + $bridgeN + '"/>'
$bridge = '<service android:name="app.mg4dash.radiodash.BridgeService" android:exported="true"/>'
$receiver = '<receiver android:name="app.mg4dash.radiodash.BridgeReceiver" android:exported="false"><intent-filter>' +
    '<action android:name="android.intent.action.BOOT_COMPLETED"/>' +
    '<action android:name="android.intent.action.MY_PACKAGE_REPLACED"/></intent-filter></receiver>'
$added = ($meta, $bridgeMeta, $bridge, $receiver | ForEach-Object { "`n        " + $_ }) -join ''
$manifest = ([regex]'(<application\b[^>]*[^/]>)').Replace($manifest, { param($m) $m.Value + $added }, 1)
$uses = ($perms | ForEach-Object { '<uses-permission android:name="' + $_ + '"/>' + "`n    " }) -join ''
$manifest = ([regex]'<application\b').Replace($manifest, { param($m) $uses + $m.Value }, 1)
if ($manifest -notmatch 'radiodash\.version') { throw "meta-data radiodash.version non ajoutée au manifeste" }
if ($manifest -notmatch 'radiodash\.bridge') { throw "meta-data radiodash.bridge non ajoutée au manifeste" }
if ($manifest -notmatch 'app\.mg4dash\.radiodash\.BridgeService') { throw "service du pont non ajouté au manifeste" }
if ($manifest -notmatch 'app\.mg4dash\.radiodash\.BridgeReceiver') { throw "récepteur du pont non ajouté au manifeste" }
foreach ($p in $perms) {
    if (-not $manifest.Contains('<uses-permission android:name="' + $p + '"/>')) { throw "droit $p non ajouté au manifeste" }
}
$manifest = $manifest.Replace('android:theme="@style/TransparentTheme"', 'android:theme="@style/RadioDashTheme"')
if (-not $manifest.Contains('android:theme="@style/RadioDashTheme"')) { throw "thème RadioDashTheme non appliqué au manifeste" }
[IO.File]::WriteAllText($manifestPath, $manifest)
Write-Host "Version Radio Dash : $version, pont $bridgeN"
New-Item -ItemType Directory -Force "$app\smali\app\mg4dash\radiodash" | Out-Null
Copy-Item -Force "$h\decoded\smali\app\mg4dash\radiodash\*.smali" "$app\smali\app\mg4dash\radiodash\"

# 4. Reconstruction + signature
New-Item -ItemType Directory -Force "$root\dist" | Out-Null
& $java -jar $Apktool b -o "$work\radio_unsigned.apk" $app
if ($LASTEXITCODE -ne 0) { throw "Échec apktool b" }
& "$($bt.FullName)\zipalign.exe" -f -p 4 "$work\radio_unsigned.apk" "$work\radio_aligned.apk"
& "$($bt.FullName)\apksigner.bat" sign --key "$KeyDir\platform.pk8" --cert "$KeyDir\platform.x509.pem" `
    --v1-signing-enabled true --v2-signing-enabled true --out "$root\dist\Radio_Dash_signed.apk" "$work\radio_aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "Échec de la signature" }
Write-Host "APK : dist\Radio_Dash_signed.apk"
