#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
# JDK 21, Android SDK 35, build-tools matching build-linux.sh.
# Native tests additionally need externally resolved Robolectric 4.x SDK35/JUnit dependencies.
: "${ANDROID_JAR:?Set path to SDK35 android.jar}"
: "${BT:?Set Android build-tools path}"
: "${JSON_JAR:?Set path to org.json JVM jar}"
export OUTPUT_DIR="${OUTPUT_DIR:-$PWD/build-release-test}"
bash tools/build-linux.sh
bash tools/test-protocol.sh
q="$(mktemp -d)"
trap 'rm -rf "$q"' EXIT
keytool -genkeypair -alias fixture -keyalg RSA -keysize 2048 -validity 2 -dname CN=localhost -storetype PKCS12 -keystore "$q/fixture.p12" -storepass test-fixture -keypass test-fixture >/dev/null 2>&1
javac -cp "$OUTPUT_DIR/classes:$JSON_JAR" -d "$q" tests/V0924NetworkFaultTest.java
java -cp "$q:$OUTPUT_DIR/classes:$JSON_JAR" app.lanpocket.remote.V0924NetworkFaultTest "$q/fixture.p12"
if [[ -z "${ROBOLECTRIC_CP:-}" || -z "${ROBOLECTRIC_DEP_DIR:-}" ]]; then
  echo "Native SDK35 regression skipped: set ROBOLECTRIC_CP and ROBOLECTRIC_DEP_DIR." >&2
  exit 0
fi
mkdir -p "$q/native/com/android/tools"
printf '%s\n' "android_merged_manifest=$OUTPUT_DIR/AndroidManifest.xml" "android_merged_resources=$PWD/app/src/main/res" "android_merged_assets=$PWD/app/src/main/assets" "android_resource_apk=$OUTPUT_DIR/resources.apk" "android_custom_package=app.lanpocket.remote.v3" > "$q/native/com/android/tools/test_config.properties"
cp="$ROBOLECTRIC_CP:$OUTPUT_DIR/classes:$PWD/vendor/zxing/core-3.5.3.jar"
tests=(V0924LampSmallNative V48NativeActivity V0924StatusNative V0915QueuedNative V0914BackgroundNative V43NativeLamp V47NativeRelease V0915AodLargeNative V0915ScanNative V0915ScanConfirmNative V092CompatibilityNative V0923ScanAspectNative V0910NetworkPoolNative V0910ModeNative V0911ModeLayoutNative V0912GlassNative V0913DeleteNative V0913GridNative V0914SkinNative V0915SettingsNative)
files=(); names=()
for t in "${tests[@]}"; do files+=("tests/$t.java"); names+=("app.lanpocket.remote.$t"); done
javac -encoding UTF-8 -cp "$cp" -d "$q/native" "${files[@]}" tests/V46NativeWarmth.java tests/V45NativeHold.java
java -Dduo.fixture.dir="$PWD/tests/fixtures" -Dduo.preview.dir="$q" -Drobolectric.offline=true -Drobolectric.dependency.dir="$ROBOLECTRIC_DEP_DIR" -cp "$q/native:$cp" org.junit.runner.JUnitCore "${names[@]}"
