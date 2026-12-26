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

from PIL import Image, ImageDraw, ImageFilter, ImageOps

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

    def transparent_logo(size: int) -> Image.Image:
        """Logo con fondo transparente: el alpha sale de la luminancia.

        El master es cuero casi negro sobre negro puro, asi que el negro
        se vuelve transparente y el cuero/cromo quedan sólidos (rampa
        pronunciada + leve blur solo sobre el alpha para no serruchar).
        """
        small = master.resize((size, size), Image.LANCZOS)
        gray = ImageOps.grayscale(small)
        alpha = gray.point(lambda v: max(0, min(255, (v - 4) * 24)))
        alpha = alpha.filter(ImageFilter.GaussianBlur(radius=max(0.6, size / 176)))
        # Relleno cromado: la silueta cerrada lleva un gradiente claro y
        # el cuero va encima al 62%, para que el DX se lea sobre
        # cualquier wallpaper sin dejar de ser el logo original.
        # Radios proporcionales al tamaño: fijos, destruyen los
        # contadores a 48dp.
        def odd(value: float) -> int:
            n = max(1, round(value))
            return n if n % 2 == 1 else n + 1

        sil = gray.point(lambda v: max(0, min(255, (v - 4) * 10)))
        sil = sil.filter(ImageFilter.GaussianBlur(radius=max(1.0, size / 66)))
        close = odd(size / 38)
        sil = sil.filter(ImageFilter.MaxFilter(close)).filter(ImageFilter.MinFilter(close))
        sil = sil.point(lambda v: 255 if v > 80 else 0)
        grad = Image.new("RGBA", small.size, (0, 0, 0, 0))
        gd = ImageDraw.Draw(grad)
        for y in range(small.height):
            t = y / max(1, small.height - 1)
            c = tuple(int(a + (b - a) * t) for a, b in zip((248, 248, 250), (138, 138, 145)))
            gd.line([(0, y), (small.width, y)], fill=c + (255,))
        grad.putalpha(sil)
        rgba = small.convert("RGBA")
        rgba.putalpha(alpha.point(lambda v: v * 62 // 100))
        # Halo suave dilatado detras de la letra: mantiene la lectura
        # sobre wallpapers claros y oscuros por igual.
        halo_alpha = alpha.filter(ImageFilter.MaxFilter(odd(size / 29)))
        halo_alpha = halo_alpha.filter(ImageFilter.GaussianBlur(radius=max(0.5, size / 132)))
        halo_strength = min(1.0, size / 160)
        halo_alpha = halo_alpha.point(lambda v: int(v * 0.45 * halo_strength))
        halo = Image.new("RGBA", rgba.size, (255, 255, 255, 0))
        halo.putalpha(halo_alpha)
        canvas = Image.new("RGBA", rgba.size, (0, 0, 0, 0))
        canvas.alpha_composite(halo)
        canvas.alpha_composite(grad)
        canvas.alpha_composite(rgba)
        return canvas

    # Legacy: logo transparente a pantalla completa (centrado al 86%
    # para que la mascara del launcher no lo corte); el fondo lo aporta
    # el wallpaper del usuario a traves del adaptativo.
    for density, size in LEGACY.items():
        out_dir = RES / f"mipmap-{density}"
        out_dir.mkdir(parents=True, exist_ok=True)
        icon = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        logo_size = round(size * 0.86)
        logo_rgba = transparent_logo(logo_size)
        icon.alpha_composite(
            logo_rgba,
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

    # Misma imagen transparente como drawable común para usos dentro de
    # la app (p. ej. Acerca de): el ícono adaptativo no carga en Robolectric.
    nodpi = RES / "drawable-nodpi"
    nodpi.mkdir(parents=True, exist_ok=True)
    foreground.save(nodpi / "logo_mark.png", optimize=True)
    # La silueta monocromatica se deriva del logo RGB redimensionado.
    logo = master.resize((FOREGROUND_SIZE, FOREGROUND_SIZE), Image.LANCZOS)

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
