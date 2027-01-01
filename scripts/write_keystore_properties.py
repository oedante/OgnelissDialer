#!/usr/bin/env python3
"""keystore.properties для подписи на GitHub (bundle.yml): путь к ключу — аргументом, пароли — из окружения.

Формат .properties читается в ISO-8859-1 и считает «\\» спецзнаком: обратная косая удваивается,
остальное вне ASCII пишется как \\uXXXX — пароль любой.
"""
import os
import sys


def esc(value: str) -> str:
    out = []
    for ch in value:
        if ch == '\\':
            out.append('\\\\')
        elif ord(ch) < 0x20 or ord(ch) > 0x7e:
            b = ch.encode('utf-16-be')
            out.extend('\\u%02x%02x' % (b[i], b[i + 1]) for i in range(0, len(b), 2))
        else:
            out.append(ch)
    text = ''.join(out)
    return '\\' + text if text.startswith(' ') else text


def main() -> None:
    with open('keystore.properties', 'w', encoding='ascii') as f:
        f.write('storeFile=%s\n' % esc(os.path.abspath(sys.argv[1])))
        for key, env in (('storePassword', 'KEYSTORE_PASSWORD'), ('keyAlias', 'KEY_ALIAS'), ('keyPassword', 'KEY_PASSWORD')):
            f.write('%s=%s\n' % (key, esc(os.environ[env])))


if __name__ == '__main__':
    main()
