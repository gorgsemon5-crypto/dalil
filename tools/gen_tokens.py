#!/usr/bin/env python3
"""Generate the app's colour sources from DESIGN.md.

DESIGN.md is the single source of truth for the visual language. This script reads its YAML token block
and writes:

  android/app/src/main/res/values/colors.xml      the Android colours (one file, no duplicates)
  android/app/src/main/java/.../DalilPalette.kt   the same colours for Kotlin, compile-time constants

Run it after editing DESIGN.md:  python3 tools/gen_tokens.py
`DesignTokensTest` fails if the three files ever disagree, so drift is caught by the test run and not by
someone noticing a wrong blue on a phone.
"""
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DESIGN = ROOT / "DESIGN.md"
import sys

# DESIGN.md v2 (31 December 2026) writes its tokens as YAML frontmatter, not the fenced block this
# generator was written for. colors.xml and DalilPalette.kt are now edited together and kept in
# agreement by DalilTokensTest, so running this script would write the old palette over the new one.
if '```yaml' not in open(ROOT / "DESIGN.md", encoding="utf-8").read():
    sys.exit(
        "DESIGN.md uses the v2 frontmatter format. Do not run this generator: edit colors.xml and "
        "DalilPalette.kt together, and DalilTokensTest will keep them honest."
    )

COLORS_XML = ROOT / "android/app/src/main/res/values/colors.xml"
NIGHT_XML = ROOT / "android/app/src/main/res/values-night/colors.xml"
PALETTE_KT = ROOT / "android/app/src/main/java/com/youssefhossam/dalil/DalilPalette.kt"


def token_block(text: str) -> str:
    m = re.search(r"```yaml\n(.*?)```", text, re.S)
    if not m:
        sys.exit("DESIGN.md: no ```yaml token block found")
    return m.group(1)


def colours(block: str, section: str = "color") -> list[tuple[str, str, str]]:
    """(name, #RRGGBB or #AARRGGBB, the trailing comment) for every entry under `color:`."""
    out = []
    inside = False
    for line in block.splitlines():
        if re.match(r"^%s:\s*$" % section, line):
            inside = True
            continue
        if inside and line and not line.startswith(" "):
            break
        if not inside:
            continue
        m = re.match(r'^\s{2}([a-z0-9-]+):\s*"(#[0-9A-Fa-f]+)"\s*(?:#\s*(.*))?$', line)
        if m:
            out.append((m.group(1), m.group(2), (m.group(3) or "").strip()))
    return out


def xml_name(token: str) -> str:
    return "dalil_" + token.replace("-", "_")


def kotlin_name(token: str) -> str:
    return token.replace("-", "_").upper()


def main() -> None:
    block = token_block(DESIGN.read_text(encoding="utf-8"))
    tokens = colours(block)
    if not tokens:
        sys.exit("DESIGN.md: the color block is empty")

    lines = [
        '<?xml version="1.0" encoding="utf-8"?>',
        "<!-- GENERATED from DESIGN.md by tools/gen_tokens.py. Do not edit by hand. -->",
        "<resources>",
    ]
    for name, value, why in tokens:
        if why:
            lines.append(f"    <!-- {why} -->")
        lines.append(f'    <color name="{xml_name(name)}">{value}</color>')
    lines.append("</resources>")
    COLORS_XML.write_text("\n".join(lines) + "\n", encoding="utf-8")

    # The night values, same names, a separate resource folder: Android picks them by itself.
    night = colours(block, "color-night")
    if night:
        night_lines = [
            '<?xml version="1.0" encoding="utf-8"?>',
            "<!-- GENERATED from DESIGN.md by tools/gen_tokens.py. Do not edit by hand. -->",
            "<resources>",
        ]
        for name, value, why in night:
            if why:
                night_lines.append(f"    <!-- {why} -->")
            night_lines.append(f'    <color name="{xml_name(name)}">{value}</color>')
        night_lines.append("</resources>")
        NIGHT_XML.write_text("\n".join(night_lines) + "\n", encoding="utf-8")

    kt = [
        "package com.youssefhossam.dalil",
        "",
        "/**",
        " * GENERATED from DESIGN.md by tools/gen_tokens.py. Do not edit by hand.",
        " *",
        " * The same colours as res/values/colors.xml, as compile-time constants so drawing code does not need",
        " * a Context. `DesignTokensTest` keeps this file, colors.xml and DESIGN.md in agreement.",
        " */",
        "object DalilPalette {",
    ]
    for name, value, why in tokens:
        argb = value.upper()
        if why:
            kt.append(f"    /** {why} */")
        if len(argb) == 7:
            kt.append(f"    const val {kotlin_name(name)} = 0xFF{argb[1:]}.toInt()")
        else:  # #AARRGGBB
            kt.append(f"    const val {kotlin_name(name)} = 0x{argb[1:]}.toInt()")
    kt.append("}")
    PALETTE_KT.write_text("\n".join(kt) + "\n", encoding="utf-8")

    print(f"{len(tokens)} colours -> {COLORS_XML.relative_to(ROOT)} and {PALETTE_KT.relative_to(ROOT)}"
          + (f"; {len(night)} night colours -> {NIGHT_XML.relative_to(ROOT)}" if night else ""))


if __name__ == "__main__":
    main()
