# Fork notes

Personal fork of [Wholphin](https://github.com/damontecres/Wholphin), based on upstream `v1.1.2`, with upstream `main` merged in
(last merge: `9a63c016`, 2026-12-16).

To keep merging upstream easy, fork-only code lives in its own packages/files, and changes to
upstream files are limited to small, commented hooks (look for `// Fork:` comments). Every upstream
file touched is listed below with the reason.

## Fork-only files

| Path | Purpose |
|---|---|
| `app/src/main/java/.../wholphin/recommendations/` | Dynamic home & per-profile recommendations |
| `app/src/main/res/values*/strings_recommendations.xml` | Strings for the dynamic home (prefixed `rec_`) |
| `FORK_NOTES.md` | This file |

## Upstream files touched

### User selection screen (splash screen, login disclaimer, passwordless login)

| File | Why |
|---|---|
| `ui/setup/SwitchUserViewModel.kt` | Fetch server branding (splash screen URL, login disclaimer); `tryLoginWithoutPassword` |
| `ui/setup/SwitchUserContent.kt` | Splash background + scrim; try empty password before showing the login dialog; loading indicator while logging in |
| `ui/setup/UserList.kt` | Show the login disclaimer above the switch servers button |
| `proto/WholphinDataStore.proto` | `InterfacePreferences.show_server_splashscreen` (field 17: upstream took 16 for `card_interface_preferences`) |
| `preferences/AppPreference.kt` | `ShowServerSplashscreen` setting, listed in Advanced → Interface |
| `preferences/AppPreferencesSerializer.kt` | Default (`true`) of `show_server_splashscreen` for new installs |
| `services/AppUpgradeHandler.kt` | Enable `show_server_splashscreen` when upgrading from ≤ 1.1.2-17 (last fork build that stored it in field 16) |
| `res/values/strings.xml`, `res/values-es/strings.xml` | Splash screen setting & "Logging in as…" strings |

### Dynamic home

| File | Why |
|---|---|
| `ui/main/HomeViewModel.kt` | Hooks: `loadHomeRows` asks `HomeRowsProvider` for the rows (dynamic home rows, or the configured rows unchanged when disabled), and asks `HomeRowsProvider.cachedRow` for a row's items before fetching it from the server, so cache-backed rows make no requests |
| `proto/WholphinDataStore.proto` | `HomePagePreferences.disable_dynamic_home`, inverted so the feature is on by default without a migration |
| `preferences/AppPreference.kt` | `DynamicHome` setting, listed in Advanced → Interface |
| `test/.../test/TestHomeRowJobs.kt` | Pass-through `HomeRowsProvider` mock for the extra `HomeViewModel` constructor parameter |
| `services/tvprovider/TvProviderWorker.kt` | Hook: update the recommendation channels right after `addOtherChannels()`, which deletes all of the app's preview programs on every run |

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

## Planned: Wake-on-LAN (not started)

Wake the PC that hosts the server from the TV app.

- One global setting: the MAC address, plus an optional broadcast address and port (default
  `255.255.255.255:9`; a subnet broadcast like `192.168.1.255` if the router drops the global one).
  The MAC is never written in the code: no default, entered in the app's settings, stored only in the
  on-device preferences, and never logged.
- Send the magic packet (6 × `0xFF`, then the MAC 16 times, over UDP broadcast) every time the app
  comes to the foreground. Not on login: login needs the server already up, and on Android TV it's
  unclear when the app was really killed. Sending to a PC that's already on is harmless.
- Know when the server is up by polling `GET /System/Info/Public` (`systemApi.getPublicSystemInfo()`,
  no auth) every ~3 s with a short timeout. It answers only once Jellyfin itself is ready, and its Id
  confirms it's the right server. Show "Waking up your PC…", continue to the user list on its own when
  it answers, and give up after ~2–3 min with an error.
- "Wake PC" retry button on the user selection screen and on the can't-connect-to-server error.
- Code in its own package with small `// Fork:` hooks, like the rest of the fork.
- Test on the real TV: the emulator's NAT doesn't pass LAN broadcasts.
