# Sideline: iOS → Android migration walkthrough

Source: `../NFL Sideline` (SwiftUI, ~15k lines). Target: this project (Jetpack Compose, Material 3, Kotlin coroutines/Flow).
Package and `applicationId` kept as `com.example.myapplication` (rename before publishing).

## Verification
- `./gradlew :app:assembleDebug :app:testDebugUnitTest` → BUILD SUCCESSFUL; 10/10 unit tests pass (`SidelineLogicTest`).
- Ran on the API 37 emulator against live ESPN data: NFL week 13 list, NHL day pages, a finished NFL game
  (Timeline / Key Moments / Stats / win probability), a pre-game NHL page (Lineups + injury report), My Teams,
  the team picker, and the "my team" re-theme.
- Shell builds need `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`.

## What maps to what
| iOS | Android | Used from |
|---|---|---|
| `ESPNClient` + `ESPNDTOs` (FlexString/Lossy) | `data/remote/EspnClient.kt` + `JsonExt.kt` (tolerant JsonElement readers), OkHttp | `GamesViewModel`, `GameDetailViewModel`, `TeamsViewModels` |
| `Game`, `Team`, `GameDetail`, `Player`, `MomentDetector` | `data/model/*` | everywhere |
| `ScoreboardCache` (cache files) | `data/ScoreboardCache.kt` | `GamesViewModel.ensureLoaded` |
| `LeagueDay` (6 AM rollover, Eastern keys) | `data/LeagueDay.kt` | `EspnClient.fetchScoreboard(day)`, `GamesViewModel.bootstrapDays` |
| `GameOrdering`, `Excitement`, `LiveHeat` | `data/GameOrdering.kt` | `GamesScreen.rankLive`, `GamesViewModel` polling |
| `SettingsStore`, `WatchlistStore`, last sport (UserDefaults) | DataStore: `data/prefs/Preferences.kt` | `MainViewModel` |
| `TeamThemeHost` | `SidelineTheme(sport, primaryTeam)` | `MainActivity` |
| `RootTabView` sport switcher + star + league menu | `ui/navigation/FloatingMenus.kt`, `HomeShell` | `SidelineNavHost` |
| `GamesView` + `WeekPager`/`GamesPage` + week/day scroller | `ui/games/GamesScreen.kt`, `WeekStrip.kt`, `GamesViewModel` (5 s polling while live) | Home |
| `CollegeFootballView` | same `GamesScreen` with `college = true` (15 weeks) | Home league menu |
| `LiveCardRows` / `RedZoneCard` | `ui/games/LiveCard.kt` (carousel, plays feed) | `GamesPage` |
| `GameRow`, helmets (bundled + remote) | `ui/components/GameRow.kt`, `TeamArt.kt`, `res/drawable-nodpi/helmet_*` | lists |
| `FootballField` | `ui/components/FootballField.kt` (Canvas) | `LiveCard`, `Scorebug` |
| `GameDetailView` (Timeline / Lineups / Stats / Box) | `ui/detail/GameDetailScreen.kt`, `DetailComponents.kt`, `GameDetailViewModel` | `GameRoute` |
| `WatchlistView`, `TeamPickerSheet`, `TeamRosterView`, `PlayerDetailView` | `ui/teams/*` | Home / `TeamRoute` / `PlayerRoute` |
| `SettingsSheet` (app settings + my team celebration) | `ui/settings/SettingsSheet.kt` | My Teams gear |
| `StadiumHaptics`, `Announcer`, `Celebrations` | `ui/effects/LiveEffects.kt` (Vibrator, TextToSpeech), `Celebration.kt` | `GameDetailScreen`, Settings preview |
| Share play (image) | Long-press a play → share text (ACTION_SEND) | `PlayRow` |
| `SimulatedLiveService` (`#if DEBUG`) | `src/debug/.../debugtools/SimulatedLiveGames.kt` (release gets a null stub from `src/release`) | `AppContainer` → `SportsRepository` → `EspnClient` |

## Not ported yet (needs decisions or external setup)
- **Live Activities / Dynamic Island + Firebase push function** → Android equivalent is an ongoing notification
  (Live Updates on Android 16+) driven by FCM. Needs an Android app registered in Firebase project `sideline-8e560`
  and backend changes in `Backend/functions/index.js`.
- **Home-screen widgets** (`SidelineWidget`) → Glance app widgets.
- **Sign in with Apple + Firestore cloud sync** (`AccountStore`, `CloudSync`, `AccountView`) → Firebase Auth
  (Google / Credential Manager) + Firestore; needs `google-services.json`.
- **Siri shortcuts** (`SidelinesIntents`) → App Actions / AppFunctions.
- **Basketball court & hockey rink shot maps**, animated players on the field, touchdown banner, play share *image*.
- **iPhone Duo layouts** (sidebar, two-column, closed-landscape) → adaptive layouts for foldables/tablets.
- `GameOrdering` "seen finishing" times are in memory only (iOS persisted them for 3 days).
- App icon still the template icon.

## Reference guides consulted
None of the skill's `references/*.md` guides were opened in this pass; patterns follow the SKILL.md invariants
(ViewModels + StateFlow, `collectAsStateWithLifecycle`, DataStore, type-safe Navigation, strings in `strings.xml`).
No dangerous runtime permissions are used (only INTERNET and VIBRATE, both install-time).
