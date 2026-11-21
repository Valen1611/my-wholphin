# Fork notes

Personal fork of [Wholphin](https://github.com/damontecres/Wholphin), based on upstream `v1.1.2`.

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
| `proto/WholphinDataStore.proto` | `InterfacePreferences.show_server_splashscreen` |
| `preferences/AppPreference.kt` | `ShowServerSplashscreen` setting, listed in Advanced → Interface |
| `preferences/AppPreferencesSerializer.kt` | Default (`true`) of `show_server_splashscreen` for new installs |
| `services/AppUpgradeHandler.kt` | Enable `show_server_splashscreen` when upgrading from ≤ 1.1.2 |
| `res/values/strings.xml`, `res/values-es/strings.xml` | Splash screen setting & "Logging in as…" strings |

### Dynamic home

| File | Why |
|---|---|
| `ui/main/HomeViewModel.kt` | Hooks: `loadHomeRows` asks `HomeRowsProvider` for the rows (dynamic home rows, or the configured rows unchanged when disabled), and asks `HomeRowsProvider.cachedRow` for a row's items before fetching it from the server, so cache-backed rows make no requests |
| `proto/WholphinDataStore.proto` | `HomePagePreferences.disable_dynamic_home`, inverted so the feature is on by default without a migration |
| `preferences/AppPreference.kt` | `DynamicHome` setting, listed in Advanced → Interface |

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

### Phases

1. **Done** – pinned rows: Continue watching + Next up, Recently added movies, Recently updated series
2. **Done** – LibraryCache + fixed genre rows (top genres by unwatched count, per type)
3. UserProfileBuilder + per-profile dynamic row selection
4. (optional) "For you" TV channels

## Building

The build derives the version from `git describe --tags --match=v*`, so the repo needs upstream's tags
(`git fetch upstream --tags`) or at least a local `v1.1.2` tag on upstream's release commit.
