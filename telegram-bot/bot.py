#!/usr/bin/env python3
"""Arena Legends MOBA bot for Telegram. Runs on GitHub Actions (cron, long-polling bursts).
Stdlib only. Env: TELEGRAM_BOT_TOKEN, GITHUB_TOKEN, REPO (owner/name)."""
import base64
import io
import json
import os
import sys
import time
import urllib.request
import urllib.error

TOKEN = os.environ["TELEGRAM_BOT_TOKEN"].strip()
GH_TOKEN = os.environ.get("GITHUB_TOKEN", "").strip()
REPO = os.environ.get("REPO", "zheksendinmukhammed-eng/video")
APK_PATH = "MobileArena/ArenaLegends-v2.apk"
OFFSET_PATH = "telegram-bot/offset.txt"
API = "https://api.telegram.org/bot" + TOKEN
GHR = "https://api.github.com/repos/" + REPO


def tg(method, **data):
    body = json.dumps(data).encode()
    req = urllib.request.Request(API + "/" + method, data=body,
                                 headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=40) as r:
        return json.loads(r.read().decode())


def tg_multipart(method, file_bytes, filename, **fields):
    boundary = "----arena" + str(int(time.time() * 1000))
    parts = []
    for k, v in fields.items():
        parts.append(("--%s\r\nContent-Disposition: form-data; name=\"%s\"\r\n\r\n%s\r\n"
                      % (boundary, k, v)).encode())
    parts.append(("--%s\r\nContent-Disposition: form-data; name=\"document\"; filename=\"%s\"\r\n"
                  "Content-Type: application/vnd.android.package-archive\r\n\r\n" % (boundary, filename)).encode())
    parts.append(file_bytes)
    parts.append(("\r\n--%s--\r\n" % boundary).encode())
    body = b"".join(parts)
    req = urllib.request.Request(API + "/" + method, data=body, headers={
        "Content-Type": "multipart/form-data; boundary=" + boundary})
    with urllib.request.urlopen(req, timeout=120) as r:
        return json.loads(r.read().decode())


def gh_json(url):
    req = urllib.request.Request(url, headers={
        "Authorization": "Bearer " + GH_TOKEN,
        "Accept": "application/vnd.github+json",
        "User-Agent": "arena-bot"})
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            return json.loads(r.read().decode())
    except urllib.error.HTTPError as e:
        print("gh error", e.code, url)
        return None


def read_offset():
    d = gh_json(GHR + "/contents/" + OFFSET_PATH + "?ref=main")
    if d and d.get("content"):
        try:
            return int(base64.b64decode(d["content"]).decode().strip())
        except Exception:
            return 0
    return 0


def save_offset(offset, sha):
    if sha is None:
        return
    body = json.dumps({
        "message": "bot: advance update offset",
        "content": base64.b64encode(str(offset).encode()).decode(),
        "sha": sha,
        "branch": "main",
    }).encode()
    req = urllib.request.Request(GHR + "/contents/" + OFFSET_PATH, data=body, method="PUT", headers={
        "Authorization": "Bearer " + GH_TOKEN,
        "Accept": "application/vnd.github+json",
        "Content-Type": "application/json",
        "User-Agent": "arena-bot"})
    try:
        urllib.request.urlopen(req, timeout=30)
    except Exception as e:
        print("offset save failed:", e)


def fetch_apk():
    d = gh_json(GHR + "/contents/" + APK_PATH + "?ref=main")
    if d and d.get("content"):
        return base64.b64decode(d["content"])
    return None


def repo_stats():
    d = gh_json(GHR)
    if not d:
        return "Не смог получить данные репозитория."
    prs = gh_json(GHR + "/pulls?state=open&per_page=100")
    n = len(prs) if isinstance(prs, list) else 0
    return ("📊 <b>{}</b>\nВидимость: {}\nОткрытых PR: {}\nПоследний пуш: {}".format(
        d.get("full_name", REPO),
        "приватный" if d.get("private") else "публичный",
        n, (d.get("pushed_at", "") or "").replace("T", " ")[:16]))


def handle(msg):
    chat = msg["chat"]["id"]
    text = (msg.get("text") or "").strip()
    name = msg.get("from", {}).get("first_name", "друг")
    low = text.lower()

    def menu():
        tg("sendMessage", chat_id=chat, parse_mode="HTML", text=(
            "🎮 <b>Arena Legends MOBA</b>\nПривет, {}! Я бот твоей MOBA.\nВыбери действие:".format(name)),
           reply_markup=json.dumps({"inline_keyboard": [
               [{"text": "📥 Скачать игру (APK)", "callback_data": "apk"}],
               [{"text": "📊 Статистика репозитория", "callback_data": "stats"}],
               [{"text": "ℹ️ Как играть", "callback_data": "help"}],
           ]}))

    if low.startswith("/start") or low.startswith("/menu"):
        menu()
    elif low.startswith("/apk"):
        send_apk(chat)
    elif low.startswith("/stats"):
        tg("sendMessage", chat_id=chat, parse_mode="HTML", text=repo_stats())
    elif low.startswith("/help"):
        tg("sendMessage", chat_id=chat, parse_mode="HTML", text=HELP)
    elif text:
        tg("sendMessage", chat_id=chat, parse_mode="HTML", text=(
            "Не понял команду, {}. Жми /start — там кнопки.".format(name)))


HELP = ("ℹ️ <b>Как играть</b>\n"
        "• Цель: разрушить вражескую базу\n"
        "• 3 линии, крипы, башни, лес с баффами\n"
        "• 8 героев, 10 предметов, 15 уровней\n"
        "• Мультиплеер по Wi-Fi: хост + друг по IP\n"
        "• Консоль в чате игры: <code>#ZHDADMIN help</code>\n\n"
        "Управление: слева джойстик, справа АТАКА и 3 скилла, кнопка БАЗА — возврат на фонтан.")


def send_apk(chat):
    apk = fetch_apk()
    if not apk:
        tg("sendMessage", chat_id=chat, text="APK не найден в репозитории — скорее всего PR с v2 ещё не смержен.")
        return
    try:
        tg_multipart("sendDocument", apk, "ArenaLegends-v2.apk", chat_id=str(chat),
                     caption="🎮 Arena Legends MOBA v2 — 3D, 8 героев, мультиплеер. Устанавливай и играй!")
    except Exception as e:
        print("sendDocument failed:", e)
        tg("sendMessage", chat_id=chat, text="Ошибка отправки APK: " + str(e))


def handle_callback(cb):
    chat = cb["message"]["chat"]["id"]
    data = cb.get("data", "")
    try:
        tg("answerCallbackQuery", callback_query_id=cb["id"])
    except Exception:
        pass
    if data == "apk":
        send_apk(chat)
    elif data == "stats":
        tg("sendMessage", chat_id=chat, parse_mode="HTML", text=repo_stats())
    elif data == "help":
        tg("sendMessage", chat_id=chat, parse_mode="HTML", text=HELP)


def main():
    offset = read_offset()
    sha = None
    d = gh_json(GHR + "/contents/" + OFFSET_PATH + "?ref=main")
    if d:
        sha = d.get("sha")
    me = tg("getMe")
    print("bot:", me["result"]["username"])
    deadline = time.time() + 45
    max_offset = offset
    processed = 0
    while time.time() < deadline:
        try:
            r = tg("getUpdates", offset=max_offset + 1 if max_offset else 0, timeout=10,
                   allowed_updates=["message", "callback_query"])
        except urllib.error.URLError as e:
            print("poll error:", e)
            break
        updates = r.get("result", [])
        if not updates:
            break
        for u in updates:
            max_offset = max(max_offset, u["update_id"])
            try:
                if "message" in u:
                    handle(u["message"])
                elif "callback_query" in u:
                    handle_callback(u["callback_query"])
                processed += 1
            except Exception as e:
                print("handle failed:", e)
    if max_offset > offset:
        save_offset(max_offset, sha)
    print("processed:", processed, "offset:", max_offset)


if __name__ == "__main__":
    sys.exit(main())
