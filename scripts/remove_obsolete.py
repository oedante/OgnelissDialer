#!/usr/bin/env python3
"""Удаляет из папки проекта файлы, которых нет в архиве новой версии (06.12.2026, после 2.10.0).

Зачем. Архив, распакованный поверх старой папки, не убирает файлы, удалённые из
проекта, — они остаются и попадают в сборку. 23.10 так в сборку вернулась шторка
1.5.6 (ContactActionSheet.kt, RELEASE_NOTES_1.6.0.md); в 2.10.0 убран
call/CallAudioRoutes.kt. Скрипт сравнивает папку с архивом и удаляет лишнее.

Запуск из папки проекта, после распаковки архива поверх неё:
    python scripts\\remove_obsolete.py C:\\путь\\OgnelissDialer_2.10.0.zip
Сначала показывает список и спрашивает подтверждение.
    --list         только показать список
    --yes          удалить без вопроса
    --folder ПАПКА папка проекта, если скрипт лежит не в её scripts\\

Не трогает:
- то, что git не хранит (.gitignore из архива): build, .gradle, .idea,
  local.properties, keystore.properties, ключи подписи, apk/aab, журналы;
- docs/baseline — результаты замеров phone_check.ps1 (их нет в архиве);
- zip-архивы, .git, служебные файлы Windows и macOS.

Защита от ошибки: версия (versionName) в архиве и в папке должна совпадать.
Иначе архив не тот или ещё не распакован — и «лишними» оказались бы новые файлы.
"""
import argparse
import fnmatch
import os
import re
import stat
import sys
import zipfile

VERSION_FILE = "app/build.gradle.kts"
VERSION_RE = re.compile(r'versionName\s*=\s*"([^"]+)"')

# Не трогать никогда — даже если .gitignore в архиве нет или он изменится
KEEP_DIRS = [".git", ".gradle", ".idea", ".kotlin", "build", ".cxx", ".externalNativeBuild",
             "captures", "__pycache__"]
KEEP_FILES = ["local.properties", "keystore.properties", "*.jks", "*.keystore", "*.apk", "*.aab",
              "*.zip", "Thumbs.db", "desktop.ini", ".DS_Store"]
# Результаты замеров phone_check.ps1 (benchmarkData-*, tests-*, logcat-*, memory-*):
# пишутся на компьютере автора, в архив попадают не все
KEEP_PREFIXES = ["docs/baseline/"]


def key(path):
    """Ключ сравнения путей: на Windows регистр букв в именах файлов не различается."""
    p = path.replace("\\", "/")
    return p.casefold() if os.name == "nt" else p


class Keep:
    """Что не трогать: правила выше и строки .gitignore (без «!»-исключений — они
    только снимают игнорирование, а защищать лишнее безопасно)."""

    def __init__(self, gitignore):
        self.file_name = list(KEEP_FILES)    # имя файла на любом уровне
        self.dir_name = list(KEEP_DIRS)      # имя папки на любом уровне
        self.any_name = []                   # имя папки или файла на любом уровне
        self.anchored = []                   # путь от корня проекта
        for line in gitignore.splitlines():
            line = line.strip()
            if not line or line.startswith("#") or line.startswith("!"):
                continue
            only_dir = line.endswith("/")
            pattern = line.strip("/")
            if not pattern:
                continue
            if "/" in pattern or line.startswith("/"):
                self.anchored.append(pattern)
            elif only_dir:
                self.dir_name.append(pattern)
            else:
                self.any_name.append(pattern)

    @staticmethod
    def _match(name, patterns):
        return any(fnmatch.fnmatch(name, p) for p in patterns)

    def _prefixed(self, rel):
        k = key(rel)
        return any(k == key(p.rstrip("/")) or k.startswith(key(p)) for p in KEEP_PREFIXES)

    def dir(self, rel, name):
        return (self._match(name, self.dir_name) or self._match(name, self.any_name)
                or self._match(rel, self.anchored) or self._prefixed(rel))

    def file(self, rel, name):
        return (self._match(name, self.file_name) or self._match(name, self.any_name)
                or self._match(rel, self.anchored) or self._prefixed(rel))


def read_archive(path):
    """Файлы архива (пути от корня проекта), versionName и .gitignore из архива."""
    with zipfile.ZipFile(path) as z:
        names = [n.replace("\\", "/") for n in z.namelist()]
        files = [n for n in names if not n.endswith("/")]
        # Общую верхнюю папку срезаем: OgnelissDialer/ у git archive,
        # OgnelissDialer-master/ у «Download ZIP» на GitHub
        tops = {n.split("/", 1)[0] for n in names}
        prefix = ""
        if len(tops) == 1 and files and all("/" in n for n in files):
            prefix = tops.pop() + "/"
        originals = dict(zip(names, z.namelist()))

        def text(rel):
            name = prefix + rel
            if name not in originals:
                return None
            return z.read(originals[name]).decode("utf-8", "replace")

        build = text(VERSION_FILE)
        found = VERSION_RE.search(build) if build else None
        return ([n[len(prefix):] for n in files],
                found.group(1) if found else None,
                text(".gitignore") or "")


def folder_version(root):
    path = os.path.join(root, *VERSION_FILE.split("/"))
    if not os.path.isfile(path):
        return None, False
    with open(path, encoding="utf-8", errors="replace") as f:
        found = VERSION_RE.search(f.read())
    return (found.group(1) if found else None), True


def is_link(path):
    # Ссылки и точки соединения Windows не обходим: они ведут за пределы проекта
    junction = getattr(os.path, "isjunction", None)
    return os.path.islink(path) or (junction is not None and junction(path))


def scan(root, keep, skip):
    """Файлы папки (пути от корня, через «/»), кроме защищённых."""
    found = []
    for dirpath, dirnames, filenames in os.walk(root):
        rel_dir = os.path.relpath(dirpath, root).replace("\\", "/")
        rel_dir = "" if rel_dir == "." else rel_dir + "/"
        dirnames[:] = [d for d in dirnames
                       if not is_link(os.path.join(dirpath, d)) and not keep.dir(rel_dir + d, d)]
        for f in filenames:
            full = os.path.join(dirpath, f)
            rel = rel_dir + f
            if is_link(full) or keep.file(rel, f) or key(os.path.abspath(full)) in skip:
                continue
            found.append(rel)
    return found


def remove(root, rel):
    full = os.path.join(root, *rel.split("/"))
    try:
        os.remove(full)
    except PermissionError:
        # Файл «только для чтения» (бывает после распаковки на Windows)
        os.chmod(full, stat.S_IWRITE)
        os.remove(full)


def remove_empty_dirs(root, removed):
    """Папки, опустевшие после удаления, — вверх до корня проекта."""
    count = 0
    parents = {os.path.dirname(rel) for rel in removed}
    for rel_dir in sorted(parents, key=lambda d: d.count("/"), reverse=True):
        while rel_dir:
            full = os.path.join(root, *rel_dir.split("/"))
            if not os.path.isdir(full) or os.listdir(full):
                break
            os.rmdir(full)
            count += 1
            rel_dir = os.path.dirname(rel_dir)
    return count


def fail(text):
    print(text, file=sys.stderr)
    sys.exit(2)


def main():
    for stream in (sys.stdout, sys.stderr):
        # Консоль Windows со старой кодовой страницей не должна ронять скрипт на кириллице
        if hasattr(stream, "reconfigure"):
            stream.reconfigure(errors="replace")

    here = os.path.dirname(os.path.abspath(__file__))
    parser = argparse.ArgumentParser(
        description="Удаляет из папки проекта файлы, которых нет в архиве новой версии.")
    parser.add_argument("archive", help="zip-архив версии, распакованный в папку")
    parser.add_argument("--folder", default=os.path.dirname(here),
                        help="папка проекта (по умолчанию — над папкой scripts)")
    parser.add_argument("--list", action="store_true", help="только показать список")
    parser.add_argument("--yes", action="store_true", help="удалить без вопроса")
    args = parser.parse_args()

    root = os.path.abspath(args.folder)
    archive = os.path.abspath(args.archive)
    if not os.path.isfile(archive):
        fail(f"Нет файла архива: {archive}")
    try:
        files, version, gitignore = read_archive(archive)
    except zipfile.BadZipFile:
        fail(f"Это не zip-архив: {archive}")
    if version is None:
        fail(f"В архиве нет {VERSION_FILE} с versionName — это не архив Ogneliss Dialer.")

    local, exists = folder_version(root)
    if not exists:
        fail(f"В папке {root} нет {VERSION_FILE} — это не папка проекта.\n"
             f"Укажите её: --folder ПАПКА")
    if local != version:
        fail(f"В архиве версия {version}, а в папке — {local}. Ничего не удалено.\n"
             f"Нужен архив той версии, что распакована в папке: сначала распакуйте\n"
             f"новый архив поверх папки, затем запустите скрипт с ним.")

    keep = Keep(gitignore)
    in_archive = {key(p) for p in files}
    # Сам архив, если лежит в папке, и этот скрипт (его может не быть в архиве —
    # например, положили в scripts\ рядом с архивом 2.10.0) — не трогать
    present = scan(root, keep, skip={key(archive), key(os.path.abspath(__file__))})
    obsolete = sorted(p for p in present if key(p) not in in_archive)
    missing = [p for p in files if not os.path.isfile(os.path.join(root, *p.split("/")))]

    if missing:
        print(f"Внимание: в папке нет {len(missing)} файлов из архива — архив распакован не целиком?")
        for p in missing[:10]:
            print("   ", p.replace("/", os.sep))
        if len(missing) > 10:
            print(f"    … и ещё {len(missing) - 10}")
        print()

    if not obsolete:
        print(f"Устаревших файлов нет: папка совпадает с архивом {version}.")
        return 0

    print(f"Файлы, которых нет в архиве {version} ({len(obsolete)}):")
    for p in obsolete:
        print("   ", p.replace("/", os.sep))
    print()
    if args.list:
        return 0
    if not args.yes:
        try:
            answer = input("Удалить их? Введите «да» и Enter: ").strip().casefold()
        except EOFError:
            answer = ""
        if answer not in ("да", "д", "yes", "y"):
            print("Ничего не удалено.")
            return 1

    removed, failed = [], []
    for rel in obsolete:
        try:
            remove(root, rel)
            removed.append(rel)
        except OSError as e:
            failed.append((rel, e))
    dirs = remove_empty_dirs(root, removed)

    print(f"Удалено файлов: {len(removed)}" + (f", пустых папок: {dirs}" if dirs else "") + ".")
    if failed:
        print(f"Не удалось удалить ({len(failed)}) — закройте Android Studio и запустите ещё раз:",
              file=sys.stderr)
        for rel, e in failed:
            print("   ", rel.replace("/", os.sep), "—", e.strerror or e, file=sys.stderr)
        return 2
    return 0


if __name__ == "__main__":
    sys.exit(main())
