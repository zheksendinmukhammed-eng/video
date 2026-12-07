# Shorts Pipeline

Конвейер создания YouTube Shorts на телефоне (Termux): сценарий → озвучка → видео с субтитрами.

Не нужно ничего монтировать руками. Один файл сценария — на выходе готовый вертикальный ролик 1080×1920 с голосом и субтитрами.

## Установка (Termux, один раз)

```bash
pkg update -y && pkg upgrade -y
pkg install -y python ffmpeg git
pip install edge-tts
```

Затем забери этот код:

```bash
git clone https://github.com/zheksendinmukhammed-eng/video
cd video/shorts-pipeline
```

(Если git попросит пароль — проще скачать ZIP через браузер: открыть репозиторий → Code → Download ZIP, распаковать в Termux командой `unzip video-main.zip`.)

## Создание ролика

1. Положи текст сценария в файл `scenarios/002_moya_tema.txt` (просто текст, одной простынёй, 60–90 слов ≈ 30–45 секунд).
2. Запусти:

```bash
python3 make_short.py scenarios/002_moya_tema.txt
```

3. Готовый ролик появится в `output/002_moya_tema.mp4` — открой и заливай в YouTube:

```bash
termux-open output/002_moya_tema.mp4
```

## Настройки (не обязательно)

Через переменные окружения:

```bash
SHORTS_VOICE=ru-RU-SvetlanaNeural   # голос
SHORTS_RATE=+8%                      # скорость речи
SHORTS_FONT_SIZE=58                  # размер субтитров
SHORTS_BG_C0=0x0b1020 SHORTS_BG_C1=0x2b3a67   # цвета фона (тёмный градиент)
python3 make_short.py scenarios/002_moya_tema.txt
```

Голоса, которые обычно работают:
- `ru-RU-SvetlanaNeural` — женский, русский (стоит по умолчанию)
- `ru-RU-DmitryNeural` — мужской, русский (периодически лежит на стороне Microsoft)
- `en-US-GuyNeural`, `en-US-JennyNeural` — английские

Список всех голосов: `edge-tts --list-voices`

## Если ошибка

- **`ConnectionClosedBeforeAudio ... 1006`** — сервис Microsoft временно отверг запрос. Повтори команду через минуту, попробуй другой голос или смени сеть (Wi-Fi ↔ мобильный интернет). Это не поломка у тебя.
- **`ffmpeg not found`** — выполни `pkg install ffmpeg`.
- **`TTS returned no audio`** — то же, что 1006: повтори или смени голос.
- Субтитры едут/не читаются — крути `SHORTS_FONT_SIZE` (45–70).

## Как это работает

- `make_short.py` читает сценарий, отправляет его в бесплатный TTS (edge-tts), получает звук и тайминги каждого слова.
- Из слов собираются короткие реплики-субтитры (до 24 знаков), чтобы читались на бегу.
- ffmpeg рисует анимированный градиентный фон 1080×1920, накладывает субтитры по таймингам и склеивает с голосом.

## Дорожная карта

- [ ] Фон из картинок/видео вместо градиента
- [ ] Пакетный режим: много сценариев → много роликов за ночь
- [ ] Автозагрузка в YouTube через API
