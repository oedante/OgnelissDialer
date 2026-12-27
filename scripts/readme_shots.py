#!/usr/bin/env python3
"""
СНИМКИ ДЛЯ README НА GITHUB.

Вход:  app/build/gallery/readme_<язык>_<экран>.png — их рисует ReadmeShotsTest:
           ./gradlew testDebugUnitTest --tests '*ReadmeShotsTest*'
Выход: docs/readme/<язык>/<экран>.webp — ширина 540, скруглённые углы, тонкая рамка.

Рамка нужна обеим темам GitHub: светлый экран на белой странице и чёрный
на тёмной без неё сливаются с фоном. Углы прозрачные.

Папку со снимками можно назвать первым аргументом.
"""
import sys
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
WIDTH = 540
RADIUS = 34
BORDER = (128, 136, 150, 150)
SCALE = 4  # углы рисуются крупнее и уменьшаются: иначе края ступеньками


def frame(size):
    """Маска скругления и рамка по ней."""
    w, h = size[0] * SCALE, size[1] * SCALE
    box = (0, 0, w - 1, h - 1)
    mask = Image.new("L", (w, h), 0)
    ImageDraw.Draw(mask).rounded_rectangle(box, RADIUS * SCALE, fill=255)
    line = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    ImageDraw.Draw(line).rounded_rectangle(box, RADIUS * SCALE, outline=BORDER, width=2 * SCALE)
    return mask.resize(size, Image.LANCZOS), line.resize(size, Image.LANCZOS)


def main():
    source = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "app/build/gallery"
    shots = sorted(source.glob("readme_*.png"))
    if not shots:
        sys.exit(f"Снимков нет: {source} — сначала тест ReadmeShotsTest")
    total = 0
    for shot in shots:
        _, lang, name = shot.stem.split("_", 2)
        im = Image.open(shot).convert("RGB")
        im = im.resize((WIDTH, round(im.height * WIDTH / im.width)), Image.LANCZOS).convert("RGBA")
        mask, line = frame(im.size)
        im = Image.alpha_composite(im, line)
        im.putalpha(mask)
        out = ROOT / "docs/readme" / lang / f"{name}.webp"
        out.parent.mkdir(parents=True, exist_ok=True)
        im.save(out, "WEBP", quality=88, method=6)
        total += out.stat().st_size
    print(f"docs/readme: снимков {len(shots)}, {total // 1024} КБ")


if __name__ == "__main__":
    main()
