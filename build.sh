#!/usr/bin/env bash
# Builds the plugin against a locally installed IntelliJ IDEA / PyCharm (no Gradle needed).
# Usage: ./build.sh [--install]
#   TARGET        linux | macos            (default: current OS)
#   IDEA_APP      IDE dir; on macOS the bundle's Contents dir
#                 (default: IntelliJ IDEA from Toolbox on Linux, ~/Applications/IntelliJ IDEA.app/Contents on macOS)
#   IDEA_CONFIG   IDE config dir           (default: IntelliJIdea2026.3 in the standard JetBrains location)
#   IDEA_PLUGINS  IDE user plugins dir     (default: derived from IDEA_CONFIG)
set -euo pipefail

cd "$(dirname "$0")"

case "$(uname -s)" in
    Darwin) HOST=macos ;;
    Linux) HOST=linux ;;
    *) HOST=unknown ;;
esac
TARGET="${TARGET:-$HOST}"

# Toolbox can keep apps in a custom folder, so ask its state file first.
toolbox_idea() {
    local data="${XDG_DATA_HOME:-$HOME/.local/share}/JetBrains/Toolbox" found=""
    if [[ -f "$data/state.json" ]]; then
        found="$(sed -n 's/.*"installLocation": *"\([^"]*\/intellij-idea[^"/]*\)".*/\1/p' "$data/state.json" | head -n 1)"
    fi
    echo "${found:-$data/apps/intellij-idea}"
}

case "$TARGET" in
    macos)
        IDEA_APP="${IDEA_APP:-$HOME/Applications/IntelliJ IDEA.app/Contents}"
        IDEA_CONFIG="${IDEA_CONFIG:-$HOME/Library/Application Support/JetBrains/IntelliJIdea2026.3}"
        IDEA_PLUGINS="${IDEA_PLUGINS:-$IDEA_CONFIG/plugins}"
        JDK_BIN="$IDEA_APP/jbr/Contents/Home/bin"
        ;;
    linux)
        IDEA_APP="${IDEA_APP:-$(toolbox_idea)}"
        IDEA_CONFIG="${IDEA_CONFIG:-${XDG_CONFIG_HOME:-$HOME/.config}/JetBrains/IntelliJIdea2026.3}"
        # On Linux user plugins live in the data dir, not in the config dir.
        IDEA_PLUGINS="${IDEA_PLUGINS:-${XDG_DATA_HOME:-$HOME/.local/share}/JetBrains/$(basename "$IDEA_CONFIG")}"
        JDK_BIN="$IDEA_APP/jbr/bin"
        ;;
    *)
        echo "Unsupported TARGET '$TARGET': use linux or macos" >&2
        exit 1
        ;;
esac

if [[ "$TARGET" != "$HOST" ]]; then
    echo "TARGET=$TARGET needs a $TARGET machine (this one is $HOST): the build runs the IDE's own JDK." >&2
    echo "The jar is the same for every OS, so a $HOST build works on $TARGET too." >&2
    exit 1
fi
if [[ ! -x "$JDK_BIN/javac" ]]; then
    echo "IDE not found in $IDEA_APP (no $JDK_BIN/javac), set IDEA_APP" >&2
    exit 1
fi

PLUGIN_NAME="vscode-python-colors"

# The Python plugin is bundled in PyCharm and installed separately in IntelliJ IDEA.
python_dirs=()
for dir in "$IDEA_APP/plugins/python-ce" "$IDEA_APP/plugins/python" \
           "$IDEA_PLUGINS/python-ce" "$IDEA_PLUGINS/python"; do
    [[ -d "$dir" ]] && python_dirs+=("$dir")
done
if [[ ${#python_dirs[@]} -eq 0 ]]; then
    echo "Python plugin not found in $IDEA_APP/plugins or $IDEA_PLUGINS" >&2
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
    target="$IDEA_PLUGINS/$PLUGIN_NAME/lib"
    mkdir -p "$target"
    cp "build/dist/$PLUGIN_NAME.jar" "$target/"
    echo "installed to $target (restart the IDE)"
fi
