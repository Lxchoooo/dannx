#!/usr/bin/env python3
"""Genera los iconos de DannX desde el master del logo.

Fuente: assets/branding/logo-source.png (cuadrado, fondo negro).
Con --source <png> y --write-source se regenera ese master a 1024 px
desde un original de alta resolucion (p. ej. el render 4096x4096).

Estilo de marca: el monograma DX original en negro (#000000) sobre fondo
blanco (#FFFFFF), sin textura ni degradados. La silueta se obtiene
inundando el fondo oscuro desde el borde del master; los huecos abiertos
del monograma quedan en blanco.

Salidas:
- mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png (+ _round)
- drawable-xxxhdpi/ic_launcher_foreground.png (adaptativo, zona segura;
  el fondo blanco lo aporta el color ic_launcher_background)
- drawable-xxxhdpi/ic_launcher_monochrome.png (silueta para temas)
- drawable-nodpi/logo_mark.png (tile blanco con el DX negro para Acerca de)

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
MASTER_SIZE = 1024
DARK_LEVEL = 4  # fondo casi negro; con 8 la inundacion entra en un bisel del master y deja una rebaba

BLACK = (0, 0, 0)
WHITE = (255, 255, 255)

# El glifo ocupa ~49% del lienzo adaptativo (108dp): entra completo en la
# zona segura de 66dp con margen y se ve grande dentro de la mascara visible.
GLYPH_SAFE = 0.49
# Legacy/Acerca de: tile blanco al 90% con esquinas redondeadas y glifo al
# 60% del tile (~54% del lienzo).
BADGE_SCALE = 0.90
BADGE_GLYPH = 0.60


def square_centered(image: Image.Image) -> Image.Image:
    w, h = image.size
    side = min(w, h)
    left = (w - side) // 2
    top = (h - side) // 2
    return image.crop((left, top, left + side, top + side))


def build_silhouette(master: Image.Image) -> Image.Image:
    """Alpha (L) de la silueta del monograma, recortada a su contorno."""
    scale = master.width / 1024.0
    gray = ImageOps.grayscale(master)
    dark = gray.point(lambda v: 255 if v <= DARK_LEVEL else 0)
    exterior = dark.copy()
    ImageDraw.floodfill(exterior, (0, 0), 128)
    inside = exterior.point(lambda v: 0 if v == 128 else 255)

    # Borde suavizado para que el glifo escale limpio a cualquier tamano.
    smooth = inside.filter(ImageFilter.GaussianBlur(radius=1.0 * scale))
    alpha = smooth.point(
        [max(0, min(255, int(round((v - 64) * 2.0)))) for v in range(256)]
    )
    bbox = alpha.getbbox()
    if bbox is None:
        raise SystemExit("No se encontro la silueta del logo en el master")
    return alpha.crop(bbox)


def glyph_mask(silhouette: Image.Image, height: int) -> Image.Image:
    width = max(1, round(silhouette.width * height / silhouette.height))
    return silhouette.resize((width, height), Image.LANCZOS)


def glyph_rgba(silhouette: Image.Image, height: int, color=BLACK) -> Image.Image:
    mask = glyph_mask(silhouette, height)
    glyph = Image.new("RGBA", mask.size, (*color, 0))
    glyph.putalpha(mask)
    return glyph


def rounded_mask(size: int, radius_frac: float, work: int = 4) -> Image.Image:
    s = size * work
    mask = Image.new("L", (s, s), 0)
    ImageDraw.Draw(mask).rounded_rectangle(
        [0, 0, s - 1, s - 1], radius=round(s * radius_frac), fill=255
    )
    return mask.resize((size, size), Image.LANCZOS)


def circle_mask(size: int, work: int = 4) -> Image.Image:
    s = size * work
    mask = Image.new("L", (s, s), 0)
    ImageDraw.Draw(mask).ellipse([0, 0, s - 1, s - 1], fill=255)
    return mask.resize((size, size), Image.LANCZOS)


def badge_icon(
    silhouette: Image.Image,
    size: int,
    shape: str = "rounded",
    badge_scale: float = BADGE_SCALE,
    glyph_frac: float = BADGE_GLYPH,
) -> Image.Image:
    """Tile blanco (redondeado o circular) con el DX negro centrado."""
    work = 4
    s = size * work
    badge = round(s * badge_scale)
    mask = (
        circle_mask(badge, work)
        if shape == "circle"
        else rounded_mask(badge, 0.23, work)
    )
    tile = Image.new("RGBA", (badge, badge), (*WHITE, 255))
    layer = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    off = (s - badge) // 2
    layer.alpha_composite(tile, (off, off))
    # Recortar el cuadrado blanco a la forma del badge.
    alpha = Image.new("L", (s, s), 0)
    alpha.paste(mask, (off, off))
    layer.putalpha(ImageChops.multiply(layer.getchannel("A"), alpha))

    glyph = glyph_rgba(silhouette, round(badge * glyph_frac))
    layer.alpha_composite(
        glyph,
        ((s - glyph.width) // 2, (s - glyph.height) // 2),
    )
    return layer.resize((size, size), Image.LANCZOS)


def white_square_logo(silhouette: Image.Image, size: int) -> Image.Image:
    """Tile blanco completo (Acerca de lo recorta con esquinas redondeadas)."""
    square = Image.new("RGBA", (size, size), (*WHITE, 255))
    glyph = glyph_rgba(silhouette, round(size * 0.56))
    square.alpha_composite(
        glyph,
        ((size - glyph.width) // 2, (size - glyph.height) // 2),
    )
    return square


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--source", type=Path, default=MASTER)
    parser.add_argument("--write-source", action="store_true")
    args = parser.parse_args()

    source = square_centered(Image.open(args.source).convert("RGB"))
    if args.write_source:
        MASTER.parent.mkdir(parents=True, exist_ok=True)
        source.resize((MASTER_SIZE, MASTER_SIZE), Image.LANCZOS).save(
            MASTER, optimize=True
        )
        print(f"master -> {MASTER}")

    master = square_centered(Image.open(MASTER).convert("RGB")).resize(
        (MASTER_SIZE, MASTER_SIZE), Image.LANCZOS
    )
    silhouette = build_silhouette(master)

    # Legacy: fondo blanco con esquinas redondeadas (y circular para _round).
    for density, size in LEGACY.items():
        out_dir = RES / f"mipmap-{density}"
        out_dir.mkdir(parents=True, exist_ok=True)
        badge_icon(silhouette, size, "rounded").save(
            out_dir / "ic_launcher.png", optimize=True
        )
        badge_icon(silhouette, size, "circle").save(
            out_dir / "ic_launcher_round.png", optimize=True
        )
        print(f"legacy {density}: {size}px")

    drawable = RES / "drawable-xxxhdpi"
    drawable.mkdir(parents=True, exist_ok=True)

    # Adaptativo: el fondo blanco lo aporta ic_launcher_background; el
    # foreground es solo el DX negro dentro de la zona segura.
    glyph_h = round(ADAPTIVE * GLYPH_SAFE)
    glyph = glyph_rgba(silhouette, glyph_h)
    foreground = Image.new("RGBA", (ADAPTIVE, ADAPTIVE), (0, 0, 0, 0))
    offset = ((ADAPTIVE - glyph.width) // 2, (ADAPTIVE - glyph.height) // 2)
    foreground.alpha_composite(glyph, offset)
    foreground.save(drawable / "ic_launcher_foreground.png", optimize=True)
    print(f"adaptive foreground: {ADAPTIVE}px, glifo {glyph_h}px")

    # Monocromatico: misma silueta en blanco para que el tema la tinte.
    mono = glyph_rgba(silhouette, glyph_h, WHITE)
    monochrome = Image.new("RGBA", (ADAPTIVE, ADAPTIVE), (0, 0, 0, 0))
    monochrome.alpha_composite(mono, offset)
    monochrome.save(drawable / "ic_launcher_monochrome.png", optimize=True)
    print(f"adaptive monochrome: {ADAPTIVE}px silhouette")

    # Marca in-app (Acerca de): tile blanco con el DX negro.
    nodpi = RES / "drawable-nodpi"
    nodpi.mkdir(parents=True, exist_ok=True)
    white_square_logo(silhouette, ADAPTIVE).save(
        nodpi / "logo_mark.png", optimize=True
    )
    print(f"logo mark: {ADAPTIVE}px white tile")


if __name__ == "__main__":
    main()
