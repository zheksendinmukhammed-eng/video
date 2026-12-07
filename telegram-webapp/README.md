# Telegramm-Webapp — бот + веб-приложение с играми для Telegram

Здесь живёт всё для Telegram-бота: сам бот, веб-приложение с играми (Telegram WebApp).

## Что внутри

- `index.html` — игровой хаб (Telegram WebApp): каталог игр, рекорды, инфо
- `games/arena.html` — **Арена Легенд**: мини-MOBA прямо в Telegram — волны врагов, вражеские башни и база, джойстик, 3 скилла (Взрыв / Рывок / Щит), уровни, рекорд
- `games/2048.html` — 2048 со свайпами и рекордом
- `games/snake.html` — Змейка со свайпами, ускорением и рекордом
- `bot/bot.py` — бот (чистый Python, без зависимостей): меню, выдача APK, статистика, кнопка вебаппа
- `apk/ArenaLegends-v2.apk` — полная MOBA на Android (3D, мультиплеер по Wi-Fi, читы #ZHDADMIN)
- `.github/workflows/telegram-bot.yml` — бот опрашивает Telegram каждые 5 минут (GitHub Actions, публичный репозиторий = бесплатно)

## Настройка — 2 шага (делается один раз)

### Шаг 1. Токен бота

1. Открой репозиторий → **Settings** → **Secrets and variables** → **Actions**
2. Нажми **New repository secret**
3. Name: `TELEGRAM_BOT_TOKEN`
4. Secret: токен от @BotFather (вида `1234567890:AAE...`)
5. Сохрани

### Шаг 2. Вебапп (GitHub Pages)

1. **Settings** → **Pages** (слева в разделе Code and automation)
2. **Source**: выбери **Deploy from a branch**
3. **Branch**: `main`, папка `/ (root)` → **Save**

Через минуту страница будет доступна по адресу:
**https://zheksendinmukhammed-eng.github.io/Telegramm-webapp/**

Открой бота → кнопка «🚀 Открыть приложение» или иконка меню слева от поля ввода — внутри игры.

## Проверка

- **Actions** → «Telegram bot (polling)» → Run workflow — запуск вручную, чтобы не ждать 5 минут
- В Telegram: `/start` — меню с кнопками; кнопка «🚀 Открыть приложение» и иконка меню слева от поля ввода открывают вебапп

## Команды бота

| Команда | Что делает |
|---|---|
| /start | Меню с кнопками |
| /app | Открыть вебапп |
| /apk | Прислать APK игры файлом |
| /stats | Статистика репозитория игры |
| /help | Как играть |
| /id | Твой Telegram ID |

## Ответ бота

Бот работает через GitHub Actions: опрос каждые 5 минут, значит ответ может занять до 5–6 минут. Это бесплатно и работает 24/7 без твоего участия.
