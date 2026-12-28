#!/usr/bin/env bash
# Standalone APK build, no Maven, Gradle or vendor-specific build service.
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_JAR:?set ANDROID_JAR to platform 35 android.jar}"
: "${BT:?set BT to Android build-tools 35.0.0 directory}"
ZXING="$PWD/vendor/zxing/core-3.5.3.jar"
printf "%s  %s\n" "8d8064c1636fdaef7189dd9055c7d59950a8940a12f2293956446ec3c109fd82" "$ZXING" | sha256sum -c -
OUT="${OUTPUT_DIR:-$PWD/build-portable}"
mkdir -p "$OUT/classes" "$OUT/dex" "$OUT/res"
"$BT/aapt2" compile --dir app/src/main/res -o "$OUT/res.zip"
python3 -c 'import pathlib,sys; src=pathlib.Path("app/src/main/AndroidManifest.xml").read_text(); assert "<manifest " in src and " package=" not in src; pathlib.Path(sys.argv[1]).write_text(src.replace("<manifest ", "<manifest package=\"app.lanpocket.remote.v3\" ", 1))' "$OUT/AndroidManifest.xml"
"$BT/aapt2" link -I "$ANDROID_JAR" --manifest "$OUT/AndroidManifest.xml" -A app/src/main/assets -o "$OUT/resources.apk" "$OUT/res.zip"
javac_args=(-encoding UTF-8 -source 8 -target 8 -bootclasspath "$ANDROID_JAR:$BT/core-lambda-stubs.jar" -classpath "$ZXING" -d "$OUT/classes")
java -m jdk.compiler/com.sun.tools.javac.Main "${javac_args[@]}" $(find app/src/main/java -name '*.java')
java -m jdk.jartool/sun.tools.jar.Main cf "$OUT/appclasses.jar" -C "$OUT/classes" .
"$BT/d8" --min-api 26 --lib "$ANDROID_JAR" --output "$OUT/dex" "$OUT/appclasses.jar" "$ZXING"
cp "$OUT/resources.apk" "$OUT/unpacked.apk"
python3 - "$OUT" <<'PY'
import sys,zipfile,pathlib
p=pathlib.Path(sys.argv[1])
with zipfile.ZipFile(p/'unpacked.apk','a',compression=zipfile.ZIP_DEFLATED) as z: z.write(p/'dex'/'classes.dex','classes.dex')
PY
"$BT/zipalign" -f 4 "$OUT/unpacked.apk" "$OUT/aligned.apk"
cp "$OUT/aligned.apk" "$OUT/duolinks-Android-v0.91.5-unsigned.apk"
"$BT/zipalign" -c 4 "$OUT/duolinks-Android-v0.91.5-unsigned.apk"
"$BT/aapt" dump badging "$OUT/duolinks-Android-v0.91.5-unsigned.apk"
