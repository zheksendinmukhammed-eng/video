#!/data/data/com.termux/files/usr/bin/bash
set -e

pkg update -y && pkg upgrade -y
pkg install -y python ffmpeg git
pip install edge-tts

echo ""
echo "Готово. Проверка установки:"
python3 -c "import edge_tts; print('edge-tts OK')"
ffmpeg -version | head -1
echo "Теперь: cd shorts-pipeline && python3 make_short.py scenarios/001_example.txt"
