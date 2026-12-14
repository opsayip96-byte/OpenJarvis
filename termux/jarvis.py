#!/usr/bin/env python3
"""JARVIS: offline-first Android assistant for Termux. Python standard library only."""
from __future__ import annotations

import ast
import json
import os
import re
import shlex
import sqlite3
import subprocess
import sys
import urllib.error
import urllib.parse
import urllib.request
import webbrowser
from datetime import datetime
from pathlib import Path
from typing import Optional

ROOT = Path(__file__).resolve().parent
DATA = ROOT / "data"
DB_PATH = DATA / "jarvis.sqlite3"
ENV_PATH = ROOT / ".env"

SYSTEM_PROMPT = (
    "You are JARVIS, a concise and helpful personal assistant running on Android via Termux. "
    "Be honest about capabilities. You cannot execute arbitrary shell commands. "
    "If asked to control the phone, tell the user to use a supported command such as "
    "battery, device, open <app>, or search <query>. Keep answers practical."
)


def load_env() -> None:
    if not ENV_PATH.exists():
        return
    for raw in ENV_PATH.read_text(encoding="utf-8").splitlines():
        line = raw.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        key, value = key.strip(), value.strip().strip('"').strip("'")
        if key and key not in os.environ:
            os.environ[key] = value


def db() -> sqlite3.Connection:
    DATA.mkdir(parents=True, exist_ok=True)
    conn = sqlite3.connect(DB_PATH)
    conn.row_factory = sqlite3.Row
    conn.execute("PRAGMA journal_mode=WAL")
    conn.executescript("""
        CREATE TABLE IF NOT EXISTS notes (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            body TEXT NOT NULL,
            created_at TEXT NOT NULL
        );
        CREATE TABLE IF NOT EXISTS tasks (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            body TEXT NOT NULL,
            done INTEGER NOT NULL DEFAULT 0,
            created_at TEXT NOT NULL
        );
        CREATE TABLE IF NOT EXISTS history (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            role TEXT NOT NULL,
            content TEXT NOT NULL,
            created_at TEXT NOT NULL
        );
    """)
    conn.commit()
    return conn


def now() -> str:
    return datetime.now().astimezone().strftime("%Y-%m-%d %H:%M:%S %Z")


def run_termux(args: list[str], timeout: int = 15) -> tuple[bool, str]:
    try:
        p = subprocess.run(args, capture_output=True, text=True, timeout=timeout, check=False)
        out = (p.stdout or p.stderr).strip()
        return p.returncode == 0, out
    except FileNotFoundError:
        return False, "Termux:API command not found. Install the Termux:API Android app and run: pkg install termux-api"
    except subprocess.TimeoutExpired:
        return False, "Android service timed out."


def speak(text: str) -> None:
    if os.getenv("JARVIS_TTS", "1").lower() in ("0", "false", "no"):
        return
    clean = re.sub(r"https?://\S+", "link", text)
    clean = clean[:1200]
    run_termux(["termux-tts-speak", clean], timeout=25)


def battery() -> str:
    ok, raw = run_termux(["termux-battery-status"])
    if not ok:
        return raw
    try:
        b = json.loads(raw)
        return (
            f"Battery: {b.get('percentage', 'unknown')}%, "
            f"status: {b.get('status', 'unknown')}, "
            f"health: {b.get('health', 'unknown')}, "
            f"temperature: {b.get('temperature', 'unknown')}°C, "
            f"plugged: {b.get('plugged', 'unknown')}."
        )
    except (json.JSONDecodeError, TypeError):
        return raw


def device() -> str:
    props = []
    for key in ("MODEL", "MANUFACTURER", "BRAND", "DEVICE", "RELEASE", "SDK"):
        value = os.getenv("ANDROID_" + key) or os.getenv("TERMUX_" + key)
        if value:
            props.append(f"{key.lower()}: {value}")
    try:
        import platform
        props.extend([f"Python: {platform.python_version()}", f"Architecture: {platform.machine()}"])
    except Exception:
        pass
    ok, raw = run_termux(["termux-telephony-deviceinfo"])
    if ok and raw:
        try:
            info = json.loads(raw)
            props.append("Telephony info: " + json.dumps(info, ensure_ascii=False))
        except json.JSONDecodeError:
            pass
    return "\n".join(props) if props else "Android/Termux device detected. Detailed device properties are not exposed by this session."


def add_note(body: str) -> str:
    if not body.strip():
        return "Usage: note add <text>"
    with db() as conn:
        cur = conn.execute("INSERT INTO notes(body, created_at) VALUES(?, ?)", (body.strip(), now()))
        return f"Saved note #{cur.lastrowid}."


def list_notes() -> str:
    with db() as conn:
        rows = conn.execute("SELECT id, body, created_at FROM notes ORDER BY id DESC LIMIT 30").fetchall()
    if not rows:
        return "Your vault is empty. Add one with: note add <text>"
    return "\n".join(f"#{r['id']}  {r['body']}  ({r['created_at']})" for r in rows)


def delete_note(note_id: str) -> str:
    if not note_id.isdigit():
        return "Usage: note delete <number>"
    with db() as conn:
        cur = conn.execute("DELETE FROM notes WHERE id=?", (int(note_id),))
        return "Note deleted." if cur.rowcount else "I couldn't find that note."


def add_task(body: str) -> str:
    if not body.strip():
        return "Usage: task add <text>"
    with db() as conn:
        cur = conn.execute("INSERT INTO tasks(body, created_at) VALUES(?, ?)", (body.strip(), now()))
        return f"Task #{cur.lastrowid} added."


def list_tasks() -> str:
    with db() as conn:
        rows = conn.execute("SELECT id, body, done FROM tasks ORDER BY done, id DESC LIMIT 40").fetchall()
    if not rows:
        return "No tasks yet. Add one with: task add <text>"
    return "\n".join(f"[{'x' if r['done'] else ' '}] #{r['id']} {r['body']}" for r in rows)


def finish_task(task_id: str) -> str:
    if not task_id.isdigit():
        return "Usage: task done <number>"
    with db() as conn:
        cur = conn.execute("UPDATE tasks SET done=1 WHERE id=?", (int(task_id),))
        return "Task completed." if cur.rowcount else "I couldn't find that task."


def calculate(expression: str) -> str:
    """Evaluate only numeric arithmetic; never eval arbitrary Python."""
    try:
        tree = ast.parse(expression, mode="eval")
        allowed = (ast.Expression, ast.BinOp, ast.UnaryOp, ast.Constant,
                   ast.Add, ast.Sub, ast.Mult, ast.Div, ast.FloorDiv, ast.Mod,
                   ast.Pow, ast.USub, ast.UAdd, ast.Load)
        for node in ast.walk(tree):
            if not isinstance(node, allowed):
                return "Only basic arithmetic is supported."
            if isinstance(node, ast.Constant) and (not isinstance(node.value, (int, float)) or isinstance(node.value, bool)):
                return "Only numbers are allowed."
            if isinstance(node, ast.Pow) and isinstance(getattr(node, "right", None), ast.Constant):
                if abs(node.right.value) > 8:
                    return "That exponent is too large."
        value = eval(compile(tree, "<calculator>", "eval"), {"__builtins__": {}}, {})
        if not isinstance(value, (int, float)) or abs(value) > 1e100:
            return "Result is outside the supported range."
        return str(value)
    except (SyntaxError, ZeroDivisionError, OverflowError, ValueError):
        return "I couldn't calculate that. Example: calc (12 * 8) / 3"


def open_app(name: str) -> str:
    aliases = {
        "youtube": "com.google.android.youtube",
        "chrome": "com.android.chrome",
        "browser": "com.android.chrome",
        "settings": "com.android.settings",
        "camera": "com.android.camera2",
        "maps": "com.google.android.apps.maps",
        "gmail": "com.google.android.gm",
        "whatsapp": "com.whatsapp",
    }
    package = aliases.get(name.lower().strip())
    if not package:
        return "Supported apps: " + ", ".join(sorted(aliases))
    ok, output = run_termux(["monkey", "-p", package, "-c", "android.intent.category.LAUNCHER", "1"])
    if ok:
        return f"Opening {name}."
    # Termux's am command is the fallback for devices without monkey.
    ok, output = run_termux(["am", "start", "-a", "android.intent.action.MAIN",
                             "-c", "android.intent.category.LAUNCHER", "-p", package])
    return f"Opening {name}." if ok else (output or f"Couldn't open {name}. Check whether it is installed.")


def search_web(query: str) -> str:
    if not query.strip():
        return "Usage: search <your query>"
    url = "https://www.google.com/search?q=" + urllib.parse.quote(query.strip())
    ok, _ = run_termux(["am", "start", "-a", "android.intent.action.VIEW", "-d", url])
    if not ok:
        try:
            webbrowser.open(url)
        except Exception:
            return "Couldn't open a browser. Search URL: " + url
    return "Opening web search for: " + query.strip()


def voice_input() -> str:
    ok, raw = run_termux(["termux-speech-to-text"], timeout=60)
    return raw if ok and raw else (raw or "No speech was recognized.")


def ask_ai(prompt: str) -> Optional[str]:
    base = os.getenv("JARVIS_API_BASE", "").strip().rstrip("/")
    key = os.getenv("JARVIS_API_KEY", "").strip()
    model = os.getenv("JARVIS_MODEL", "").strip()
    if not (base and key and model):
        return None
    with db() as conn:
        rows = conn.execute(
            "SELECT role, content FROM history ORDER BY id DESC LIMIT 12"
        ).fetchall()
    messages = [{"role": "system", "content": SYSTEM_PROMPT}]
    messages.extend({"role": r["role"], "content": r["content"]} for r in reversed(rows))
    messages.append({"role": "user", "content": prompt})
    payload = {
        "model": model,
        "messages": messages,
        "temperature": float(os.getenv("JARVIS_TEMPERATURE", "0.6")),
        "max_tokens": int(os.getenv("JARVIS_MAX_TOKENS", "700")),
        "stream": False,
    }
    request = urllib.request.Request(
        base + "/chat/completions",
        data=json.dumps(payload).encode("utf-8"),
        headers={"Authorization": "Bearer " + key, "Content-Type": "application/json"},
        method="POST",
    )
    try:
        with urllib.request.urlopen(request, timeout=90) as response:
            data = json.loads(response.read().decode("utf-8"))
        answer = data["choices"][0]["message"]["content"]
        if isinstance(answer, list):
            answer = "\n".join(str(x.get("text", "")) for x in answer if isinstance(x, dict))
        answer = str(answer).strip()
        if answer:
            with db() as conn:
                conn.execute("INSERT INTO history(role, content, created_at) VALUES(?,?,?)",
                             ("user", prompt, now()))
                conn.execute("INSERT INTO history(role, content, created_at) VALUES(?,?,?)",
                             ("assistant", answer, now()))
            return answer
    except urllib.error.HTTPError as exc:
        detail = exc.read(500).decode("utf-8", "replace")
        return f"AI provider returned HTTP {exc.code}: {detail}"
    except (urllib.error.URLError, TimeoutError, json.JSONDecodeError, KeyError, ValueError) as exc:
        return f"AI connection failed: {exc}"
    return "The AI provider returned an empty response."


def handle(command: str) -> tuple[str, bool]:
    text = command.strip()
    low = text.lower()
    if not text:
        return "", False
    if low in ("exit", "quit", "shutdown"):
        return "JARVIS signing off. Take care.", True
    if low in ("help", "?"):
        return (
            "Commands:\n"
            "  time / date       Current local time and date\n"
            "  battery           Battery status (Termux:API)\n"
            "  device            Basic device/runtime information\n"
            "  note add <text>   Save a private note\n"
            "  notes             List saved notes\n"
            "  note delete <id> Delete a note\n"
            "  task add <text>   Add a task\n"
            "  tasks             List tasks\n"
            "  task done <id>    Complete a task\n"
            "  calc <math>       Safe arithmetic calculator\n"
            "  open <app>        Open youtube/chrome/settings/camera/maps/gmail/whatsapp\n"
            "  search <query>    Open a web search\n"
            "  voice             Speak a request using Android speech recognition\n"
            "  speak <text>      Speak text with Android TTS\n"
            "  exit              Quit JARVIS\n"
            "Anything else is sent to your configured AI endpoint. Without AI, local commands still work."
        ), False
    if low in ("time", "date", "what time is it", "what is the date"):
        return now(), False
    if low == "battery":
        return battery(), False
    if low == "device":
        return device(), False
    if low == "notes":
        return list_notes(), False
    if low.startswith("note add "):
        return add_note(text[9:]), False
    if low.startswith("note delete "):
        return delete_note(text[12:].strip()), False
    if low == "tasks":
        return list_tasks(), False
    if low.startswith("task add "):
        return add_task(text[9:]), False
    if low.startswith("task done "):
        return finish_task(text[10:].strip()), False
    if low.startswith("calc "):
        return calculate(text[5:]), False
    if low.startswith("open "):
        return open_app(text[5:]), False
    if low.startswith("search "):
        return search_web(text[7:]), False
    if low == "voice":
        spoken = voice_input()
        if spoken and not spoken.startswith(("Termux:API", "No speech")):
            return handle(spoken)
        return spoken, False
    if low.startswith("speak "):
        speak(text[6:])
        return "Speaking.", False
    answer = ask_ai(text)
    if answer is not None:
        return answer, False
    return (
        "My offline core is ready, but general AI chat is not configured. "
        "Set JARVIS_API_BASE, JARVIS_API_KEY and JARVIS_MODEL in termux/.env. "
        "Type help to see commands that work without an AI key.",
        False,
    )


def main() -> int:
    load_env()
    db().close()
    print("\033[96m")
    print("   ╔══════════════════════════════════════╗")
    print("   ║          J A R V I S  /  T E R M U X ║")
    print("   ║       OFFLINE CORE  •  ANDROID       ║")
    print("   ╚══════════════════════════════════════╝")
    print("\033[0mType 'help' for commands. Type 'exit' to quit.\n")
    while True:
        try:
            command = input("\033[92mYOU  > \033[0m")
        except (EOFError, KeyboardInterrupt):
            print("\nJARVIS signing off.")
            return 0
        answer, should_exit = handle(command)
        if answer:
            print(f"\n\033[96mJARVIS >\033[0m {answer}\n")
            if os.getenv("JARVIS_TTS", "1").lower() not in ("0", "false", "no"):
                speak(answer)
        if should_exit:
            return 0


if __name__ == "__main__":
    sys.exit(main())
