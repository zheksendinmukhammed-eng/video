#!/usr/bin/env python3
"""Arena Legends MOBA — Telegram bot + Mini App.
Runs on GitHub Actions (public repo => free), long-polling bursts every 5 min.
Stdlib only. Env: TELEGRAM_BOT_TOKEN, GITHUB_TOKEN, REPO (own repo), GAME_REPO.
"""
import base64
import json
import os
import sys
import time
import urllib.request
import urllib.error

TOKEN = os.environ.get("TELEGRAM_BOT_TOKEN", "").strip()
GH_TOKEN = os.environ.get("GITHUB_TOKEN", "").strip()
REPO = os.environ.get("REPO") or os.environ.get("GITHUB_REPOSITORY") or "zheksendinmukhammed-eng/Telegramm-webapp"
GAME_REPO = os.environ.get("GAME_REPO", "zheksendinmukhammed-eng/video")
OWNER = REPO.split("/")[0]
SITE = os.environ.get("WEBAPP_URL", "https://%s.github.io/%s/" % (OWNER, REPO.split("/")[1]))
APK_PATH = "apk/ArenaLegends-v2.apk"
OFFSET_PATH = "bot/offset.txt"
API = "https://api.telegram.org/bot" + TOKEN
GHR = "https://api.github.com/repos/" + REPO
GHR_GAME = "https://api.github.com/repos/" + GAME_REPO


def die(msg):
    print("FATAL:", msg)
    return 1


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
        parts.append(('--%s\r\nContent-Disposition: form-data; name="%s"\r\n\r\n%s\r\n'
                      % (boundary, k, v)).encode())
    parts.append(('--%s\r\nContent-Disposition: form-data; name="document"; filename="%s"\r\n'
                  'Content-Type: application/vnd.android.package-archive\r\n\r\n' % (boundary, filename)).encode())
    parts.append(file_bytes)
    parts.append(('\r\n--%s--\r\n' % boundary).encode())
    body = b"".join(parts)
    req = urllib.request.Request(API + "/" + method, data=body, headers={
        "Content-Type": "multipart/form-data; boundary=" + boundary})
    with urllib.request.urlopen(req, timeout=120) as r:
        return json.loads(r.read().decode())


def gh_json(url):
    headers = {"Accept": "application/vnd.github+json", "User-Agent": "arena-bot"}
    if GH_TOKEN:
        headers["Authorization"] = "Bearer " + GH_TOKEN
    req = urllib.request.Request(url, headers=headers)
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            return json.loads(r.read().decode())
    except urllib.error.HTTPError as e:
        print("gh error", e.code, url)
        return None


def gh_contents(repo, path, ref="main"):
    d = gh_json("https://api.github.com/repos/" + repo + "/contents/" + path + "?ref=" + ref)
    if d and d.get("content"):
        try:
            return base64.b64decode(d["content"]), d.get("sha")
        except Exception:
            return None, None
    return None, None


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


def repo_stats():
    d = gh_json(GHR_GAME)
    if not d:
        return "Не смог получить данные репозитория игры."
    return ("📊 <b>{}</b>\nВидимость: {}\n⭐ Звёзды: {}\n👀 Форки: {}\nПоследний пуш: {}".format(
        d.get("full_name", GAME_REPO),
        "приватный" if d.get("private") else "публичный",
        d.get("stargazers_count", 0),
        d.get("forks_count", 0),
        (d.get("pushed_at", "") or "").replace("T", " ")[:16]))


MENU_TEXT = ("🎮 <b>Arena Legends MOBA</b>\n"
             "3D-MOBA в стиле Mobile Legends: 3 линии, 8 героев, лес с баффами,\n"
             "мультиплеер по Wi-Fi с другом (кооп / друг против друга / против ИИ)\n"
             "и консоль читов <code>#ZHDADMIN</code> для всех.\n\nВыбери действие:")


def menu_kb():
    return json.dumps({"inline_keyboard": [
        [{"text": "🚀 Открыть приложение", "web_app": {"url": SITE}}],
        [{"text": "📥 Скачать игру (APK)", "callback_data": "apk"}],
        [{"text": "📊 Статистика проекта", "callback_data": "stats"}],
        [{"text": "ℹ️ Как играть", "callback_data": "help"}],
    ]})


HELP = ("ℹ️ <b>Как играть</b>\n"
        "• Цель: разрушить вражескую базу\n"
        "• 3 линии, крипы каждые 30 сек, башни, лес с красным/синим баффом\n"
        "• 8 героев, 10 предметов, 15 уровней, ранги Бронза → Мифик\n"
        "• Мультиплеер по Wi-Fi: один создаёт игру, второй подключается по IP или скану сети\n"
        "• Консоль в чате игры: <code>#ZHDADMIN help</code> — деньги, уровень, слив золота, победа/поражение\n\n"
        "Управление: слева джойстик, справа АТАКА и 3 скилла, кнопка БАЗА — телепорт на фонтан.")


APK_FALLBACK_PATH = "MobileArena/ArenaLegends-v2.apk"
APK_FALLBACK_REF = os.environ.get("APK_REF", "vibe/arena-legends-moba-7239db")
APK_FALLBACK_URL = "https://github.com/%s/raw/refs/heads/%s/%s" % (GAME_REPO, APK_FALLBACK_REF, APK_FALLBACK_PATH)


def send_apk(chat):
    apk, _ = gh_contents(REPO, APK_PATH)
    src = "own"
    if not apk:
        apk, _ = gh_contents(GAME_REPO, APK_FALLBACK_PATH, APK_FALLBACK_REF)
        src = "fallback"
    if not apk:
        tg("sendMessage", chat_id=chat, parse_mode="HTML", text=(
            "📥 APK лежит здесь:\n<a href=\"%s\">Скачать ArenaLegends-v2.apk</a>" % APK_FALLBACK_URL))
        return
    try:
        tg_multipart("sendDocument", apk, "ArenaLegends-v2.apk", chat_id=str(chat),
                     caption="🎮 Arena Legends MOBA v2 — 3D-графика, 8 героев, мультиплеер. Устанавливай и зови друга!")
    except Exception as e:
        print("sendDocument failed:", e, "src:", src)
        tg("sendMessage", chat_id=chat, parse_mode="HTML", text=(
            "Ошибка отправки файла. Скачай напрямую:\n<a href=\"%s\">APK</a>" % APK_FALLBACK_URL))


def handle(msg):
    chat = msg["chat"]["id"]
    text = (msg.get("text") or "").strip()
    name = msg.get("from", {}).get("first_name", "друг")
    low = text.lower()

    if low.startswith("/start") or low.startswith("/menu"):
        tg("sendMessage", chat_id=chat, parse_mode="HTML",
           text=MENU_TEXT.replace("друг", name) if name else MENU_TEXT,
           reply_markup=menu_kb())
    elif low.startswith("/app"):
        tg("sendMessage", chat_id=chat, parse_mode="HTML",
           text="🚀 <b>Приложение игры</b>\nЖми кнопку ниже — откроется мини-приложение прямо в Telegram.",
           reply_markup=json.dumps({"inline_keyboard": [
               [{"text": "🚀 Открыть", "web_app": {"url": SITE}}]]}))
    elif low.startswith("/apk"):
        send_apk(chat)
    elif low.startswith("/stats"):
        tg("sendMessage", chat_id=chat, parse_mode="HTML", text=repo_stats())
    elif low.startswith("/help"):
        tg("sendMessage", chat_id=chat, parse_mode="HTML", text=HELP)
    elif low.startswith("/id"):
        tg("sendMessage", chat_id=chat, text="Твой ID: %s" % msg.get("from", {}).get("id", "?"))
    elif text:
        tg("sendMessage", chat_id=chat, parse_mode="HTML",
           text="Не понял, %s. Жми /start — там все кнопки." % name)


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


def setup_bot():
    """Register commands + attach the Mini App as the chat menu button."""
    try:
        tg("setMyCommands", commands=[
            {"command": "start", "description": "Меню"},
            {"command": "app", "description": "Открыть приложение"},
            {"command": "apk", "description": "Скачать игру"},
            {"command": "stats", "description": "Статистика"},
            {"command": "help", "description": "Как играть"},
            {"command": "id", "description": "Мой Telegram ID"},
        ])
    except Exception as e:
        print("setMyCommands failed:", e)
    try:
        tg("setChatMenuButton", menu_button={
            "type": "web_app", "text": "🎮 Игра", "web_app": {"url": SITE}})
    except Exception as e:
        print("setChatMenuButton failed:", e)


def main():
    if not TOKEN or "PUT" in TOKEN.upper():
        return die("TELEGRAM_BOT_TOKEN secret is not set. Add it in Settings -> Secrets and variables -> Actions.")
    offset, sha = 0, None
    raw, osha = gh_contents(REPO, OFFSET_PATH)
    if raw is not None:
        sha = osha
        try:
            offset = int(raw.decode().strip())
        except Exception:
            offset = 0
    me = tg("getMe")
    print("bot:", me["result"]["username"])
    setup_bot()
    deadline = time.time() + 45
    max_offset = offset
    processed = 0
    while time.time() < deadline:
        try:
            r = tg("getUpdates", offset=max_offset + 1 if max_offset else 0, timeout=10,
                   allowed_updates=["message", "callback_query"])
        except urllib.error.URLError as e:
            print("poll error:", e)
            time.sleep(2)
            continue
        updates = r.get("result", [])
        if not updates:
            time.sleep(1)
            continue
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
    return 0


if __name__ == "__main__":
    sys.exit(main())
