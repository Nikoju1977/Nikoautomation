#!/usr/bin/env bash
set -euo pipefail
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
javac --release 8 -d "$out" app/src/main/java/fr/studioniko/automation/ModelCatalog.java tests/java/ModelCatalogTest.java app/src/main/java/fr/studioniko/automation/BundledModel.java tests/java/BundledModelTest.java app/src/main/java/fr/studioniko/automation/ResourcePolicy.java tests/java/ResourcePolicyTest.java
java -cp "$out" fr.studioniko.automation.ModelCatalogTest
java -cp "$out" fr.studioniko.automation.BundledModelTest

java -cp "$out" fr.studioniko.automation.ResourcePolicyTest
javac --release 8 -d "$out" app/src/main/java/fr/studioniko/automation/FileInbox.java tests/java/FileInboxTest.java
java -cp "$out" fr.studioniko.automation.FileInboxTest

javac --release 8 -d "$out" app/src/main/java/fr/studioniko/automation/VideoPlan.java tests/java/VideoPlanTest.java
java -cp "$out" fr.studioniko.automation.VideoPlanTest

javac --release 8 -encoding UTF-8 -d "$out" app/src/main/java/fr/studioniko/automation/VoiceWav.java tests/java/VoiceWavTest.java
java -cp "$out" fr.studioniko.automation.VoiceWavTest

javac --release 8 -encoding UTF-8 -d "$out" app/src/main/java/fr/studioniko/automation/NetpbmImage.java tests/java/NetpbmImageTest.java
java -cp "$out" fr.studioniko.automation.NetpbmImageTest

javac --release 8 -encoding UTF-8 -d "$out" app/src/main/java/fr/studioniko/automation/ExtendedRaster.java tests/java/ExtendedRasterTest.java
java -cp "$out" fr.studioniko.automation.ExtendedRasterTest

javac --release 8 -encoding UTF-8 -d "$out" app/src/main/java/fr/studioniko/automation/VoiceSegments.java tests/java/VoiceSegmentsTest.java
java -cp "$out" fr.studioniko.automation.VoiceSegmentsTest

javac --release 8 -encoding UTF-8 -d "$out" app/src/main/java/fr/studioniko/automation/VoiceWav.java tests/java/VoiceLongWavTest.java
java -cp "$out" fr.studioniko.automation.VoiceLongWavTest

javac --release 8 -encoding UTF-8 -d "$out" app/src/main/java/fr/studioniko/automation/VoicePcm.java tests/java/VoicePcmTest.java
java -cp "$out" fr.studioniko.automation.VoicePcmTest

javac --release 8 -encoding UTF-8 -d "$out" app/src/main/java/fr/studioniko/automation/VoiceTimeline.java tests/java/VoiceTimelineTest.java
java -cp "$out" fr.studioniko.automation.VoiceTimelineTest

javac --release 8 -encoding UTF-8 -d "$out" app/src/main/java/fr/studioniko/automation/AudioFade.java tools/AudioFadeTest.java
java -cp "$out" fr.studioniko.automation.AudioFadeTest

# Shared JEPA/Qwen gate (Java 17 as in Android Gradle)
javac --release 17 -d "$out" app/src/main/java/fr/studioniko/automation/AiResourceLease.java tests/java/AiResourceLeaseTest.java
java -cp "$out" fr.studioniko.automation.AiResourceLeaseTest
# Original CRAFT non-destructive timeline contract.
javac --release 17 -encoding UTF-8 -d "$out" app/src/main/java/fr/studioniko/automation/CraftTimeline.java tests/java/CraftTimelineTest.java
java -cp "$out" fr.studioniko.automation.CraftTimelineTest
