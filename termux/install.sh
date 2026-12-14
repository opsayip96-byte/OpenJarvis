#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail

cd "$(dirname "$0")"
echo "[JARVIS] Preparing Termux environment..."
pkg update -y
pkg install -y python termux-api
mkdir -p data
chmod 700 data
if [ ! -f .env ]; then
  cp .env.example .env
  chmod 600 .env
  echo "[JARVIS] Created local .env. AI is optional and disabled until configured."
fi
python -m py_compile jarvis.py
echo
echo "[JARVIS] Installation complete."
echo "Start with: python jarvis.py"
echo "For Android voice input, install the Termux:API Android app and grant microphone permission."
