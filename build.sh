#!/usr/bin/env bash
# Builds the plugin against a locally installed IntelliJ IDEA / PyCharm (no Gradle needed).
# Usage: ./build.sh [--install]
#   IDEA_APP     IDE bundle Contents dir  (default: ~/Applications/IntelliJ IDEA.app/Contents)
#   IDEA_CONFIG  IDE config dir           (default: ~/Library/Application Support/JetBrains/IntelliJIdea2026.3)
set -euo pipefail

cd "$(dirname "$0")"

IDEA_APP="${IDEA_APP:-$HOME/Applications/IntelliJ IDEA.app/Contents}"
IDEA_CONFIG="${IDEA_CONFIG:-$HOME/Library/Application Support/JetBrains/IntelliJIdea2026.3}"
JDK_BIN="$IDEA_APP/jbr/Contents/Home/bin"
PLUGIN_NAME="vscode-python-colors"

# The Python plugin is bundled in PyCharm and installed separately in IntelliJ IDEA.
python_dirs=()
for dir in "$IDEA_APP/plugins/python-ce" "$IDEA_APP/plugins/python" \
           "$IDEA_CONFIG/plugins/python-ce" "$IDEA_CONFIG/plugins/python"; do
    [[ -d "$dir" ]] && python_dirs+=("$dir")
done
if [[ ${#python_dirs[@]} -eq 0 ]]; then
    echo "Python plugin not found in $IDEA_APP/plugins or $IDEA_CONFIG/plugins" >&2
    exit 1
fi

rm -rf build
mkdir -p build/classes build/dist

find "$IDEA_APP/lib" "${python_dirs[@]}" -name '*.jar' | paste -sd: - > build/classpath.txt

"$JDK_BIN/javac" --release 21 -nowarn \
    -cp "$(cat build/classpath.txt)" \
    -d build/classes \
    $(find src -name '*.java')

cp -R resources/. build/classes/
(cd build/classes && zip -qr "../dist/$PLUGIN_NAME.jar" .)
echo "built build/dist/$PLUGIN_NAME.jar"

if [[ "${1:-}" == "--install" ]]; then
    target="$IDEA_CONFIG/plugins/$PLUGIN_NAME/lib"
    mkdir -p "$target"
    cp "build/dist/$PLUGIN_NAME.jar" "$target/"
    echo "installed to $target (restart the IDE)"
fi
