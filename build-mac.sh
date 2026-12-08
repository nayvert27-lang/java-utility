#!/usr/bin/env bash
# Собирает "Mac Music Tagger.app" и установщик .dmg в target/dist с помощью jpackage.
#
#   ./build-mac.sh              # app + dmg для архитектуры этого Mac
#   ./build-mac.sh --app-only   # без .dmg
#   SKIP_TESTS=1 ./build-mac.sh
#
# Приложение содержит собственный урезанный Java-рантайм, поэтому пользователям Java устанавливать не нужно.
# jpackage собирает под архитектуру запустившего его JDK: для Apple Silicon используйте arm64 JDK,
# для сборок под Intel — x64 JDK (на Intel или под Rosetta, с -Djavafx.platform=mac).
set -euo pipefail
cd "$(dirname "$0")"

APP_NAME="Mac Music Tagger"
APP_VERSION="1.0.0"
MAIN_CLASS="com.mactagger.Launcher"
ICON="src/main/packaging/MacMusicTagger.icns"
# Определено через: jdeps --print-module-deps (плюс jdk.charsets для устаревших кодировок тегов)
MODULES="java.base,java.desktop,java.logging,java.prefs,java.scripting,java.xml,jdk.unsupported,jdk.charsets,jdk.jfr"

if [[ -z "${JAVA_HOME:-}" ]]; then
  JAVA_HOME="$(/usr/libexec/java_home -v 21 2>/dev/null || /usr/libexec/java_home -v 17+)"
fi
export JAVA_HOME
echo "Using JDK: $JAVA_HOME ($("$JAVA_HOME/bin/java" -version 2>&1 | head -1))"

MVN_ARGS=(-q clean package)
[[ "${SKIP_TESTS:-0}" == "1" ]] && MVN_ARGS+=(-DskipTests)
./mvnw "${MVN_ARGS[@]}"

INPUT="target/jpackage-input"
cp target/mac-music-tagger-*.jar "$INPUT/"
MAIN_JAR="$(basename target/mac-music-tagger-*.jar)"

DIST="target/dist"
rm -rf "$DIST"
mkdir -p "$DIST"

echo "Creating app image…"
"$JAVA_HOME/bin/jpackage" \
  --type app-image \
  --dest "$DIST" \
  --name "$APP_NAME" \
  --app-version "$APP_VERSION" \
  --vendor "Mac Music Tagger" \
  --description "Fast, modern audio tag editor" \
  --icon "$ICON" \
  --input "$INPUT" \
  --main-jar "$MAIN_JAR" \
  --main-class "$MAIN_CLASS" \
  --add-modules "$MODULES" \
  --jlink-options "--strip-debug --no-man-pages --no-header-files --strip-native-commands" \
  --java-options "-Xss2m" \
  --mac-package-identifier "com.mactagger.app" \
  --mac-package-name "$APP_NAME" \
  --mac-app-category "music"

if [[ "${1:-}" != "--app-only" ]]; then
  echo "Creating DMG…"
  "$JAVA_HOME/bin/jpackage" \
    --type dmg \
    --dest "$DIST" \
    --name "$APP_NAME" \
    --app-version "$APP_VERSION" \
    --app-image "$DIST/$APP_NAME.app"
fi

echo
echo "Done:"
ls -1 "$DIST"
