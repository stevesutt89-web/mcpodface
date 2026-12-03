# Roadmap

Task IDs match the phases in [`PLAN.md` §14](../PLAN.md#14-phased-delivery).

## Done

| Phase | What |
|---|---|
| 0 Foundation | Project setup, theme, five-tab shell with last-tab memory, Room schema, release signing |
| 1 Data | RSS parser, HTML-to-text, DAOs, DataStore settings, episode merger, feed fetcher, download/cleanup policies |
| 2 Discover | Podcast Index + iTunes + Listen Notes search, trending, categories, podcast preview and subscribe, add by URL, OPML import/export |
| 3 Browsing | Shared components, Latest, Library, episode detail with tappable timestamps |
| 4 Playback | Media3 service, mini and full player, Up Next with drag reorder, sleep timer, trim silence, voice boost, resume rewind, listening sessions and History screen |
| 5 Downloads | Resumable download worker, background refresh and cleanup with notifications, Downloads tab (storage, sizes, "deletes in…" labels, bulk actions), download buttons with a mobile-data prompt |
| 6 Search & archive | Search engine (FTS4 query syntax, filters, relevance, snippets; 100k episodes in ~30 ms), persisted API rate limiter, slow archive backfill (RSS paging, then Podcast Index), archive status UI, "Your podcasts" search screen with filter chips and search within a podcast |
| 8 Backup | Export to a zip (data, OPML, optional streamed archive) and import (merge or replace) from Settings, via the system file picker |
| 7 Settings | Global settings, per-podcast settings sheet, preview before a change deletes files, battery-optimisation row, notification prompt |
| 8.11 Playlists | Playlists tab (Starred, History, Stats, playlists), manual playlists, smart playlists from rules; swipe right adds to Up Next |
| 9 Extras | Chapters, transcripts, share at timestamp, listening stats, home-screen widget, Android Auto browse tree and voice search, accessibility pass (TalkBack labels and actions, 48dp targets, large fonts), 200k-episode stress test |
| Design | Liquid Glass pass across the app |
| Next round | The 14 changes in [NEXT-ROUND.md](NEXT-ROUND.md): fly-off swipe, compact rows with podcast artwork, one snackbar host, playlist mosaic grid, Search back as a tab and Downloads under Playlists, neutral selected tab, white icon background, no Library badge, Settings sections, glass style / accent / reduce effects, customisable resume rewind |
| Fixes after phone testing | Smooth (blurred) artwork background instead of pixelated; Android Auto skip buttons as custom session commands; row state icons right-aligned; episode titles always two lines |
| Chromecast | `media3-cast`: Media3 `CastPlayer` over the ExoPlayer, cast button in the full player, downloaded episodes cast from their web URL |
| Podcast links | `podcast://`, `pcast://`, `feed:`, `itpc://`, Apple Podcasts and subscribeonandroid.com links, and links shared to the app, open the podcast's page |
| UI updates (2026-10-27) | Played rows greyed out; hollow accent ring on the play button that wipes like a clock as you listen; soft text shadow on glass; Latest tab icon is an inbox; Library covers cached in memory; adding to Up Next puts the episode at the top; the Search tab is now **Discover** (new podcasts only), and a search button on Latest and Library searches your subscribed podcasts |
| Release docs | [BUILDING.md §6](BUILDING.md#6-release-a-signed-apk-to-install-like-a-normal-app): keystore, version, signed APK, moving data from the debug app |

## Next

### Start here (state on 2026-10-28)

- `main` (commit `5c7cdca`) has everything, including the Android Auto work (waves 0 to 3 and A12)
  and the UI updates above. There are no other branches with unmerged work.
- 1086 unit tests pass; `lintDebug` reports 21 issues, the same as before the Android Auto work.
- The S25 Ultra has this build installed (`:app:installFast`, package `com.steve.mcpodface.debug`),
  over wireless debugging (`adb pair`, then `adb connect` to the phone's `_adb-tls-connect` port).
- **Not yet checked on the phone or in the car:** an episode playing to the end and the next Up Next
  episode starting by itself, Chromecast with Up Next, and everything in the "Android Auto" checklist
  in [TESTING.md](../TESTING.md) (including the A12 section).
- **Next options:** that car test; A13, a "downloaded episodes only in the car" setting
  ([ANDROID-AUTO.md](ANDROID-AUTO.md)); publishing release 1.0 (below); or a feature idea (below).
- Known flaky tests: `UpNextViewModelTest` and `EpisodeSearchViewModelTest` sometimes fail with
  "Dispatchers.Main is used concurrently" when the whole suite runs. They pass on a re-run.

### Earlier notes

State on 2026-10-22: everything above is merged into `main` (PR #1). It compiles, and the unit tests
and `lintDebug` pass. The phone checks (swipe, artwork background, Android Auto, casting, podcast
links) went well, and `versionName` is `1.0.0` (`versionCode` 10000: major*10000 + minor*100 + patch).

**Release 1.0 (2026-12-03): committed on `main`, not yet published.** Up-Next Behaviour (playlists
and podcast feeds can play through before Up Next) went in first. Releases are built and signed on
this PC with `scripts/release.sh` and shared as one permanent APK link; installed copies see an
update card on Latest. `main` is released code and `develop` is ongoing work
([BUILDING.md](BUILDING.md#branches-main-is-released-develop-is-in-progress)). To finish:

1. Install the release APK on the phone (`./gradlew :app:installRelease`) and try it, including
   Settings -> Up-Next Behaviour.
2. `git checkout main && scripts/release.sh release-notes/1.0.0.md`: tags `v1.0.0`, pushes, and
   creates the GitHub Release with `McPodface.apk` and `version.json`. Then `git push origin develop`.
3. Install from https://github.com/stevesutt89-web/mcpodface/releases/latest/download/McPodface.apk
   (or keep the `installRelease` copy), then move data over from the debug app with Settings ->
   Backup and transfer (BUILDING.md §6, step 6).

Import OPML and the backup pickers now show a message instead of crashing when the phone has no file picker app.

**Android Auto, full car experience:** merged into `main` (2026-10-28). Built:
- car play/pause fixed;
- four tabs and row badges;
- row actions and the buttons on the playing screen;
- voice requests;
- the car's resume card, list refresh and artwork;
- Up Next as the player's queue, so the car's queue button lists it and can jump to any episode
  (A12).

Next: the car test in TESTING.md. See [ANDROID-AUTO.md](ANDROID-AUTO.md).

Feature ideas, roughly in order (from a comparison with Pocket Casts and Player.fm):
- **Bookmarks:** save a moment in an episode with a note; jump back or share it.
- **Mark older as played** from an episode's menu.
- **Per-podcast episode filters:** skip episodes whose title has given words, and trailers or
  bonus episodes (`itunes:episodeType`).
- **Audio:** mono, an equaliser, volume levelling between shows.
- **Folders** in Library.
- **Shortcuts:** long-press app icon (Resume, Up Next) and a Quick Settings tile.
- **More Podcasting 2.0 tags:** `podcast:person`, `podcast:funding`, `podcast:soundbite`.
- **Start on Bluetooth connect** (opt-in).

Needs real phones:
- Smoothness on the `fast` build, the first-run notification prompt on Samsung, and the widget's
  look on the home screen.
- A real S25 Ultra → S23+ transfer using backup and restore.
- Android Auto in a car (or the desktop head unit).

Still open from Phase 9:
- **9.6** A screen-by-screen check at 200% font size (shared components and the player are done).
- **9.8** Baseline profiles (needs a benchmark module and a connected phone).
