#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${JSON_JAR:?set JSON_JAR to org.json:json:20250107 test-only jar}"
tmp="$(mktemp -d)"
java -m jdk.compiler/com.sun.tools.javac.Main -cp "$JSON_JAR" -d "$tmp" app/src/main/java/app/lanpocket/remote/UiLex.java app/src/main/java/app/lanpocket/remote/LanApi.java app/src/main/java/app/lanpocket/remote/BrightnessHold.java app/src/main/java/app/lanpocket/remote/HoldV45.java app/src/main/java/app/lanpocket/remote/ReferenceLight.java app/src/main/java/app/lanpocket/remote/Solar.java tests/V33SolarProtocolTest.java tests/V34WarmthTest.java app/src/main/java/app/lanpocket/remote/SensorDiagnostic.java tests/V34p2SensorDiagnosticTest.java tests/V35HoldTest.java tests/V35p1AodPositionTest.java tests/V35p1FusionTest.java app/src/main/java/app/lanpocket/remote/FeedbackLevel.java app/src/main/java/app/lanpocket/remote/Warmth.java app/src/main/java/app/lanpocket/remote/LampAppearance.java app/src/main/java/app/lanpocket/remote/LampActivityGate.java app/src/main/java/app/lanpocket/remote/LightRecovery.java tests/ProtocolTest.java app/src/main/java/app/lanpocket/remote/Wav.java tests/V2ProtocolTest.java app/src/main/java/app/lanpocket/remote/LightProtocol.java tests/V5LightTest.java tests/V7BrightnessTest.java app/src/main/java/app/lanpocket/remote/BrightnessGesture.java app/src/main/java/app/lanpocket/remote/LiveBrightness.java tests/V33p2BrightnessTest.java tests/V8RangeGestureTest.java app/src/main/java/app/lanpocket/remote/LightCadence.java tests/V9LightCadenceTest.java tests/V9LightStatusTest.java app/src/main/java/app/lanpocket/remote/Workbench.java app/src/main/java/app/lanpocket/remote/InstalledApps.java app/src/main/java/app/lanpocket/remote/DailyStats.java tests/V10WorkbenchTest.java tests/V37AppsTest.java tests/V39StatsTest.java tests/V41AppVoiceTest.java app/src/main/java/app/lanpocket/remote/AodPolicy.java tests/V10AodTest.java app/src/main/java/app/lanpocket/remote/VoiceTarget.java tests/V11VoiceTargetTest.java app/src/main/java/app/lanpocket/remote/PresenceClassifier.java app/src/main/java/app/lanpocket/remote/PresenceProtocol.java tests/V12PresenceTest.java tests/V39p1PresenceTest.java app/src/main/java/app/lanpocket/remote/SoundProfile.java tests/V13AodSoundTest.java app/src/main/java/app/lanpocket/remote/TileDragPlan.java app/src/main/java/app/lanpocket/remote/TileGrid.java tests/V13TileDragTest.java tests/V14CatalogueTest.java app/src/main/java/app/lanpocket/remote/GestureEngine.java tests/V35p3ShakeTest.java app/src/main/java/app/lanpocket/remote/Comfort.java tests/V15ComfortTest.java tests/V16CaptureTest.java app/src/main/java/app/lanpocket/remote/LayoutPolicy.java tests/V17LayoutKeyTest.java tests/V20WarmthFeedbackTest.java tests/V21LampAppearanceTest.java tests/V22LampActivityGateTest.java tests/V23LightRecoveryTest.java tests/V33p1AodIconTest.java tests/V23ButtonSizeTest.java tests/V24SpanGridTest.java app/src/main/java/app/lanpocket/remote/AodBrightness.java tests/V41p1AodBrightnessTest.java app/src/main/java/app/lanpocket/remote/StatsVisual.java tests/V42StatsVisualTest.java tests/V45HoldUiTest.java tests/V46WarmthAutoTest.java tests/V0903StatsTest.java app/src/main/java/app/lanpocket/remote/LightSyncIndicator.java tests/V0904SyncTest.java
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.ProtocolTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V2ProtocolTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V5LightTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V7BrightnessTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V8RangeGestureTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V9LightCadenceTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V9LightStatusTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V10WorkbenchTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V10AodTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V11VoiceTargetTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V12PresenceTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V13AodSoundTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V13TileDragTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V14CatalogueTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V35p3ShakeTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V15ComfortTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V16CaptureTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V17LayoutKeyTest

java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V20WarmthFeedbackTest

java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V21LampAppearanceTest

java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V22LampActivityGateTest

java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V23LightRecoveryTest

java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V23ButtonSizeTest

java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V24SpanGridTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V33SolarProtocolTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V33p1AodIconTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V33p2BrightnessTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V34WarmthTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V34p2SensorDiagnosticTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V35HoldTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V35p1AodPositionTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V35p1FusionTest

java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V37AppsTest

java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V39StatsTest

java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V39p1PresenceTest

java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V41AppVoiceTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V41p1AodBrightnessTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V42StatsVisualTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V45HoldUiTest
java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V46WarmthAutoTest

java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V0903StatsTest

java -cp "$JSON_JAR:$tmp" app.lanpocket.remote.V0904SyncTest
