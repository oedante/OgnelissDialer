#!/usr/bin/env python3
"""
Значок в цветах «Малахита» (2.12.4) из сине-графитового исходника 1.5.5.

    python3 scripts/make_malachite_master.py    # store/source/icon_master_1024.png
    python3 scripts/make_icons.py               # значок всех размеров, Play, сайт
    python3 scripts/make_monochrome.py
    python3 scripts/make_section_icons.py       # значки «SMS» и «Контакты»
    python3 scripts/build_feature_graphic.py    # баннер Play

Владелец, 01.01.2027: «можно и логотип тогда изменить. Точнее цветовую схему логотипа».
Форма — та же до пикселя: меняются только четыре цвета.

  фон      #3A4450 → #075750   акцент «Малахита»
  трубка   #D3D8DC → #EAF7F2   светлая, с тем же мятным тоном
  лиса     #D3D8DC → #EAF7F2
  пламя    #CCAA6D → #E8BC6A   золото осталось: «Огнелисс» — огненная лиса, и на зелёном
                               тёплое пламя — самое заметное место; чуть ярче прежнего,
                               иначе рядом с насыщенным фоном оно серело

Пробовали ещё: фон #143F41 (на рабочем столе почти чёрный) и мятное пламя (лиса на нём не видна).

КАК. Исходник раскладывается на долю рисунка и его цвет, как в make_icons.py. Цвет рисунка —
точка на отрезке «трубка → пламя»; она переносится на отрезок новых цветов с той же долей,
поэтому сглаженные края лисы и пламени остаются сглаженными. Тёмная кайма по краю пламени
(её видно на увеличении исходника) уходит в золото.

Прежний значок — store/source/icon_master_graphite_1024.png. Вернуть его — скопировать на место
icon_master_1024.png и поставить прежние цвета там, где их сверяют скрипты.
"""

import sys
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / 'store' / 'source' / 'icon_master_graphite_1024.png'
OUT = ROOT / 'store' / 'source' / 'icon_master_1024.png'

OLD_BG = np.array([58, 68, 80], float)        # #3A4450
OLD_INK = np.array([211, 216, 220], float)    # #D3D8DC
OLD_GOLD = np.array([204, 170, 109], float)   # #CCAA6D
NOISE = 8.0

BG = (7, 87, 80)                              # #075750
INK = (234, 247, 242)                         # #EAF7F2
GOLD = (232, 188, 106)                        # #E8BC6A


def recolour(bg, ink, gold):
    P = np.asarray(Image.open(SRC).convert('RGB'), float)
    assert P.shape[:2] == (1024, 1024)
    D = P - OLD_BG
    best_a = np.zeros(P.shape[:2])
    best_r = np.full(P.shape[:2], np.inf)
    for c in (OLD_INK, OLD_GOLD):
        v = c - OLD_BG
        a = np.clip((D @ v) / (v @ v), 0, 1)
        r = np.linalg.norm(D - a[..., None] * v, axis=-1)
        take = r < best_r
        best_a[take], best_r[take] = a[take], r[take]
    dist = np.linalg.norm(D, axis=-1)
    alpha = np.where(best_r <= 12.0, best_a, np.clip((dist - NOISE) / (60.0 - NOISE), 0, 1))
    alpha[dist < NOISE] = 0.0
    alpha[alpha > 0.985] = 1.0
    colour = np.where(alpha[..., None] > 0, OLD_BG + D / np.maximum(alpha, 1e-6)[..., None], 0)
    # Доля золота: 0 — трубка и лиса, 1 — пламя
    v = OLD_GOLD - OLD_INK
    t = np.clip(((colour - OLD_INK) @ v) / (v @ v), 0, 1)[..., None]
    bg, ink, gold = (np.array(c, float) for c in (bg, ink, gold))
    new = ink + t * (gold - ink)
    out = alpha[..., None] * new + (1 - alpha[..., None]) * bg
    return Image.fromarray(np.uint8(np.round(np.clip(out, 0, 255))))


if __name__ == '__main__':
    # Проба других цветов: make_malachite_master.py файл.png фон трубка пламя (RRGGBB)
    if len(sys.argv) == 5:
        rgb = [tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) for h in sys.argv[2:]]
        recolour(*rgb).save(sys.argv[1])
    else:
        recolour(BG, INK, GOLD).save(OUT, optimize=True)
        print(f'исходник «Малахит»: {OUT.relative_to(ROOT)}')
