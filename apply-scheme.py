#!/usr/bin/env python3
"""Aligns Python colors of the user's "VSCode Dark" scheme with VS Code Dark Modern.

Writes overrides into the user overlay scheme (only keys whose color differs from VS Code).
Keeps a .bak copy next to the scheme. Safe to run repeatedly.
Usage: ./apply-scheme.py [path/to/scheme.icls]
"""
import os
import shutil
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

if sys.platform == "darwin":
    CONFIG_ROOT = Path.home() / "Library/Application Support"
else:
    CONFIG_ROOT = Path(os.environ.get("XDG_CONFIG_HOME") or Path.home() / ".config")

IDEA_CONFIG = Path(os.environ.get("IDEA_CONFIG") or CONFIG_ROOT / "JetBrains/IntelliJIdea2026.3")
SCHEME = IDEA_CONFIG / "colors/_@user_VSCode Dark.icls"

# key -> (foreground, font_type) ; font_type: 0 plain, 1 bold, 2 italic
OVERRIDES = {
    # Docstrings are plain strings in VS Code (theme paints them teal on a background).
    "PY.DOC_COMMENT": ("CE9178", None),
    # PEP 695 type parameters (def f[T]) are type-colored in VS Code.
    "PY.TYPE_PARAMETER": ("4EC9B0", None),
    # f-string braces / conversion / format spec are keyword blue in VS Code.
    "PY.FSTRING_FRAGMENT_BRACES": ("569CD6", None),
    "PY.FSTRING_FRAGMENT_COLON": ("569CD6", None),
    "PY.FSTRING_FRAGMENT_TYPE_CONVERSION": ("569CD6", None),
    "PY.FSTRING_FORMAT_SPEC_NUMBER": ("569CD6", None),
    "PY.FSTRING_FORMAT_SPEC_SPECIAL_CHAR": ("569CD6", None),
    # Invalid escapes are red (invalid.illegal) in VS Code.
    "PY.INVALID_STRING_ESCAPE": ("F44747", None),
}

# Keys deliberately left to the theme: any override found in the scheme is removed.
KEEP_THEME = ("PY.STRING.B", "PY.DECORATOR")


def main() -> None:
    path = Path(sys.argv[1]) if len(sys.argv) > 1 else SCHEME
    tree = ET.parse(path)
    root = tree.getroot()
    attributes = root.find("attributes")
    if attributes is None:
        attributes = ET.SubElement(root, "attributes")

    backup = path.with_name(path.name + ".bak")
    if not backup.exists():
        shutil.copy2(path, backup)

    for key in KEEP_THEME:
        for old in attributes.findall(f"option[@name='{key}']"):
            attributes.remove(old)

    for key, (fg, font) in OVERRIDES.items():
        for old in attributes.findall(f"option[@name='{key}']"):
            attributes.remove(old)
        option = ET.SubElement(attributes, "option", name=key)
        value = ET.SubElement(option, "value")
        ET.SubElement(value, "option", name="FOREGROUND", value=fg)
        if font is not None:
            ET.SubElement(value, "option", name="FONT_TYPE", value=str(font))

    attributes[:] = sorted(attributes, key=lambda o: o.get("name", ""))
    ET.indent(tree, space="  ")
    tree.write(path, encoding="unicode")
    print(f"updated {path} ({len(OVERRIDES)} keys), backup: {backup}")


if __name__ == "__main__":
    main()
