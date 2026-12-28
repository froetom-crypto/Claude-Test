#!/bin/bash
# Baut fundfunk.apk ohne Gradle.
#   ANDROID_BUILD_TOOLS  Ordner mit aapt2, d8, zipalign, apksigner (Version 35; d8 aus 34 stürzt ab)
#   ANDROID_JAR          android.jar der Plattform 34
#   KEYSTORE             Signaturschlüssel (wird beim ersten Mal erzeugt; aufheben, nie einchecken!)
set -euo pipefail
cd "$(dirname "$0")"
BT=$ANDROID_BUILD_TOOLS; KS=${KEYSTORE:-$HOME/fundfunk.keystore}; OUT=${1:-fundfunk.apk}
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
mkdir "$T/assets" "$T/kl"; cp ersatz.js ../../bildsuche/vendor/anthropic-sdk.js "$T/assets/"
# Dieselbe Seite wie das Artefakt; ersatz.js liefert, was dort claude.ai bereitstellt
python3 - "$T/assets/index.html" <<'PY'
import sys
s=open('../index.html').read(); assert s.count('</main>\n<script>')==1
open(sys.argv[1],'w').write(s.replace('</main>\n<script>','</main>\n<script src="ersatz.js"></script>\n<script>'))
PY
"$BT/aapt2" compile --dir res -o "$T/res.zip"
"$BT/aapt2" link -I "$ANDROID_JAR" --manifest AndroidManifest.xml -A "$T/assets" -o "$T/a.apk" "$T/res.zip"
javac -nowarn --release 11 -cp "$ANDROID_JAR" -d "$T/kl" src/de/fundfunk/*.java
"$BT/d8" --release --min-api 26 --lib "$ANDROID_JAR" --output "$T" $(find "$T/kl" -name '*.class')
(cd "$T" && zip -q a.apk classes.dex)
"$BT/zipalign" -f 4 "$T/a.apk" "$T/b.apk"
[ -f "$KS" ] || keytool -genkeypair -keystore "$KS" -storepass fundfunk -alias fundfunk -keyalg RSA -keysize 2048 -validity 10000 -dname CN=Fundfunk
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:fundfunk --out "$OUT" "$T/b.apk"
