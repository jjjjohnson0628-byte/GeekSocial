#!/bin/bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

if [[ -n "${JAVAFX_LIB:-}" ]]; then
  JFX_LIB="$JAVAFX_LIB"
elif [[ -d "$HOME/tools/javafx/javafx-sdk-25.0.2/lib" ]]; then
  JFX_LIB="$HOME/tools/javafx/javafx-sdk-25.0.2/lib"
elif [[ -d "javafx-sdk-25.0.2/lib" ]]; then
  JFX_LIB="javafx-sdk-25.0.2/lib"
else
  echo "JavaFX SDK not found. Set JAVAFX_LIB to the JavaFX lib directory."
  exit 1
fi

mkdir -p out/desktop
javac \
  --module-path "$JFX_LIB" \
  --add-modules javafx.controls,javafx.media,javafx.swing \
  -cp "lib/gson-2.10.1.jar:lib/webcam-capture-0.3.12.jar:lib/jna-5.13.0.jar:lib/bridj-0.7.0.jar:lib/slf4j-api-2.0.5.jar:lib/slf4j-nop-2.0.5.jar" \
  -d out/desktop \
  SocialApp.java NetworkClient.java PasswordHasher.java Validation.java

echo "Desktop build complete: out/desktop"
echo "JavaFX 25 requires JDK 23 or newer."
