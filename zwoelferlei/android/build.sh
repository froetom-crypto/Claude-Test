#!/bin/bash
# Baut zwoelferlei.apk ohne Gradle.
#   ANDROID_BUILD_TOOLS  Ordner mit aapt2, d8, zipalign, apksigner (Version 35; d8 aus 34 stürzt ab)
#   ANDROID_JAR          android.jar der Plattform 34
#   KEYSTORE             Signaturschlüssel (wird beim ersten Mal erzeugt; aufheben, nie einchecken!)
set -euo pipefail
cd "$(dirname "$0")"
BT=$ANDROID_BUILD_TOOLS; KS=${KEYSTORE:-$HOME/zwoelferlei.keystore}; OUT=${1:-zwoelferlei.apk}
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
mkdir "$T/assets" "$T/kl"; cp ../*.{html,css,js,woff2} "$T/assets/"
"$BT/aapt2" compile --dir res -o "$T/res.zip"
"$BT/aapt2" link -I "$ANDROID_JAR" --manifest AndroidManifest.xml -A "$T/assets" -o "$T/a.apk" "$T/res.zip"
javac -nowarn --release 11 -cp "$ANDROID_JAR" -d "$T/kl" src/de/zwoelferlei/*.java
"$BT/d8" --release --min-api 26 --lib "$ANDROID_JAR" --output "$T" $(find "$T/kl" -name '*.class')
(cd "$T" && zip -q a.apk classes.dex)
"$BT/zipalign" -f 4 "$T/a.apk" "$T/b.apk"
[ -f "$KS" ] || keytool -genkeypair -keystore "$KS" -storepass zwoelferlei -alias zwoelferlei -keyalg RSA -keysize 2048 -validity 10000 -dname CN=Zwoelferlei
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:zwoelferlei --out "$OUT" "$T/b.apk"
