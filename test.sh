#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
if [ -z "${JAVA_HOME:-}" ] && [ -d "$HOME/workspace/tools/jdk" ]; then JAVA_HOME="$HOME/workspace/tools/jdk"; fi
if [ -n "${JAVA_HOME:-}" ]; then export JAVA_HOME; export PATH="$JAVA_HOME/bin:$PATH"; fi
SDK="${ANDROID_SDK:-${ANDROID_HOME:-$HOME/workspace/tools/android-sdk}}"
ANDROID_JAR="$SDK/platforms/android-36/android.jar"
mkdir -p build/test-classes
javac -encoding UTF-8 -classpath "$ANDROID_JAR" -d build/test-classes \
  src/com/keyboard/lipi/Transliteration.java \
  src/com/keyboard/lipi/BanglaLayout.java \
  src/com/keyboard/lipi/Themes.java \
  src/com/keyboard/lipi/Prefs.java \
  src/com/keyboard/lipi/EnglishWords.java \
  src/com/keyboard/lipi/WordComposer.java \
  src/com/keyboard/lipi/SmartSuggest.java \
  src/com/keyboard/lipi/SuggestionStrip.java \
  src/com/keyboard/lipi/ShiftLogic.java \
  src/com/keyboard/lipi/KeyTouchLogic.java \
  src/com/keyboard/lipi/EmojiData.java \
  src/com/keyboard/lipi/EnterLogic.java \
  src/com/keyboard/lipi/SymbolAlternates.java \
  src/com/keyboard/lipi/ClipboardPins.java \
  src/com/keyboard/lipi/PopupGeometry.java \
  src/com/keyboard/lipi/EnglishAlternates.java \
  src/com/keyboard/lipi/EmojiSearch.java \
  src/com/keyboard/lipi/TextShortcuts.java \
  test/com/keyboard/lipi/EngineTest.java \
  test/com/keyboard/lipi/ComposerTest.java \
  test/com/keyboard/lipi/SmartTest.java \
  test/com/keyboard/lipi/StripTest.java \
  test/com/keyboard/lipi/PopupTest.java \
  test/com/keyboard/lipi/ImprovementsTest.java
java -cp build/test-classes com.keyboard.lipi.EngineTest
java -cp build/test-classes com.keyboard.lipi.ComposerTest
java -cp build/test-classes com.keyboard.lipi.SmartTest
java -cp build/test-classes com.keyboard.lipi.StripTest
java -cp build/test-classes com.keyboard.lipi.PopupTest
java -cp build/test-classes com.keyboard.lipi.ImprovementsTest
