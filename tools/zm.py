#!/usr/bin/env python3
"""zm: command line tool to control Zeyn Music from a PC over ADB (standard library only).

    zm play "daft punk get lucky"     # search and play (the app briefly comes to the front, then goes back)
    zm random                         # shuffled mix of worldwide hits, different from earlier mixes
    zm next | prev | pause | resume | toggle
    zm now                            # current song (JSON)
    zm queue | zm search "query" [-n 10]
    zm add "query" | zm playnext "query"
    zm like | zm seek 1:30 | zm shuffle on|off | zm repeat | zm sleep 30 | zm speed 1.25

Device selection: the ANDROID_SERIAL environment variable (e.g. 192.168.1.50:5555) or the only connected device.
"""
from __future__ import annotations

import argparse
import json
import os
import re
import shlex
import subprocess
import sys

PKG = "com.zeynsoft.music"
RECEIVER = f"{PKG}/.api.ControlReceiver"
ACTIVITY = f"{PKG}/.MainActivity"


def adb(*args: str, timeout: int = 40) -> str:
    cmd = ["adb"]
    if os.getenv("ANDROID_SERIAL"):
        cmd += ["-s", os.environ["ANDROID_SERIAL"]]
    r = subprocess.run(cmd + list(args), capture_output=True, text=True, timeout=timeout)
    if r.returncode != 0:
        raise RuntimeError((r.stderr or r.stdout).strip() or "adb error")
    return r.stdout


def _extras(extras: dict) -> list[str]:
    out: list[str] = []
    for k, v in extras.items():
        if v is None:
            continue
        flag = {bool: "--ez", int: "--ei", float: "--ef"}.get(type(v), "--es")
        if k == "ms":
            flag = "--el"
        out += [flag, k, str(v).lower() if isinstance(v, bool) else str(v)]
    return out


def broadcast(cmd: str, **extras) -> dict:
    """Send a command without bringing the app to the front; returns the JSON result."""
    args = ["am", "broadcast", "-a", f"{PKG}.CONTROL", "-n", RECEIVER, "--es", "cmd", cmd] + _extras(extras)
    out = adb("shell", " ".join(shlex.quote(a) for a in args))
    m = re.search(r'data="(.*)"\s*$', out.strip(), re.S)
    if not m:
        raise RuntimeError(f"no response from the app (is it installed?): {out.strip()[:200]}")
    return json.loads(m.group(1))


def start(cmd: str, **extras) -> dict:
    """Commands that start playback: Android only gives audio focus to the foreground app."""
    args = ["am", "start", "-a", f"{PKG}.COMMAND", "-n", ACTIVITY, "--ez", "bg", "true", "--es", "cmd", cmd] + _extras(extras)
    before = broadcast("state")
    old = ((before.get("song") or {}).get("id"), before.get("queue_size"))
    adb("shell", " ".join(shlex.quote(a) for a in args))
    import time
    st = before
    for _ in range(120):  # up to 60 s: until a new song/queue arrives and starts playing
        time.sleep(0.5)
        st = broadcast("state")
        now = ((st.get("song") or {}).get("id"), st.get("queue_size"))
        changed = now != old or cmd in ("play", "play_query") and not before.get("playing")
        if changed and (st.get("playing") or st.get("buffering")):
            break
    return st


def parse_time(s: str) -> int:
    parts = [int(p) for p in s.split(":")]
    sec = 0
    for p in parts:
        sec = sec * 60 + p
    return sec * 1000


def run(argv: list[str]) -> dict:
    ap = argparse.ArgumentParser(prog="zm", description="Zeyn Music remote control (ADB)")
    sub = ap.add_subparsers(dest="cmd", required=True)
    for name in ("play", "add", "playnext", "search"):
        p = sub.add_parser(name); p.add_argument("query", nargs="+")
        if name == "search":
            p.add_argument("-n", type=int, default=10)
    for name in ("next", "prev", "pause", "resume", "toggle", "now", "queue", "like", "repeat", "random"):
        sub.add_parser(name)
    sub.add_parser("seek").add_argument("time")
    sub.add_parser("shuffle").add_argument("state", choices=["on", "off"])
    sub.add_parser("sleep").add_argument("minutes", type=int)
    sub.add_parser("speed").add_argument("rate", type=float)
    sub.add_parser("playid").add_argument("id")
    a = ap.parse_args(argv)
    q = " ".join(getattr(a, "query", []) or [])
    match a.cmd:
        case "play": return start("play_query", query=q)
        case "playid": return start("play_id", id=a.id)
        case "random": return start("random")
        case "resume":
            st = broadcast("play")
            return st if st.get("playing") else start("play")
        case "add": return broadcast("enqueue_query", query=q)
        case "playnext": return broadcast("play_next_query", query=q)
        case "search": return broadcast("search", query=q, limit=a.n)
        case "next" | "pause" | "toggle" | "like" | "repeat" | "queue": return broadcast(a.cmd)
        case "prev": return broadcast("previous")
        case "now": return broadcast("state")
        case "seek": return broadcast("seek", ms=parse_time(a.time))
        case "shuffle": return broadcast("shuffle", on=a.state == "on")
        case "sleep": return broadcast("sleep", min=a.minutes)
        case "speed": return broadcast("speed", rate=a.rate)
    raise SystemExit(2)


def main() -> None:
    try:
        out = run(sys.argv[1:])
    except (RuntimeError, subprocess.TimeoutExpired, FileNotFoundError) as e:
        print(json.dumps({"ok": False, "error": str(e)}, ensure_ascii=False)); sys.exit(1)
    print(json.dumps(out, ensure_ascii=False, indent=2))
    sys.exit(0 if out.get("ok", True) else 1)


if __name__ == "__main__":
    main()
