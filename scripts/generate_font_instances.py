#!/usr/bin/env python3
"""Genera las instancias estaticas de Google Sans Flex para DannX.

Fuente: el TTF variable oficial de Google Fonts (OFL 1.1), proyecto
Google Sans Flex. Descarga:
  https://github.com/google/fonts/raw/main/ofl/googlesansflex/GoogleSansFlex%5BROND%2Copsz%2Cslnt%2Cwdth%2Cwght%5D.ttf

Uso:
  pip install fonttools
  pyftsubset GoogleSansFlex.ttf --output-file=variable-subset.ttf \
      --unicodes="U+0020-007E,U+00A0-00FF,U+0100-024F,U+1E00-1EFF,U+2000-206F,U+2190-21FF,U+2460-24FF" \
      --layout-features='*'
  python3 scripts/generate_font_instances.py variable-subset.ttf

Cada rol tipografico usa su propio corte optico y un ancho expandido
(heuristica de expressive-weather): display 118, headline 114,
titulo 110, cuerpo 104. Salida: app/src/main/res/font/*.ttf
"""
import sys
from pathlib import Path

from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "app" / "src" / "main" / "res" / "font"

# (archivo, wdth, opsz, wght)
INSTANCES = [
    ("google_sans_flex_display_regular.ttf", 118, 44, 400),
    ("google_sans_flex_display_medium.ttf", 118, 44, 500),
    ("google_sans_flex_headline_regular.ttf", 114, 28, 400),
    ("google_sans_flex_headline_medium.ttf", 114, 28, 500),
    ("google_sans_flex_title_regular.ttf", 110, 20, 400),
    ("google_sans_flex_title_medium.ttf", 110, 20, 500),
    ("google_sans_flex_title_bold.ttf", 110, 20, 700),
    ("google_sans_flex_body_regular.ttf", 104, 14, 400),
    ("google_sans_flex_body_medium.ttf", 104, 14, 500),
    ("google_sans_flex_body_bold.ttf", 104, 14, 700),
]


def main() -> None:
    if len(sys.argv) != 2:
        raise SystemExit("uso: generate_font_instances.py <variable.ttf>")
    source = Path(sys.argv[1])
    OUT.mkdir(parents=True, exist_ok=True)
    for filename, wdth, opsz, wght in INSTANCES:
        font = TTFont(source)
        instantiateVariableFont(
            font,
            {"wght": wght, "wdth": wdth, "opsz": opsz, "ROND": 100, "slnt": 0},
            inplace=True,
        )
        target = OUT / filename
        font.save(target)
        print(f"{filename}: wdth={wdth} opsz={opsz} wght={wght} -> {target.stat().st_size // 1024} KiB")


if __name__ == "__main__":
    main()
