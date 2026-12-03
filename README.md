<img src="docs/icon.png" width="96" alt="McPodface icon" align="right">

# McPodface

A native Android podcast app with a Liquid Glass (iOS 26 style) interface, smart auto-download and
auto-delete, and an offline episode archive you can search. It is built for personal use and
installed on a Galaxy S25 Ultra and S23+, but anyone can [install it](#install). The feature set takes cues from Pocket Casts and
Player.fm.

<p>
  <img src="docs/screenshots/latest.jpg" width="200" alt="Latest tab">
  <img src="docs/screenshots/player.jpg" width="200" alt="Full player">
  <img src="docs/screenshots/playlists.jpg" width="200" alt="Playlists tab">
  <img src="docs/screenshots/stats.jpg" width="200" alt="Listening stats">
</p>

> **Status:** the planned feature set (PLAN.md phases 0–9) is built. See
> [docs/ROADMAP.md](docs/ROADMAP.md) for what's left.

## Features

**Working now**
- **Discover**: searches Podcast Index and iTunes together, with Listen Notes as a fallback. Also
  trending and categories, add-by-URL (including password-protected feeds) and OPML import/export.
- **Latest**: new episodes from all your subscriptions, with All / Unplayed / Downloaded filters.
- **Tabs**: Latest · Library · Playlists · Up Next · Discover. Settings is a glass button at the top
  right of every tab, and Latest and Library have a search button for your own podcasts.
- **Library**: subscriptions in a grid or list.
- **Episode rows**: compact, with the podcast's artwork in mixed lists and the play button under it.
- **Playback** through Media3: works from the lock screen, notification, Bluetooth and Galaxy Buds.
  - Per-podcast speed, skip intro/outro, trim silence, voice boost and resume rewind (choose how far
    back, and how long a pause counts).
  - Sleep timer that fades out, adds 5 minutes when you shake the phone, or stops at the end of
    the episode.
  - Up Next queue with drag-to-reorder, and autoplay of the next episode.
  - Marks an episode played at 95% and saves your position every 10 seconds.
- **Auto-download and auto-delete**, set globally:
  - "keep the latest N episodes";
  - Wi-Fi only, or Wi-Fi and mobile data;
  - delete played episodes after a delay.
  - Downloads resume where they left off and retry on failure.
- **Background refresh** with grouped new-episode notifications.
- **Swipe actions**: swipe right on any episode to add it to (or remove it from) Up Next; swipe left
  to mark it played or unplayed. The row flies off and slides back in from the other side.
- **Playlists tab**: a grid of artwork mosaics for Starred, Downloads, manual playlists (drag to
  reorder) and **smart playlists** built from rules (podcasts, unplayed, last N days, downloaded,
  length, words) that update themselves.
- **Chapters and transcripts** (Podcasting 2.0): the current chapter under the title, a chapter
  list to jump around, and a transcript that follows along and seeks on tap.
- **Share** an episode, from the player at the current time.
- **Chromecast**: cast from the player; downloaded episodes cast from their web URL.
- **Podcast links**: `podcast://` and Apple Podcasts links, or any feed link shared to the app,
  open the podcast's page.
- **Stats**: listening time, a 30-day chart, streaks, time saved by speed, top podcasts.
- **Home-screen widget** (Glance) and **Android Auto** (browse Up Next, Latest, Downloads,
  Podcasts; voice search).
- **Episode search**, offline, across every episode's title and show notes: phrases, `-exclusions`
  and `OR`, filters (date, status, downloaded, starred, duration), relevance ranking and
  highlighted snippets. Also works within one podcast.
- **Archive backfill**: slowly fetches older episodes a feed no longer lists (RSS paging, then
  Podcast Index), within a daily API budget.
- **Backup and restore** to move between phones: one zip with subscriptions, progress, queue,
  playlists, history, settings and (optionally) the episode archive. Feed passwords are left out. Merge or replace on import.
- **Up-Next Behaviour**: a playlist can play through in order, and a podcast's page can play
  through its feed, before falling back to Up Next. Each is a switch in Settings.
- **Settings**, grouped into sections: theme (light / dark / system / pure black), glass style,
  accent colour, a reduce-effects mode for slower phones, downloads, playback, notifications and
  backup. Listening stats and History live here too.


## Design

The UI follows Apple's Liquid Glass language. It uses Kyant's
[backdrop](https://github.com/Kyant0/AndroidLiquidGlass) library for real refraction and blur, and
continuous-corner shapes throughout:
- the tab bar and mini player float above content as glass;
- the full player is tinted with colours taken from the episode artwork.

Where a stock Material control runs more smoothly than a custom one (the timeline scrubber, for
example), the stock control wins. See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md#liquid-glass).

## Tech

Kotlin · Jetpack Compose + Material 3 · Hilt · Room with FTS4 · DataStore · Media3 (ExoPlayer,
MediaLibraryService) · WorkManager · Retrofit / OkHttp · Coil 3 · Kyant backdrop + shapes.

minSdk 33, target/compile SDK 37. One Gradle module. AGP 9 with built-in Kotlin.

## Install

McPodface isn't on the Play Store. On your Android phone, tap this link:

### **[Download McPodface](https://github.com/stevesutt89-web/mcpodface/releases/latest/download/McPodface.apk)**

1. Your phone downloads `McPodface.apk`. If it warns that the file might be harmful, tap **Download anyway**.
2. Open the downloaded file (tap the notification, or find it in **My Files → Downloads**).
3. The first time, Android says your browser isn't allowed to install apps. Tap **Settings**, turn on
   **Allow from this source**, then go back.
4. Tap **Install**. If Play Protect asks about an unknown app, tap **More details → Install anyway**.

The link always gets the newest version. Past versions and their notes are on the
[Releases page](https://github.com/stevesutt89-web/mcpodface/releases).

**Updates:** when a new version is out, McPodface shows a card at the top of **Latest**. Tap
**Download** and install it the same way. Your podcasts, progress and settings are kept.

Needs Android 13 or newer.

## Building

You need Android Studio (for its JDK and SDK) and free API keys from Podcast Index and,
optionally, Listen Notes. Full steps are in [docs/BUILDING.md](docs/BUILDING.md). In short:

```sh
# put your keys in local.properties (git-ignored), then:
./gradlew :app:installDebug     # debug build
./gradlew :app:installFast      # non-debuggable build over the debug app (judge smoothness)
./gradlew :app:testDebugUnitTest
```

## Documentation

| Doc | What's in it |
|---|---|
| [docs/BUILDING.md](docs/BUILDING.md) | Setup, API keys, signing, build types, tests, emulator |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Package layout, data flow, playback, downloads, glass rules |
| [docs/ROADMAP.md](docs/ROADMAP.md) | What's done and what's next |
| [docs/NEXT-ROUND.md](docs/NEXT-ROUND.md) | The next batch of changes, with implementation notes |
| [PLAN.md](PLAN.md) | The full product spec and task breakdown (source of truth) |
| [CLAUDE.md](CLAUDE.md) | Conventions for AI coding agents working in this repo |
| [TESTING.md](TESTING.md) | On-device testing checklist |

## How it's built

The app is built with [Claude Code](https://claude.com/claude-code). An Opus model orchestrates
the work and builds the tricky parts: the playback service, policies and downloads. Haiku subagents
build self-contained screens in parallel, each in its own git worktree, following `PLAN.md` and
`CLAUDE.md`.

## License

[Apache 2.0](LICENSE)
