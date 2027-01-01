#!/usr/bin/env python3
"""Движение — только из Motion (2.12.4, docs/UI_STYLE.md, «Движение»).

Свой spring или tween на экране — ещё одна скорость и ещё один характер движения рядом с общими.
Проверяет и бесконечное движение без вопроса Motion.allowed, и активность, которая ставит экран мимо
setMotionContent: «Скорость анимаций» на ней не действовала бы.
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/java/com/ogneliss/dialer"
HOME = "ui/components/Motion.kt"
RAW = re.compile(
    r"(?<![\w.])(?:androidx\.compose\.animation\.core\.)?(?:tween|spring|infiniteRepeatable|repeatable|keyframes)\s*[(<]"
    r"|(?<![\w.])(?:fadeIn|fadeOut|expandVertically|shrinkVertically|expandHorizontally|shrinkHorizontally|scaleIn|scaleOut)\s*\("
    r"|(?<![\w.])(?:Crossfade|animateContentSize)\s*\(\s*\)"
)
ENDLESS = re.compile(r"rememberInfiniteTransition\s*\(")


def code(text: str) -> str:
    """Без комментариев и строк: номера строк на месте."""
    blank = lambda m: re.sub(r"[^\n]", " ", m.group(0))
    return re.sub(r'/\*.*?\*/|//[^\n]*|"(?:\\.|[^"\\\n])*"', blank, text, flags=re.S)


def main() -> int:
    bad = []
    for path in sorted(ROOT.rglob("*.kt")):
        name = path.relative_to(ROOT).as_posix()
        if name == HOME:
            continue
        text = code(path.read_text(encoding="utf-8"))
        for number, line in enumerate(text.split("\n"), 1):
            if RAW.search(line) and not line.startswith("import "):
                bad.append(f"{name}:{number}: своё движение — возьмите из Motion: {line.strip()[:80]}")
        if ENDLESS.search(text) and "Motion.allowed" not in text:
            bad.append(f"{name}: бесконечное движение не спрашивает Motion.allowed")
        if re.search(r"^ +setContent\s*[{(]", text, re.M) and not name.endswith("MotionScale.kt"):
            bad.append(f"{name}: setContent мимо «Скорости анимаций» — нужен setMotionContent")
    print("\n".join(bad) or "Движение: всё из Motion")
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
