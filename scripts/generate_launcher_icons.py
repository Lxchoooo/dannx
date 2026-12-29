#!/usr/bin/env python3
"""Genera los iconos de DannX desde el master del logo.

Fuente: assets/branding/logo-source.png (cuadrado, fondo negro).
Con --source <png> y --write-source se regenera ese master a 1024 px
desde un original de alta resolucion (p. ej. el render 4096x4096).

Estilo de marca (Material Expressive minimalista): silueta plana en
indigo profundo (#3A47BC) con el bisel interior en ambar Sol (#FFD166),
sin textura ni gradientes, sobre fondo transparente. El monocromatico
es la misma silueta plana para los iconos tematicos de Android 13+.

Salidas:
- mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png (+ _round)
- drawable-xxxhdpi/ic_launcher_foreground.png (adaptativo, zona segura)
- drawable-xxxhdpi/ic_launcher_monochrome.png (silueta para temas)
- drawable-nodpi/logo_mark.png (uso in-app, p. ej. Acerca de)

Requiere Pillow: pip install pillow
"""
import argparse
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageOps

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app" / "src" / "main" / "res"
MASTER = ROOT / "assets" / "branding" / "logo-source.png"

LEGACY = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
ADAPTIVE = 432
FOREGROUND_SIZE = 264  # ~61% de 432: el contenido entra en la zona segura de 66dp
MASTER_SIZE = 1024
DARK_LEVEL = 8  # <= 3% de luminancia: fondo negro o pliegues del cuero

BODY = (0x3A, 0x47, 0xBC)  # indigo profundo
BEVEL = (0xFF, 0xD1, 0x66)  # ambar Sol de la paleta de la app


def _clamp01(x: float) -> float:
    return 0.0 if x < 0.0 else 1.0 if x > 1.0 else x


def _smoothstep(x: float) -> float:
    x = _clamp01(x)
    return x * x * (3.0 - 2.0 * x)


def _u8(x: float) -> int:
    return max(0, min(255, int(round(x * 255.0))))


def _lut(fn) -> list[int]:
    return [_u8(fn(v / 255.0)) for v in range(256)]


def square_centered(image: Image.Image) -> Image.Image:
    w, h = image.size
    side = min(w, h)
    left = (w - side) // 2
    top = (h - side) // 2
    return image.crop((left, top, left + side, top + side))


def build_mark(master: Image.Image) -> tuple[Image.Image, Image.Image]:
    """Devuelve (logo RGBA con bisel, alpha de la silueta) al tamano master.

    La silueta sale de inundar el fondo oscuro desde el borde: todo lo
    que no es fondo (incluidos los pliegues oscuros internos del cuero)
    forma el monograma. El bisel es una banda geometrica uniforme junto
    al contorno, sin textura, que se sombrea con el ambar Sol.
    """
    scale = master.width / 1024.0
    gray = ImageOps.grayscale(master)
    dark = gray.point(lambda v: 255 if v <= DARK_LEVEL else 0)
    exterior = dark.copy()
    ImageDraw.floodfill(exterior, (0, 0), 128)
    inside = exterior.point(lambda v: 0 if v == 128 else 255)

    # Borde suavizado para que el glyph escale limpio a cualquier tamano.
    smooth = inside.filter(ImageFilter.GaussianBlur(radius=1.0 * scale))
    alpha = smooth.point([max(0, min(255, int(round((v - 64) * 2.0)))) for v in range(256)])

    # Bisel: banda junto al contorno (se apaga fuera de la silueta para
    # que al reescalar no aparezca halo ambar en los pixeles transparentes).
    near = inside.filter(ImageFilter.GaussianBlur(radius=13.0 * scale))
    band = near.point([_u8((0.95 - v / 255.0) * 2.1) for v in range(256)])
    band = band.point(_lut(_smoothstep))
    band = ImageChops.multiply(band, inside)
    rim = band.point([_u8(_smoothstep((_smoothstep(v / 255.0) - 0.20) / 0.55)) for v in range(256)])

    channels = [
        rim.point([round(b + (t - b) * v / 255.0) for v in range(256)])  # type: ignore[arg-type]
        for b, t in zip(BODY, BEVEL)
    ]
    rgba = Image.merge("RGBA", (*channels, alpha))
    return rgba, alpha


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--source", type=Path, default=MASTER)
    parser.add_argument("--write-source", action="store_true")
    args = parser.parse_args()

    source = square_centered(Image.open(args.source).convert("RGB"))
    if args.write_source:
        MASTER.parent.mkdir(parents=True, exist_ok=True)
        source.resize((MASTER_SIZE, MASTER_SIZE), Image.LANCZOS).save(MASTER, optimize=True)
        print(f"master -> {MASTER}")

    master = square_centered(Image.open(MASTER).convert("RGB")).resize(
        (MASTER_SIZE, MASTER_SIZE), Image.LANCZOS
    )
    mark, silhouette = build_mark(master)

    def transparent_logo(size: int) -> Image.Image:
        return mark.resize((size, size), Image.LANCZOS)

    # Legacy: logo transparente a pantalla completa (centrado al 86%
    # para que la mascara del launcher no lo corte); el fondo lo aporta
    # el wallpaper del usuario a traves del adaptativo.
    for density, size in LEGACY.items():
        out_dir = RES / f"mipmap-{density}"
        out_dir.mkdir(parents=True, exist_ok=True)
        icon = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        logo_size = round(size * 0.86)
        logo = transparent_logo(logo_size)
        icon.alpha_composite(
            logo,
            ((size - logo_size) // 2, (size - logo_size) // 2),
        )
        icon.save(out_dir / "ic_launcher.png", optimize=True)
        icon.save(out_dir / "ic_launcher_round.png", optimize=True)
        print(f"legacy {density}: {size}px")

    drawable = RES / "drawable-xxxhdpi"
    drawable.mkdir(parents=True, exist_ok=True)

    # Adaptativo: foreground transparente (el fondo lo pone el color del
    # recurso ic_launcher_background) con el logo en la zona segura.
    logo = transparent_logo(FOREGROUND_SIZE)
    foreground = Image.new("RGBA", (ADAPTIVE, ADAPTIVE), (0, 0, 0, 0))
    offset = (ADAPTIVE - FOREGROUND_SIZE) // 2
    foreground.alpha_composite(logo, (offset, offset))
    foreground.save(drawable / "ic_launcher_foreground.png", optimize=True)

    # Misma imagen transparente como drawable comun para usos dentro de
    # la app (p. ej. Acerca de): el icono adaptativo no carga en Robolectric.
    nodpi = RES / "drawable-nodpi"
    nodpi.mkdir(parents=True, exist_ok=True)
    foreground.save(nodpi / "logo_mark.png", optimize=True)
    print(f"adaptive foreground: {ADAPTIVE}px, logo al {round(FOREGROUND_SIZE / ADAPTIVE * 100)}%")

    # Silueta monocromatica: la misma forma plana, blanca y opaca, para
    # que el sistema la tinte segun el tema (iconos tematicos).
    mono_alpha = silhouette.resize((FOREGROUND_SIZE, FOREGROUND_SIZE), Image.LANCZOS)
    mono_logo = Image.new("RGBA", (FOREGROUND_SIZE, FOREGROUND_SIZE), (255, 255, 255, 0))
    mono_logo.putalpha(mono_alpha)
    monochrome = Image.new("RGBA", (ADAPTIVE, ADAPTIVE), (0, 0, 0, 0))
    monochrome.alpha_composite(mono_logo, (offset, offset))
    monochrome.save(drawable / "ic_launcher_monochrome.png", optimize=True)
    print("adaptive monochrome: 432px silhouette")


if __name__ == "__main__":
    main()
