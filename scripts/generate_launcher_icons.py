#!/usr/bin/env python3
"""Genera los iconos de DannX desde el master del logo.

Fuente: assets/branding/logo-source.png (cuadrado, fondo negro).
Con --source <png> y --write-source se regenera ese master a 1024 px
desde un original de alta resolucion (p. ej. el render 4096x4096).

Salidas:
- mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png (+ _round)
- drawable-xxxhdpi/ic_launcher_foreground.png (adaptativo, zona segura)
- drawable-xxxhdpi/ic_launcher_monochrome.png (silueta para temas)
- drawable-nodpi/logo_mark.png (misma imagen para usos dentro de la app)

Requiere Pillow: pip install pillow
"""
import argparse
from pathlib import Path

from PIL import Image, ImageFilter, ImageOps

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app" / "src" / "main" / "res"
MASTER = ROOT / "assets" / "branding" / "logo-source.png"

LEGACY = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
ADAPTIVE = 432
FOREGROUND_SIZE = 264  # ~61% de 432: el contenido entra en la zona segura de 66dp


def square_centered(image: Image.Image) -> Image.Image:
    w, h = image.size
    side = min(w, h)
    left = (w - side) // 2
    top = (h - side) // 2
    return image.crop((left, top, left + side, top + side))


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--source", type=Path, default=MASTER)
    parser.add_argument("--write-source", action="store_true")
    args = parser.parse_args()

    source = square_centered(Image.open(args.source).convert("RGB"))
    if args.write_source:
        MASTER.parent.mkdir(parents=True, exist_ok=True)
        source.resize((1024, 1024), Image.LANCZOS).save(MASTER, optimize=True)
        print(f"master -> {MASTER}")

    master = square_centered(Image.open(MASTER).convert("RGB"))

    for density, size in LEGACY.items():
        out_dir = RES / f"mipmap-{density}"
        out_dir.mkdir(parents=True, exist_ok=True)
        icon = master.resize((size, size), Image.LANCZOS)
        icon.save(out_dir / "ic_launcher.png", optimize=True)
        icon.save(out_dir / "ic_launcher_round.png", optimize=True)
        print(f"legacy {density}: {size}px")

    drawable = RES / "drawable-xxxhdpi"
    drawable.mkdir(parents=True, exist_ok=True)

    foreground = Image.new("RGB", (ADAPTIVE, ADAPTIVE), (0, 0, 0))
    logo = master.resize((FOREGROUND_SIZE, FOREGROUND_SIZE), Image.LANCZOS)
    offset = (ADAPTIVE - FOREGROUND_SIZE) // 2
    foreground.paste(logo, (offset, offset))
    foreground.save(drawable / "ic_launcher_foreground.png", optimize=True)

    # Misma imagen como drawable común para usos dentro de la app
    # (p. ej. Acerca de): el ícono adaptativo no carga en Robolectric.
    nodpi = RES / "drawable-nodpi"
    nodpi.mkdir(parents=True, exist_ok=True)
    foreground.save(nodpi / "logo_mark.png", optimize=True)

    # Silueta monocromatica: el cuero oscuro apenas se separa del fondo
    # negro, asi que el alpha sale del brillo del filo cromado, suavizado.
    gray = ImageOps.grayscale(logo)
    alpha = gray.point(lambda v: max(0, min(255, (v - 4) * 10)))
    alpha = alpha.filter(ImageFilter.GaussianBlur(radius=4))
    # Cierre morfológico: rellena los huecos de la textura del cuero.
    alpha = alpha.filter(ImageFilter.MaxFilter(7)).filter(ImageFilter.MinFilter(7))
    alpha = alpha.point(lambda v: 255 if v > 80 else 0)
    mono_logo = Image.new("RGBA", logo.size, (255, 255, 255, 0))
    mono_logo.putalpha(alpha)
    monochrome = Image.new("RGBA", (ADAPTIVE, ADAPTIVE), (0, 0, 0, 0))
    monochrome.alpha_composite(mono_logo, (offset, offset))
    monochrome.save(drawable / "ic_launcher_monochrome.png", optimize=True)
    print("adaptive monochrome: 432px silhouette")


if __name__ == "__main__":
    main()
