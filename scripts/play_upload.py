#!/usr/bin/env python3
"""
ОТПРАВКА БАНДЛА ВО ВНУТРЕННЕЕ ТЕСТИРОВАНИЕ GOOGLE PLAY (2.12.4, просьба владельца).

    play_upload.py next-code                     — versionCode для сборки: из кода, а занят — следующий
    play_upload.py notes файл.txt                — проверить «Что нового»: языки и длину
    play_upload.py upload файл.aab "название" файл.txt — загрузить и открыть внутренним тестировщикам

«Что нового» — store/whats_new_<версия>.txt, на всех языках (владелец, 01.01.2027: «в подписях
к внутреннему тестированию нужно использовать все языки как раньше»).

Канал — только internal, вписан в код: в рабочий выпуск отсюда ничего не уйдёт.

Без сторонних Actions и библиотек: ключ доступа к Play видит только этот файл. Вход — сервисный
аккаунт Google, JSON-ключ в переменной PLAY_SERVICE_ACCOUNT_JSON; подпись запроса делает openssl,
который есть на машинах GitHub. Как завести — docs/RELEASE_BUILD.md, «Сразу во внутреннее тестирование».
"""
import base64
import json
import os
import re
import subprocess
import sys
import tempfile
import time
import urllib.error
import urllib.parse
import urllib.request

PACKAGE = "com.ogneliss.dialer"
TRACK = "internal"
API = os.environ.get("PLAY_API_BASE", "https://androidpublisher.googleapis.com")
SCOPE = "https://www.googleapis.com/auth/androidpublisher"
NAME_MAX = 50  # предел длины названия выпуска в Play
NOTES_MAX = 500  # предел «Что нового» на одном языке
NOTES_LANGUAGES = 27  # столько языков у страницы в Play: меньше — кто-то прочтёт чужой текст

HINTS = {
    401: "ключ не подошёл: проверьте секрет PLAY_SERVICE_ACCOUNT_JSON — в нём должен быть весь файл JSON",
    403: "нет прав: сервисный аккаунт должен быть приглашён в Play Console с правом выпуска в тестовые каналы "
         "этого приложения, а в проекте Google Cloud — включён Google Play Android Developer API",
    404: f"Play не нашёл приложение {PACKAGE} для этого аккаунта",
}


def fail(text: str) -> None:
    print(f"::error::{text}")
    sys.exit(1)


def request(method: str, url: str, token: str = "", body: bytes | None = None, kind: str = "application/json") -> dict:
    headers = {"Content-Type": kind}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    req = urllib.request.Request(url, data=body, method=method, headers=headers)
    try:
        with urllib.request.urlopen(req, timeout=600) as answer:
            text = answer.read()
    except urllib.error.HTTPError as e:
        raw = e.read().decode("utf-8", "replace")
        try:
            found = json.loads(raw)
            error = found.get("error")
            reason = error.get("message") if isinstance(error, dict) else found.get("error_description") or error
        except ValueError:
            reason = raw[:300]
        raise PlayError(e.code, str(reason)) from None
    return json.loads(text) if text else {}


class PlayError(Exception):
    def __init__(self, code: int, reason: str):
        super().__init__(f"Google Play: {reason} (HTTP {code})" + (f". {HINTS[code]}" if code in HINTS else ""))


def release_notes(path: str) -> list[dict]:
    """«Что нового» из store/whats_new_<версия>.txt: <ru-RU> … </ru-RU>, как его вставляли в Play Console."""
    try:
        with open(path, encoding="utf-8") as f:
            text = f.read()
    except OSError:
        fail(f"Нет файла «Что нового»: {path}")
    notes = [{"language": m[1], "text": m[2].strip()} for m in re.finditer(r"<([A-Za-z-]+)>\n(.*?)\n</\1>", text, re.S)]
    # Незакрытый или перепутанный язык в разбор не попадает — ловим по числу открытых
    opened = re.findall(r"^<([A-Za-z-]+)>$", text, re.M)
    if sorted(opened) != sorted(n["language"] for n in notes) or len(set(opened)) != len(opened):
        fail(f"{path}: язык не закрыт или повторяется")
    if len(notes) < NOTES_LANGUAGES:
        fail(f"{path}: языков {len(notes)}, нужно {NOTES_LANGUAGES}")
    for n in notes:
        if not 0 < len(n["text"]) <= NOTES_MAX:
            fail(f"{path}: {n['language']} — {len(n['text'])} знаков, предел {NOTES_MAX}")
    return notes


def b64(data: bytes) -> str:
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode()


def sign(data: bytes, key_pem: str) -> bytes:
    fd, path = tempfile.mkstemp()
    try:
        os.fchmod(fd, 0o600)
        with os.fdopen(fd, "w") as f:
            f.write(key_pem)
        return subprocess.run(["openssl", "dgst", "-sha256", "-sign", path], input=data, capture_output=True, check=True).stdout
    finally:
        os.unlink(path)


def access_token() -> str:
    try:
        account = json.loads(os.environ.get("PLAY_SERVICE_ACCOUNT_JSON", ""))
        email, key, token_uri = account["client_email"], account["private_key"], account["token_uri"]
    except (ValueError, KeyError, TypeError):
        fail("PLAY_SERVICE_ACCOUNT_JSON — не ключ сервисного аккаунта: нужен весь файл JSON, от { до }")
    now = int(time.time())
    claim = {"iss": email, "scope": SCOPE, "aud": token_uri, "iat": now, "exp": now + 3600}
    head = b64(json.dumps({"alg": "RS256", "typ": "JWT"}).encode()) + "." + b64(json.dumps(claim).encode())
    jwt = head + "." + b64(sign(head.encode(), key))
    form = urllib.parse.urlencode({"grant_type": "urn:ietf:params:oauth:grant-type:jwt-bearer", "assertion": jwt}).encode()
    return request("POST", token_uri, body=form, kind="application/x-www-form-urlencoded")["access_token"]


class Edit:
    """Правка в Play: всё внутри неё не видно никому, пока не подтверждено; сорвалось — удаляется."""

    def __init__(self, token: str):
        self.token = token
        self.base = f"/androidpublisher/v3/applications/{PACKAGE}/edits"
        self.id = request("POST", API + self.base, token, b"{}")["id"]

    def call(self, method: str, path: str, data: dict | None = None) -> dict:
        body = json.dumps(data).encode() if data is not None else None
        return request(method, f"{API}{self.base}/{self.id}{path}", self.token, body)

    def used_codes(self) -> list[int]:
        bundles = [b["versionCode"] for b in self.call("GET", "/bundles").get("bundles", [])]
        apks = [a["versionCode"] for a in self.call("GET", "/apks").get("apks", [])]
        in_tracks = [
            int(code) for track in self.call("GET", "/tracks").get("tracks", [])
            for release in track.get("releases", []) for code in release.get("versionCodes", [])
        ]
        return bundles + apks + in_tracks

    def upload(self, path: str) -> int:
        with open(path, "rb") as f:
            body = f.read()
        url = f"{API}/upload{self.base}/{self.id}/bundles?uploadType=media"
        return request("POST", url, self.token, body, "application/octet-stream")["versionCode"]

    def drop(self) -> None:
        try:
            self.call("DELETE", "")
        except Exception as e:  # правка и сама истечёт; главная ошибка важнее
            print(f"Правка в Play не удалена: {e}")


def main() -> None:
    command = sys.argv[1] if len(sys.argv) > 1 else ""
    if command not in ("next-code", "notes", "upload") or len(sys.argv) < {"next-code": 2, "notes": 3, "upload": 5}[command]:
        fail("Команда: next-code, notes файл.txt или upload файл.aab название файл.txt")
    if command == "notes":
        print(f"«Что нового»: языков {len(release_notes(sys.argv[2]))}")
        return
    notes = release_notes(sys.argv[4]) if command == "upload" else []
    try:
        edit = Edit(access_token())
        try:
            if command == "next-code":
                # Номер из кода, пока он больше всех занятых; повторная сборка той же версии — следующий
                print(max(int(os.environ.get("CODE_IN_SOURCE", "0")), max(edit.used_codes(), default=0) + 1))
                edit.drop()
                return
            code = edit.upload(sys.argv[2])
            edit.call("PUT", f"/tracks/{TRACK}", {
                "track": TRACK,
                "releases": [{"name": sys.argv[3][:NAME_MAX], "versionCodes": [str(code)], "status": "completed",
                              "releaseNotes": notes}],
            })
            edit.call("POST", ":commit")
            print(f"Во внутреннем тестировании: сборка {code}")
        except Exception:
            edit.drop()
            raise
    except (PlayError, urllib.error.URLError) as e:
        fail(str(e))


if __name__ == "__main__":
    main()
