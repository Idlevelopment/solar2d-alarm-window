#!/usr/bin/env bash
# Builds dist/android.tgz: metadata.lua + corona.gradle + plugin.alarmWindow.jar.
# Compile-only classpath: android.jar and Corona.aar (Solar2D Native).
# Env overrides: JDK_BIN, ANDROID_JAR, CORONA_AAR.
set -euo pipefail
cd "$(dirname "$0")"

JDK_BIN="${JDK_BIN:-/c/Program Files/Unity/Hub/Editor/6000.5.10f1/Editor/Data/PlaybackEngines/AndroidPlayer/OpenJDK/bin}"
ANDROID_JAR="${ANDROID_JAR:-/c/Program Files/Unity/Hub/Editor/6000.5.10f1/Editor/Data/PlaybackEngines/AndroidPlayer/SDK/platforms/android-36/android.jar}"
CORONA_AAR="${CORONA_AAR:-/c/Program Files (x86)/Corona Labs/Corona/Native/Corona/android/lib/gradle/Corona.aar}"

rm -rf build dist && mkdir -p build/libs build/classes build/pkg dist

unzip -p "$CORONA_AAR" classes.jar > build/libs/corona.jar

"$JDK_BIN/javac" -nowarn -Xlint:-options -source 1.8 -target 1.8 \
  -bootclasspath "$ANDROID_JAR" -cp build/libs/corona.jar -d build/classes \
  src/android/plugin/alarmWindow/*.java

"$JDK_BIN/jar" cf build/pkg/plugin.alarmWindow.jar -C build/classes .
cp plugin/android/metadata.lua plugin/android/corona.gradle build/pkg/
tar --owner=0 --group=0 --numeric-owner -czf dist/android.tgz -C build/pkg metadata.lua corona.gradle plugin.alarmWindow.jar
tar -tzvf dist/android.tgz
