<div align="center">

<img src="docs/icon.webp" width="112" alt="Zeyn Music icon" />

# Zeyn Music

**Ad-free music streaming for Android. Free forever, open source, no account.**

Search any song, play it in the background with the screen off, follow synced lyrics,
build playlists and keep listening offline. No ads, no tracking, no login.

[![Download APK](https://img.shields.io/badge/Download-APK%20(3.7%20MB)-1FD565?style=for-the-badge&logo=android&logoColor=white)](https://github.com/huseyininnc/zeyn-music/releases/latest/download/ZeynMusic.apk)

[![Release](https://img.shields.io/github/v/release/huseyininnc/zeyn-music?style=flat-square&color=1FD565)](https://github.com/huseyininnc/zeyn-music/releases/latest)
[![Build](https://img.shields.io/github/actions/workflow/status/huseyininnc/zeyn-music/build.yml?style=flat-square)](https://github.com/huseyininnc/zeyn-music/actions)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue?style=flat-square)](LICENSE)
![No ads](https://img.shields.io/badge/ads-0-success?style=flat-square)
![No tracking](https://img.shields.io/badge/trackers-0-success?style=flat-square)

<img src="docs/demo.gif" width="280" alt="Zeyn Music demo" />

</div>

---

## Screenshots

<p align="center">
  <img src="docs/screenshots/1_home.webp" width="200" alt="Home" />
  <img src="docs/screenshots/3_player.webp" width="200" alt="Player" />
  <img src="docs/screenshots/4_lyrics.webp" width="200" alt="Synced lyrics" />
  <img src="docs/screenshots/2_search.webp" width="200" alt="Search" />
</p>
<p align="center">
  <img src="docs/screenshots/6_chart.webp" width="200" alt="Top charts" />
  <img src="docs/screenshots/5_queue.webp" width="200" alt="Queue" />
  <img src="docs/screenshots/7_library.webp" width="200" alt="Library" />
  <img src="docs/screenshots/8_liked.webp" width="200" alt="Liked songs" />
</p>

## Why Zeyn Music

| | Zeyn Music | Typical free music apps |
|---|---|---|
| Ads | **None. Ever.** | Banners, full-screen ads, ads between songs |
| Background play, screen off | **Yes** | Often premium only |
| Account required | **No** | Usually |
| Tracking / analytics SDKs | **None** | Several |
| Synced lyrics | **Yes** | Sometimes |
| Offline downloads | **Yes** | Premium |
| App size | **3.7 MB** | 30 to 100+ MB |
| Source code | **Open (GPL-3.0)** | Closed |

## Features

**Listen**
- Search the whole YouTube Music catalogue with live suggestions
- Background playback with lock screen and notification controls, headphone buttons, auto pause when headphones are unplugged
- Autoplay: when your queue ends it keeps going with similar songs
- Queue: play next, add to queue, reorder by skipping, remove
- Shuffle, repeat one / all, playback speed, sleep timer (minutes or end of track)
- Picks up where you left off after the app is closed

**Discover**
- **Trending worldwide**: an endless feed of current global hits that keeps loading as you scroll
- **Random**: one tap plays a fresh mix of world hits, never the same as your last mixes
- Top charts (Billboard Hot 100, UK, Global), moods and genres, *Made for you* from what you play most

**Your library**
- Liked songs, your own playlists, listening history, recent searches
- Offline downloads that play without internet

**Lyrics**
- Time-synced lyrics that follow the song (tap a line to jump there), with plain lyrics as a fallback

**Fast and light**
- Opens in about 0.3 s, scrolls at the display refresh rate
- Smart caching: searches, charts, lyrics, cover art and audio are cached, so repeat visits are instant and work on a weak connection
- The next song is prepared while the current one plays, so skipping is instant

**Your language**
- English and Turkish, follows the system language

## Install

1. Download **[ZeynMusic.apk](https://github.com/huseyininnc/zeyn-music/releases/latest/download/ZeynMusic.apk)** on your phone.
2. Open it. Android asks to allow installs from your browser or file manager the first time; allow it.
3. Done. Updates: install the newer APK over the old one, your library stays.

Requires Android 8.0 or newer. Releases are signed with the same key, so updates install cleanly.

<details>
<summary>Verify the APK signature</summary>

```
apksigner verify --print-certs ZeynMusic.apk
SHA-256: 5d093148e04d83b585c03ccc8a17ac463360dc3cbe1e98977281055b70cb1872
```
</details>

## Control it from anywhere

Zeyn Music can be driven by other apps (launchers, Tasker, voice assistants) and from a computer, without opening it.

**From another app or ADB**

```bash
# start playback (briefly brings the app forward: Android only lets the foreground app take audio focus)
am start -a com.zeynsoft.music.COMMAND -n com.zeynsoft.music/.MainActivity --ez bg true --es cmd play_query --es query "Daft Punk Get Lucky"

# everything else, with a JSON result
am broadcast -a com.zeynsoft.music.CONTROL -n com.zeynsoft.music/.api.ControlReceiver --es cmd state
```

The standard `android.media.action.MEDIA_PLAY_FROM_SEARCH` intent works too, so "play X" from assistants just works.

<details>
<summary>All commands</summary>

| cmd | extras | effect |
|---|---|---|
| `state` | | current song, position, queue size, flags |
| `play_query` / `play_next_query` / `enqueue_query` | `query` | search and play now / next / at the end |
| `search` | `query`, `limit` | returns results, plays nothing |
| `play_id` | `id` (YouTube video id) | play that song |
| `random` | `limit` | a fresh mix of world hits |
| `play` `pause` `toggle` `next` `previous` | | transport |
| `seek` | `ms` | jump |
| `shuffle` | `on` | shuffle |
| `repeat` | | off, all, one |
| `like` | | like / unlike the current song |
| `download` / `downloads` | | download the current song / list downloads |
| `sleep` | `min` (0 = off) | sleep timer |
| `speed` | `rate` | playback speed |
| `queue` | | state plus the full queue |
</details>

**From your computer: CLI and MCP**

`tools/zm.py` controls the phone over ADB with plain Python, no dependencies:

```bash
export ANDROID_SERIAL=192.168.1.50:5555   # or a single USB device
tools/zm.py play "blinding lights"
tools/zm.py random
tools/zm.py now | next | pause | resume | queue | like
```

`tools/zm_mcp.py` exposes the same as an [MCP](https://modelcontextprotocol.io) server, so AI assistants such as Claude Code can play music for you:

```bash
pip install mcp
claude mcp add zeyn-music -e ANDROID_SERIAL=192.168.1.50:5555 -- python3 /path/to/zeyn-music/tools/zm_mcp.py
```

Tools: `music_play`, `music_random`, `music_search`, `music_play_id`, `music_queue_add`, `music_control`, `music_now_playing`, `music_queue`, `music_seek`, `music_sleep_timer`.

## How it works

```
Search / charts ──► NewPipeExtractor ──► YouTube Music (InnerTube)
                                  │
Play ──► Media3 ExoPlayer ◄── zm://<id> resolved to a stream URL on demand
              │                  (re-resolved when it expires)
              ├── 1 GB audio cache (LRU), next song prefetched
              └── MediaSession: notification, lock screen, headphones

Lyrics ──► LRCLIB          Library ──► Room (on device only)
```

- Everything runs on your phone. There is no Zeyn Music server, no account and nothing is uploaded.
- Built with Kotlin, Jetpack Compose and Material 3, Media3, [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor), Room, Coil, OkHttp and [LRCLIB](https://lrclib.net).

## Build from source

```bash
git clone https://github.com/huseyininnc/zeyn-music.git
cd zeyn-music
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
```

JDK 17 or newer and the Android SDK (API 36). A release build is signed with your own key if you point `ZM_SIGNING` at a properties file (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`); without it the debug key is used.

## FAQ

**Is it really free?** Yes. No ads, no premium tier, no in-app purchases, and the code is open.

**Why isn't it on Google Play?** Play does not allow apps that stream from YouTube without its official player. Like NewPipe and similar projects it is distributed here on GitHub.

**Do I need a YouTube or Google account?** No.

**Something stopped working.** YouTube changes things from time to time; updates of the extraction library usually fix it within days. Please open an issue.

## Türkçe

**Zeyn Music**, Android için ücretsiz, açık kaynak ve tamamen reklamsız bir müzik uygulaması. Hesap gerekmez, takip yok.
Ekran kapalıyken arka planda çalar, zamanlı şarkı sözleri, çalma listeleri, çevrimdışı indirme, bitmeyen "dünya gündemi" akışı ve tek dokunuşla *Rastgele* dünya hitleri vardır. Arayüz Türkçe ve İngilizce.
**[APK'yı indir](https://github.com/huseyininnc/zeyn-music/releases/latest/download/ZeynMusic.apk)**, açıp kur. Android 8.0 ve üzeri.

## Disclaimer

Zeyn Music is an independent open-source project. It is not affiliated with, endorsed by or connected to YouTube, Google or Spotify. All music and artwork belong to their respective owners. Use it in line with the laws and terms that apply to you.

## License

[GPL-3.0](LICENSE). You may use, study, share and modify it; derived works must stay open under the same license.
