# Fork notes

Personal fork of [Wholphin](https://github.com/damontecres/Wholphin), based on upstream `v1.1.2`, with upstream `main` merged in
(last merge: `993188dd`, 2026-12-30).

To keep merging upstream easy, fork-only code lives in its own packages/files, and changes to
upstream files are limited to small, commented hooks (look for `// Fork:` comments). Every upstream
file touched is listed below with the reason.

## Fork-only files

| Path | Purpose |
|---|---|
| `app/src/main/java/.../wholphin/recommendations/` | Dynamic home & per-profile recommendations |
| `app/src/main/res/values*/strings_recommendations.xml` | Strings for the dynamic home (prefixed `rec_`) |
| `app/src/main/java/.../wholphin/wakeonlan/` | Wake-on-LAN |
| `app/src/main/res/values*/strings_wakeonlan.xml` | Strings for Wake-on-LAN (prefixed `wol_`) |
| `app/src/main/java/.../wholphin/shortcuts/` | Number key shortcuts, in the player and in the pages with the side menu |
| `app/src/main/res/values*/strings_shortcuts.xml` | Strings for the shortcuts (prefixed `keys_`) |
| `app/src/main/java/.../wholphin/poweroff/` | "Turn off PC" |
| `app/src/main/res/values*/strings_poweroff.xml` | Strings for "Turn off PC" (prefixed `off_`) |
| `app/src/main/java/.../wholphin/autoupdate/` | Automatic updates from this fork's releases |
| `app/src/main/res/values*/strings_autoupdate.xml` | Strings for the automatic updates (prefixed `upd_`) |
| `app/src/main/java/.../wholphin/libraries/` | Genres row of the movie and show libraries |
| `app/src/main/java/.../wholphin/skins/` | Skins: the looks of the whole app that can be chosen in the settings |
| `app/src/main/res/values*/strings_skins.xml` | Strings for the skins (prefixed `skin_`) |
| `app/src/main/res/font/{anton,league_gothic}.ttf`, `app/src/main/assets/font-licenses/` | Fonts of the skins, and their licenses (OFL) |
| `release.sh` | Builds, signs and publishes a release |
| `FORK_NOTES.md` | This file |

## Upstream files touched

### User selection screen (splash screen, login disclaimer, passwordless login)

| File | Why |
|---|---|
| `ui/setup/SwitchUserViewModel.kt` | Fetch server branding (splash screen URL, login disclaimer); `tryLoginWithoutPassword` |
| `ui/setup/SwitchUserContent.kt` | Splash background + scrim; try empty password before showing the login dialog; loading indicator while logging in |
| `ui/setup/UserList.kt` | Show the login disclaimer above the switch servers button |
| `proto/WholphinDataStore.proto` | `InterfacePreferences.show_server_splashscreen` (field 1001: upstream took 16 and 17, where it was before) |
| `preferences/AppPreference.kt` | `ShowServerSplashscreen` setting, listed in Advanced → Interface |
| `preferences/AppPreferencesSerializer.kt` | Default (`true`) of `show_server_splashscreen` for new installs |
| `services/AppUpgradeHandler.kt` | Enable `show_server_splashscreen` when upgrading from ≤ 1.1.2-46 (last fork build that stored it in field 17) |
| `res/values/strings.xml`, `res/values-es/strings.xml` | Splash screen setting & "Logging in as…" strings |

### Dynamic home

| File | Why |
|---|---|
| `ui/main/HomeViewModel.kt` | Hooks: `loadHomeRows` asks `HomeRowsProvider` for the rows (dynamic home rows, or the configured rows unchanged when disabled), and asks `HomeRowsProvider.cachedRow` for a row's items before fetching it from the server, so cache-backed rows make no requests |
| `proto/WholphinDataStore.proto` | `HomePagePreferences.disable_dynamic_home`, inverted so the feature is on by default without a migration |
| `preferences/AppPreference.kt` | `DynamicHome` setting, listed in Advanced → Interface |
| `test/.../test/TestHomeRowJobs.kt` | Pass-through `HomeRowsProvider` mock for the extra `HomeViewModel` constructor parameter |
| `services/tvprovider/TvProviderWorker.kt` | Hook: update the recommendation channels right after `addOtherChannels()`, which deletes all of the app's preview programs on every run |

### Wake-on-LAN

| File | Why |
|---|---|
| `MainActivity.kt` | Hook: `MainActivityViewModel.appStart` calls `WakeOnLanService.wakeOnAppStart()` before handling the intent / restoring the session |
| `MainContent.kt` | Hook: `WakeOnLanOverlay()`, the full screen "Waking up your PC…" dialog |
| `services/UserSwitchListener.kt` | Hook: the home settings are loaded with `retryUntilSuccess`. They were loaded only once, so home stayed on the loading screen if the server was still off |
| `ui/setup/SwitchUserContent.kt` | "Wake PC" button on the can't-connect error and below the user list |
| `proto/WholphinDataStore.proto` | `AppPreferences.wake_on_lan_preferences` (field 1001, far from upstream's numbers) |
| `preferences/AppPreference.kt` | Lists the Wake-on-LAN group in Advanced settings |
| `test/.../TestMainActivityViewModel.kt` | Relaxed `WakeOnLanService` mock for the extra constructor parameter |

### Number shortcuts

| File | Why |
|---|---|
| `ui/playback/PlaybackPage.kt` | Hooks: `PlayerNumberKeys` sees key events first, `TimeLeftBanner` (key 7), `ShortcutGuide` (key 0), and the subtitle delay is passed to `SubtitleOffset` and always offered in the settings menu |
| `ui/playback/ControllerViewState.kt`, `ui/playback/overlay/PlaybackOverlay.kt` | `showQueue()` opens the controls at the queue (key 1) |
| `ui/nav/ApplicationContent.kt` | Hook: `NavigationKeys` and its `ShortcutGuide`, in every page that isn't full screen |
| `services/PlayerFactory.kt` | `SubtitleOffsetRenderersFactory`: subtitle delay for ExoPlayer. Upstream only has it for MPV |

In the pages with the side menu: 1 home, 2 movies, 3 shows, 4 documentaries, 5 photos, 0 guide. Libraries are found by type and
name (`NavigationKeys.findLibrary`). Keys that a text field uses are left alone.

In the player: 1 next episodes (only in shows), 2/3 previous/next chapter, 4 subtitles at their original time, 5/6 subtitles 0.25 s earlier/later, 7 time left, 8 next audio track, 9 next subtitles
(Spanish, English, off), 0 guide (pauses the video while it is open). They are defined in `PlayerNumberKeys.Shortcut`, which the guide is drawn from.

### Simpler player

| File | Why |
|---|---|
| `ui/playback/overlay/PlaybackControls.kt` | Without the skip back/forward buttons. Subtitles button only if there are any, audio button only if there is more than one track (`LocalTrackButtons`, set in `PlaybackPage.kt`) |
| `ui/playback/PlaybackKeyHandler.kt`, `ui/playback/PlaybackPage.kt` | OK pauses and shows the controls (`showControlsOnPause`), or resumes if paused with the controls hidden. The "one click pause" setting now only matters for music |

### Skins

"Skin" in the settings: the original look, Marquesina (`SKIN_MARQUEE`), Afiche (`SKIN_POSTER`) or Vidrio (`SKIN_GLASS`, see
"Glass skin"). With the original one every hook gives upstream's own values. They have their own colors, so "Application Theme"
does nothing with them. They have to be quick on a TV with 1 GB of memory: flat colors and plain shapes, no blurs while drawing,
layers or endless animations. Pages without a design (people, albums, collections…) keep upstream's layout with the skin's
colors, see `keepsLayout` in `Skins.kt`.

| File | Why |
|---|---|
| `proto/WholphinDataStore.proto`, `preferences/AppPreference.kt` | `InterfacePreferences.skin` (field 1002) and its setting |
| `MainActivity.kt`, `ui/theme/Theme.kt` | The skin's colors and fonts |
| `ui/nav/ApplicationContent.kt`, `ui/nav/NavDrawer.kt` | `SkinBackdrop` and `SkinPage` (menu along the top) in place of the backdrop and the side menu |
| `services/BackdropService.kt` | The colors of the backdrop are always read with Afiche, which paints the page with them |
| `ui/main/HomePage.kt` | `SkinHeader` in place of the header, and the poster beside the rows |
| `ui/detail/movie/`, `ui/detail/episode/` (`*Details.kt`, `*DetailsHeader.kt`), `ui/detail/series/SeriesDetails.kt` | `SkinDetailsHeader` in place of the header, and the poster beside the page |
| `ui/detail/series/SeriesOverviewContent.kt` | The same with `SkinEpisodeHeader` |
| `ui/components/CollectionFolderView.kt`, `ui/components/CollectionFolderGrid.kt` | `SkinLibrarySide` beside the posters, with fewer columns and without names below |
| `ui/components/Button.kt`, `ui/components/TabRow.kt` | Shape and color of the buttons, font of the tabs |
| `ui/cards/` (`BannerCard`, `ChapterCard`, `DiscoverItemCard`, `GenreCard`, `GridCard`, `PersonCard`, `SeasonCard`, `ViewMoreCard`) | Frame of the cards |

### Smaller images

| File | Why |
|---|---|
| `services/BackdropService.kt` | Backdrops are requested at the width of the screen (they were 4K on a 720p interface), and the palette is read from a small copy |
| `ui/components/TitleOrLogo.kt` | Logos are requested up to 240 px high instead of at their original size |
| `app/build.gradle.kts` | `-Pfast`: the debug app built like a release (minified, not debuggable), to measure speed on the TV |

### Genres as a row

| File | Why |
|---|---|
| `ui/detail/CollectionFolderTv.kt`, `ui/detail/CollectionFolderMovie.kt` | No genres tab, nor studios for shows |
| `ui/components/RecommendedTvShow.kt`, `ui/components/RecommendedMovie.kt` | Genres row, after what is being watched |
| `ui/components/RecommendedContent.kt` | Hook: that row is loaded by `GenresRow` |

### Skip forward

| File | Why |
|---|---|
| `preferences/AppPreference.kt` | Skips forward 10 seconds by default instead of 30, the same as back |
| `services/AppUpgradeHandler.kt` | Changes it on installs up to 1.1.2-97 that still had the old default |

### One card per show

| File | Why |
|---|---|
| `ui/components/RecommendedTvShow.kt` | "Recently released" and "Recently added" of a TV library list shows instead of episodes: by premiere date, and by when an episode was last added |

### Turn off PC

| File | Why |
|---|---|
| `ui/nav/NavDrawer.kt` | Hook: `PowerOffNavItem()` above Settings |

### Automatic updates

| File | Why |
|---|---|
| `MainActivity.kt` | Hooks in `onStart` (check, instead of upstream's "update available" message) and `onStop` (install) |
| `MainContent.kt` | Hook: `AutoUpdateOverlay()`, the "Update ready" dialog |
| `preferences/AppPreference.kt` | The default update URL is this fork's releases |
| `AndroidManifest.xml` | `UPDATE_PACKAGES_WITHOUT_USER_ACTION` permission and `AutoUpdateReceiver` |

## Dynamic home design

- Rows are built as regular upstream `HomeRowConfig`s (mostly `GetItems`), so upstream's loading,
  rendering and "view more" grid work unchanged.
- Each row holds a single type (movies or series). Exception: the pinned
  "Continue watching + Next up" row stays mixed on purpose.
- When enabled, the rows configured in upstream's home settings are ignored but kept; turning the
  setting off restores them.

- Cache-backed rows report an equivalent `GetItems` query as their config, used only by "view more".
- Tunable parameters live in `recommendations/RecommendationTuning.kt`.

### LibraryCache

- Own Room database (`recommendations`), separate from upstream's `AppDatabase` so upstream schema
  migrations never conflict. It only holds re-fetchable data, so schema changes are destructive.
- One set of rows per user; all requests are made as that user so the server applies parental and
  library restrictions.
- First sync: full paged load of movies & series with lean fields (no `People`). Then:
  metadata via `MinDateLastSaved` every 6 h, watched/favorite state via `MinDateLastSavedForUser`
  every 2 min at most, and a daily IDs-only reconcile to drop deleted items.
- The server treats zone-less dates as UTC; incremental queries overlap by 1 h for clock skew.

### UserProfileBuilder (`recommendations/profile`)

- Weights each watched/favorite item: recency decay (half-life 90 days), favorite bonus, play count
  bonus; in-progress movies (≥ 20 %) count half. Watched episodes are aggregated into their series.
- Dimensions: genre, decade, studio, tag, actor, director, each normalized so the top value is 1.
- `People` is only fetched for watched items, and stored per item so it's fetched once.
- Building also fetches the item IDs of the top actors/directors and `/Items/{id}/Similar` of the
  most recently watched items, and stores them in the profile, so every dynamic row is served from
  the cache and opening the home adds no requests.
- `/Similar` has no minimum (sharing a single genre is enough, so small libraries get nearly
  everything), so its results are re-scored locally: points for shared genres, tags, studios,
  actors, directors and decade, filtered by `SIMILAR_MIN_SCORE`. This fetches `People` for the
  similar items too (at most 30 per seed, stored per item).
- `TasteProfile.CURRENT_VERSION`: bump it when the computation changes so stored profiles are rebuilt.
- Recomputed once a day, or when the most recently finished item changes (a `limit=1` check at most
  every 2 min). Stored in the recommendations database.

### Row selection (`recommendations/rows`)

- Templates: genre, decade, studio, actor, director, because you watched, highly rated not watched,
  something short, rediscover. Each candidate is a single type.
- Score = affinity × f(unwatched count) × daily noise; candidates under 5 unwatched items are dropped.
- Greedy MMR-style selection with a cap per template; repeating items of selected rows is penalized,
  not forbidden (an actor's movies are often all in a genre row).
- One exploration row: a genre with low affinity that still has unwatched items.
- Within rows: unwatched first, then profile similarity & rating with some daily variation.
- Seed: `hash(userId:date)`, so rows are stable for the day and the same on every TV.
- Profiles without history get the fixed genre rows + highly rated rows.
- Covered by `app/src/test/.../recommendations/RowSelectorTest.kt`.

### TV channels (`recommendations/channels`)

- Two Android TV home screen channels, "Recommended movies" and "Recommended series" (one type each),
  updated by upstream's hourly `TvProviderWorker`.
- Items: unwatched items of the best scoring candidates interleaved (`RowSelector.forYou`), from the
  cache & stored profile, so no extra requests.
- Only the fork's channels' programs are replaced; the channels are removed when the dynamic home is
  turned off.

### Phases

1. **Done** – pinned rows: Continue watching + Next up, Recently added movies, Recently updated series
2. **Done** – LibraryCache + fixed genre rows (top genres by unwatched count, per type)
3. **Done** – UserProfileBuilder + per-profile dynamic row selection, diversity & exploration
4. **Done** – "Recommended movies/series" TV channels

## Building

The build derives the version from `git describe --tags --match=v*`, so the repo needs upstream's tags
(`git fetch upstream --tags`) or at least a local `v1.1.2` tag on upstream's release commit.

## Wake-on-LAN

Wakes the PC that hosts the server from the TV app.

- Settings → Advanced → Wake-on-LAN: the PC's MAC address, plus an optional broadcast address
  (`host` or `host:port`, default `255.255.255.255:9`; a subnet broadcast like `192.168.1.255` if the
  router drops the global one). The MAC is never written in the code: no default, entered on the TV,
  stored only in the on-device preferences, never logged. Blank or invalid MAC = feature off.
- Every time the app comes to the foreground (`appStart`: launch, `onRestart`, new intent), the magic
  packet (6 × `0xFF` + the MAC 16 times, UDP broadcast, sent 3 times) goes out, then the most recent
  server is checked with `GET /System/Info/Public` (3 s timeout). No server changes are needed.
  While Jellyfin starts it already answers that, with `StartupWizardCompleted = false`: not up yet.
- If it doesn't answer: full screen "Waking up your PC…", polling every 3 s (packet re-sent every
  5 polls) until it answers with the right server Id, then startup continues on its own. After 3 min:
  "Try again" / "Continue anyway". If a user was already active, home is reloaded after waking.
- "Wake PC" button (only shown when a MAC is set) on the user selection screen and its
  can't-connect error; it reloads the user list once the server answers.
- Test on the real TV: the emulator's NAT doesn't pass LAN broadcasts.

## Turn off PC

"Turn off PC" in the side menu, only shown when a Wake-on-LAN MAC is set. It sends
`POST http://<server host>:47801/v1/off` with the user's Jellyfin token and the device Id to `auto-off`,
a separate program on the server's PC. That program decides: it refuses, with reasons, if another device
is using Jellyfin. When it accepts, the app closes, and opening it again wakes the PC.

## Releases and automatic updates

Releases are published on GitHub with `./release.sh`, from `main` and once pushed. Nothing else publishes:
upstream's "Create release" and "Development build" workflows are disabled in the fork's Actions settings.

- `./release.sh --build-only` builds and signs the APKs into `build/release/` and publishes nothing.
- The release is named like `git describe` (`v1.1.2-44-gabc1234`), which `Version` can compare. The tag is
  `fork-...`, never `v...`: the build takes the version from `v*` tags.
- In `~/.config/wholphin-release/`, never in git: `release.keystore` (alias `wholphin`),
  `certificate.sha256` (written by the script the first time, so a release with another key is refused) and
  the optional `private.txt` (texts that must not be published, one per line).
- **If the key is lost, installed apps can't be updated**, only uninstalled and installed again.

In the app (only release builds: the debug build finds no `-debug` APK in the releases):

- When it opens and "check for updates" is on, it downloads a newer release into its private files.
- Android 12+: installed without asking 5 s after leaving the app, unless music or an external player is on.
- Older Android, or if Android wants a confirmation: "Update ready" dialog, never over a video.
- "Cancel", or a failed install: not tried again until the app is restarted.
- A saved update URL that is still upstream's is replaced: those APKs have another signature.

## Glass skin

Looks like the glass of Windows 7, with bits of the PlayStation 3 and Xbox 360 menus. `skins/GlassFrost.kt` makes the bitmaps,
`GlassStage.kt` draws them and `GlassPages.kt` has the pages.

- Nothing is blurred while drawing. Each backdrop is blurred once, in the background, into a 320 px wide bitmap (`frost`) that already
  has the dark tint, the streaks of light and some grain. The GPU stretches it. It is read from the backdrop in Coil's disk cache, so
  the server gets no more requests.
- `GlassBackdrop` draws the sharp picture and one sheet of glass over it. Pages say where the sheet starts with `glassSheetTop` or
  `GlassSheetSide`, and it follows the scroll without recomposing. `Modifier.frosted` is for what floats over the picture.
- Without a picture there is a wave, with a color for each month. It doesn't move.
- `GlassTest` checks that text has a contrast of 4.5:1 over any picture, white included.
