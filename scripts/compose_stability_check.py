#!/usr/bin/env python3
"""
СТАБИЛЬНОСТЬ COMPOSE — НЕ ХУЖЕ, ЧЕМ БЫЛО (2.9.13, техдолг, этап 1.5).

Аудит 28.11.2026: «метрики Compose включаются флагом — сделать их регулярными
и ронять сборку при деградации». Метрики пишет компилятор при
-Pcompose.metrics=true (блок composeCompiler в app/build.gradle.kts) в
app/build/compose_metrics/.

Что считаем (по итогам модуля, *-module.json):
  • неустойчивые классы — их параметры заставляют Compose перерисовывать
    экран без нужды;
  • перезапускаемые функции, которые нельзя пропустить;
  • неустойчивые аргументы в вызовах.

Порог — scripts/compose_stability_baseline.json. Стало больше — проверка
падает: новый неустойчивый класс в параметре экрана — повод разобраться
(@Immutable/@Stable, неизменяемые коллекции). Стало меньше — проверка
проходит и подсказывает опустить порог: так он только снижается.

Метрики пишутся только по файлам, которые компилятор собрал в этот раз: после
инкрементной сборки они неполные. В CI сборка всегда с нуля; у себя — с --rerun.

Запуск:
  ./gradlew :app:compileDebugKotlin -Pcompose.metrics=true --rerun
  python3 scripts/compose_stability_check.py            # сверить с порогом
  python3 scripts/compose_stability_check.py --update   # записать текущие цифры в порог
"""
import glob
import json
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
METRICS = os.path.join(ROOT, 'app', 'build', 'compose_metrics')
BASELINE = os.path.join(ROOT, 'scripts', 'compose_stability_baseline.json')


def count() -> dict:
    """
    Итоги модуля — *-module.json (полные: и лямбды, и закрытые функции).
    В *-composables.txt только именованные функции — там почти всё
    пропускаемое (strong skipping), а 499 непропускаемых живут в лямбдах.
    """
    # Только код приложения: при -Pcompose.metrics=true компилятор пишет метрики и
    # для тестов (папка debugUnitTest) — их составные функции в приложение не входят.
    # 2.9.13: первый прогон в CI сложил оба файла (84 + 19 неустойчивых классов).
    modules = [f for f in glob.glob(os.path.join(METRICS, '**', '*-module.json'), recursive=True)
               if 'test' not in os.path.relpath(f, METRICS).lower()]
    if not modules:
        print(f'Нет метрик в {METRICS}: сначала ./gradlew :app:compileDebugKotlin -Pcompose.metrics=true --rerun')
        sys.exit(2)
    total = {'unstable_classes': 0, 'restartable_not_skippable': 0, 'unstable_arguments': 0}
    for f in modules:
        m = json.load(open(f, encoding='utf-8'))
        total['unstable_classes'] += m['inferredUnstableClasses']
        total['restartable_not_skippable'] += m['restartableComposables'] - m['skippableComposables']
        total['unstable_arguments'] += m['knownUnstableArguments']
    total['unstable_classes'] -= room_generated()
    return total


def room_generated() -> int:
    """
    Неустойчивые классы, которые пишет Room (DAO_Impl), — не в счёт (2.9.27, техдолг, этап 6б).

    С 2.9.27 Room генерирует код на Kotlin (room.generateKotlin), и компилятор Compose
    видит его вместе с кодом приложения: +12 «неустойчивых классов» — реализации DAO.
    В параметры экранов они не попадают (экраны получают данные из репозиториев), и
    раньше, пока Room писал Java, в метрики не входили вовсе. Считаем их по *-classes.txt
    тех же метрик (без тестов) и вычитаем — порог остаётся порогом кода приложения.
    """
    n = 0
    for f in glob.glob(os.path.join(METRICS, '**', '*-classes.txt'), recursive=True):
        if 'test' in os.path.relpath(f, METRICS).lower():
            continue
        for line in open(f, encoding='utf-8'):
            parts = line.split()
            if len(parts) >= 3 and parts[0] == 'unstable' and parts[1] == 'class' and parts[2].endswith('Dao_Impl'):
                n += 1
    return n


def main() -> None:
    now = count()
    if '--update' in sys.argv:
        with open(BASELINE, 'w', encoding='utf-8') as f:
            json.dump(now, f, ensure_ascii=False, indent=2)
            f.write('\n')
        print(f'Порог записан: {now}')
        return
    base = json.load(open(BASELINE, encoding='utf-8'))
    worse = []
    for key, value in now.items():
        limit = base.get(key, 0)
        mark = 'больше порога' if value > limit else ('меньше порога — можно опустить (--update)' if value < limit else 'как было')
        print(f'{key}: {value} (порог {limit}) — {mark}')
        if value > limit:
            worse.append(key)
    if worse:
        print('\nСтабильность Compose ухудшилась. Списки — app/build/compose_metrics/*-classes.txt '
              'и *-composables.csv. Если так и задумано — python3 scripts/compose_stability_check.py --update.')
        sys.exit(1)


if __name__ == '__main__':
    main()
