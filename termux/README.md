# JARVIS for Termux (Android)

A lightweight, phone-first JARVIS runtime. This edition runs directly in Termux and does not require Android Studio, Node.js, Rust, a desktop, or paid services.

## Included in this first working edition

- Offline command core: date/time, calculations, battery status, device info, notes, tasks, app launching, and web search.
- SQLite database stored locally in the project folder for notes, tasks, and conversation history.
- Optional Android speech input and text-to-speech through Termux:API.
- Optional OpenAI-compatible AI provider. Configure NVIDIA Nemotron, Groq, or another compatible endpoint yourself.
- Safe action model: no arbitrary shell execution from AI responses. Phone actions are handled by a small allowlist.
- No API key is included. No cloud service is called until you configure one.

## Install

Install **Termux** and **Termux:API** from F-Droid, open Termux, then run:

```bash
pkg update && pkg upgrade -y
pkg install -y git python termux-api
git clone https://github.com/opsayip96-byte/OpenJarvis.git
cd OpenJarvis/termux
bash install.sh
```

If you already cloned OpenJarvis, just run:

```bash
cd ~/OpenJarvis/termux
bash install.sh
```

## Start

```bash
python jarvis.py
```

Useful commands inside JARVIS:

- `help`
- `time`, `date`
- `battery`, `device`
- `note add Buy milk`, `notes`, `note delete 1`
- `task add Study German`, `tasks`, `task done 1`
- `open youtube`, `open settings`
- `search space telescopes`
- `voice` (requires Termux:API and Android microphone permission)
- `speak hello`
- `exit`

## Optional AI setup

Edit `.env` in this directory. Example for an OpenAI-compatible NVIDIA endpoint:

```ini
JARVIS_API_BASE=https://integrate.api.nvidia.com/v1
JARVIS_API_KEY=put_your_own_key_here
JARVIS_MODEL=nvidia/nemotron-3.5-super-120b-a12b
JARVIS_TEMPERATURE=0.6
JARVIS_MAX_TOKENS=700
JARVIS_TTS=1
```

Use the exact model ID enabled for your NVIDIA account. Never commit your real API key. The `.env` file is ignored by Git. To use another OpenAI-compatible provider, change the base URL, key, and model. Provider availability, quotas, and pricing are controlled by that provider.

Without AI credentials, the offline command core still works. General knowledge chat needs a configured AI endpoint.

## Data and privacy

Database: `data/jarvis.sqlite3`. Configuration: `.env`. Both are local to this folder. Do not share your database or API key. AI chat messages are sent to the endpoint you configure.

## Troubleshooting

- If voice input fails, confirm the Termux:API Android app is installed, grant microphone permission, and run `pkg install termux-api`.
- If speech output fails, install/select an Android text-to-speech engine. Text responses still work.
- If an Android command is unavailable, the assistant reports that Termux:API is missing instead of pretending it succeeded.
- Run `python -m unittest -v` to run the local core tests.

This is the Termux edition, separate from the repository's Android app/build components.