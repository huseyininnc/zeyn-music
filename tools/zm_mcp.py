#!/usr/bin/env python3
"""Zeyn Music MCP server (stdio): lets Claude Code / MCP clients control music over ADB.

Install:  pip install mcp
Claude Code:  claude mcp add zeyn-music -e ANDROID_SERIAL=<device> -- python3 /path/to/tools/zm_mcp.py
"""
from __future__ import annotations

import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import zm  # noqa: E402

try:  # mcp >= 2
    from mcp.server.mcpserver import MCPServer as _Server
except ImportError:  # mcp 1.x
    from mcp.server.fastmcp import FastMCP as _Server

mcp = _Server("zeyn-music", instructions=(
    "Zeyn Music (ad-free Android music player) on the user's phone, controlled over ADB. "
    "Use music_play to search and play a song, music_now_playing to see what is playing, "
    "music_control for transport (pause/resume/next/previous/like/repeat/shuffle), music_queue_add to queue songs."
))


def _safe(fn, *a, **k) -> dict:
    try:
        return fn(*a, **k)
    except Exception as e:  # noqa: BLE001 - returned as the tool result
        return {"ok": False, "error": str(e)}


@mcp.tool()
def music_play(query: str) -> dict:
    """Search YouTube Music for `query` (e.g. "artist song") and play the best match now. Similar songs continue automatically."""
    return _safe(zm.start, "play_query", query=query)


@mcp.tool()
def music_random() -> dict:
    """Play a shuffled mix of current worldwide hits, different from earlier random mixes."""
    return _safe(zm.start, "random")


@mcp.tool()
def music_search(query: str, limit: int = 10) -> dict:
    """Search songs without playing. Returns id, title, artist, duration_s for each."""
    return _safe(zm.broadcast, "search", query=query, limit=limit)


@mcp.tool()
def music_play_id(video_id: str) -> dict:
    """Play a specific song by its YouTube video id (from music_search)."""
    return _safe(zm.start, "play_id", id=video_id)


@mcp.tool()
def music_queue_add(query: str, next: bool = False) -> dict:
    """Search and add the best match to the queue (at the end, or right after the current song if next=true)."""
    return _safe(zm.broadcast, "play_next_query" if next else "enqueue_query", query=query)


@mcp.tool()
def music_control(action: str) -> dict:
    """Transport control. action: pause | resume | toggle | next | previous | like | repeat | shuffle_on | shuffle_off."""
    match action:
        case "resume" | "play":
            st = _safe(zm.broadcast, "play")
            return st if st.get("playing") else _safe(zm.start, "play")
        case "shuffle_on" | "shuffle_off":
            return _safe(zm.broadcast, "shuffle", on=action == "shuffle_on")
        case "previous" | "prev":
            return _safe(zm.broadcast, "previous")
        case "pause" | "toggle" | "next" | "like" | "repeat":
            return _safe(zm.broadcast, action)
    return {"ok": False, "error": f"unknown action: {action}"}


@mcp.tool()
def music_playlist_build(name: str, songs: list[str], download: bool = True) -> dict:
    """Create (or extend) the playlist `name` with the best match for each entry in `songs`
    ("artist song" strings) and, if download=true, download them for offline play.
    One app call per song, so long lists stay under Android's broadcast time limit."""
    added, missing = [], []
    for q in songs:
        r = _safe(zm.broadcast, "playlist_build", name=name, queries=q, download=download)
        if r.get("ok") and r.get("added"):
            added += [f"{x.get('artist', '')} - {x.get('title', '')}" for x in r["added"]]
        else:
            missing.append(q)
    return {"ok": not missing or bool(added), "name": name, "added": added, "missing": missing}


@mcp.tool()
def music_playlist_play(name: str) -> dict:
    """Play the saved playlist `name` from the start (works offline for downloaded songs)."""
    return _safe(zm.start, "playlist_play", name=name)


@mcp.tool()
def music_now_playing() -> dict:
    """Current song, playing/paused, position and duration (ms), queue size, liked."""
    return _safe(zm.broadcast, "state")


@mcp.tool()
def music_queue() -> dict:
    """Full play queue with the current index."""
    return _safe(zm.broadcast, "queue")


@mcp.tool()
def music_seek(seconds: int) -> dict:
    """Jump to a position in the current song."""
    return _safe(zm.broadcast, "seek", ms=seconds * 1000)


@mcp.tool()
def music_sleep_timer(minutes: int) -> dict:
    """Pause playback after `minutes` (0 cancels)."""
    return _safe(zm.broadcast, "sleep", min=minutes)


if __name__ == "__main__":
    mcp.run()
