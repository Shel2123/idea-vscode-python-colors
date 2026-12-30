# idea-vscode-python-colors

Python syntax colors in IntelliJ IDEA / PyCharm that match VS Code (Dark Modern + Pylance / Pyrefly).

It has two parts:

- **Plugin** — adds highlighting that IntelliJ does not have at all:
  type aliases, typing special forms, ALL_CAPS constants, module-level variables.
- **Color scheme** `VSCode Dark Python` — the [VSCode Theme](https://github.com/dinbtechit/vscode-theme)
  "VSCode Dark" scheme with Python colors aligned to VS Code and colors for the plugin's keys.

## What the plugin colors

| Code | Color |
|---|---|
| `type UserId = int` — alias name and every usage | type teal `#4EC9B0` |
| `UsersQuery = Annotated[str, Query()]`, `MaybeId = int \| None`, `X: TypeAlias = ...` | type teal |
| `Annotated`, `Optional`, `Literal`, `Any`, `Callable`, `Union`, `Self`, ... (from `typing` / `typing_extensions`, also `typing.X`) | type teal |
| `T = TypeVar("T")`, `UserId = NewType("UserId", int)` | type teal |
| `MAX_USERS`, `API_KEY` (ALL_CAPS, 2+ chars) | bold `#4FC1FF` |
| module-level variables, attributes, parameter usages | `#94DBFD` |
| `type` keyword in `type X = ...` | keyword blue `#569CD6` |
| `{user_id}` in route decorators and router prefixes: `@app.get("/users/{user_id}")`, `APIRouter(prefix="/users/{user_id}")` | keyword blue `#569CD6` |

Aliases are detected from syntax and imports, so they work even when reference resolution is delegated
to an external type engine (e.g. Pyrefly).

Every color can be changed in **Settings | Editor | Color Scheme | Python (VS Code extras)**.

## Install

Requires IntelliJ IDEA 2026.3+ with the Python plugin, or PyCharm 2026.3+.

1. Install the [VSCode Theme](https://plugins.jetbrains.com/plugin/19177-vscode-theme) plugin
   (it paints control-flow keywords, calls and class references).
2. Download `vscode-python-colors.jar` from [Releases](https://github.com/Shel2123/idea-vscode-python-colors/releases/latest)
   and install it: **Settings | Plugins | ⚙ | Install Plugin from Disk…**
3. Download `VSCode.Dark.Python.icls` from the same release (or `scheme/` in this repo) and import it:
   **Settings | Editor | Color Scheme | ⚙ | Import Scheme…**, then select it.
4. Restart the IDE.

Already using "VSCode Dark" and want to keep your own tweaks? Skip step 3 and run
`./apply-scheme.py` instead: it writes only the Python overrides into your scheme
(a `.bak` copy is kept next to it). Run it while the IDE is closed.

## Build from source

No Gradle: the plugin compiles against the jars of an installed IDE with its bundled JDK.

```bash
./build.sh             # -> build/dist/vscode-python-colors.jar
./build.sh --install   # also copies it into the IDE plugins folder
```

Or with [Task](https://taskfile.dev):

```bash
task build           # current OS
task build:linux     # or build:macos
task install         # build and install; also install:linux / install:macos
task scheme          # run apply-scheme.py
```

A platform task must run on that platform: it picks where the IDE, its JDK and plugins are.
The jar itself is the same for every OS.

Defaults are for IntelliJ IDEA 2026.3 (on Linux, the one installed by Toolbox). Point the build at another IDE
with `IDEA_APP` (IDE dir, on macOS the bundle's `Contents`), `IDEA_CONFIG` (config dir) and, if it is not in the
standard place, `IDEA_PLUGINS` (user plugins dir), for example:

```bash
IDEA_APP="/Applications/PyCharm.app/Contents" \
IDEA_CONFIG="$HOME/Library/Application Support/JetBrains/PyCharm2026.3" \
./build.sh --install
```

## Known limitations

- `fmt = str` is treated as a variable, not an alias: a bare builtin on the right side is ambiguous.
- An unused alias may flicker between the "unused" gray and teal: both are painted on the same layer.
- Only top-level `from typing import ...` / `import typing` statements are taken into account.

## License

MIT, see [LICENSE](LICENSE). The color scheme is derived from VSCode Theme by Dinesh Srinivasan
(BSD 2-Clause), see [NOTICE](NOTICE).
