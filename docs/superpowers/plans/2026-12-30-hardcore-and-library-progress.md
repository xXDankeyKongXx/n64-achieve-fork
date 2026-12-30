# Hardcore Mode and Library Progress Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add enforced hardcore mode and per-game achievement progress to a fork of M64Plus FZ.

**Architecture:** `HardcorePolicy`, a plain Java class, decides what is allowed; `CoreService` consults it before every emulator command. `LibraryProgress` parses and joins two RetroAchievements responses; `LibraryProgressStore` fetches and caches them for the library.

**Tech Stack:** Java 17, Android (minSdk 28, compileSdk 37), C++ via NDK 30.0.16248370, rcheevos 12.5 (bundled), JNA, JUnit 4.13.2.

**Spec:** `docs/superpowers/specs/2026-12-30-hardcore-and-library-progress-design.md`

## Global Constraints

- Hardcore is on by default, and only active when signed in with achievements enabled.
- Rules are enforced in `CoreService`, not only in menus.
- Saving stays allowed in hardcore; fast-forward stays allowed.
- App ID `org.n64achieve.app`; name "N64 Achieve"; user agent must not contain `mupen64plus-ae`.
- Never log passwords, tokens or full request URLs/bodies containing them.
- User-visible text goes in `app/src/main/res/values/strings.xml`.
- `J` below means `app/src/main/java/paulscode/android/mupen64plusae`; `T` means `app/src/test/java/paulscode/android/mupen64plusae`.
- Unit tests: `./gradlew :app:testDebugUnitTest --tests '<class>'`. Full build: `./gradlew :app:assembleDebug`.

## Review Focus

1. Game started with an auto-save present and hardcore on: starts from the title screen. (Task 2)
2. Hardcore switched on while cheats or slow speed are active: both are cleared before the reset. (Task 3)
3. Server returns an error page or malformed JSON: library keeps cached counts and does not crash. (Task 5)
4. User signs out or changes account: the previous account's counts disappear. (Task 6)
5. Hash case differs between app and server: the game still matches. (Task 5)

---

### Task 1: Own identity and a verified baseline build

**Files:** Modify `app/build.gradle`, `app/src/main/res/values/strings.xml` and the launcher label in `app/src/main/AndroidManifest.xml`, `J/jni/RaphnetControllerHandler.java:58`, `J/jni/RetroAchievementsManager.java`, `J/persistent/RetroAchievementsPrefsActivity.java`, `J/game/GameActivity.java:1387`. Create `J/jni/RaHttp.java`. Test `T/jni/RaHttpTest.java`.

**Interfaces:** Produces `static String RaHttp.userAgent(String versionName, String androidRelease)`.

- [ ] Run the full build unchanged. Expected: BUILD SUCCESSFUL. If not, stop and fix the environment first.
- [ ] Write the failing test:
```java
assertEquals("N64Achieve/3.0.400 (Android 14)", RaHttp.userAgent("3.0.400 (beta)", "14"));
```
- [ ] Run `RaHttpTest`; expect failure: class missing.
- [ ] Implement: keep `versionName` up to the first space. Use it at all three User-Agent sites.
- [ ] Set the app ID and name. Build the USB permission action from `BuildConfig.APPLICATION_ID`.
- [ ] Delete the `Log.d` of the login response body (it contains the token).
- [ ] Run tests and the full build; both pass. `grep -rn 'mupen64plus-ae/' app/src/main/java` prints nothing.
- [ ] Commit: "Give the fork its own app ID and user agent".

### Task 2: Hardcore rules, enforced in the emulator service

**Files:** Create `J/jni/HardcorePolicy.java`, `T/jni/HardcorePolicyTest.java`. Modify `J/jni/CoreService.java`, `J/jni/CoreFragment.java`, `J/persistent/GlobalPrefs.java`, `app/src/main/res/xml/preferences_retroachievements.xml`, `strings.xml`.

**Interfaces:** Produces
- `HardcorePolicy(boolean active)`, `boolean isActive()`, `void setActive(boolean)` (volatile field)
- `boolean canLoadState()`, `canUseCheats()`, `canAdvanceFrame()`, `canUseGameShark()`, `boolean canSaveState()`
- `int clampSpeed(int percent)`
- `HardcorePolicy CoreService.getHardcorePolicy()`
- preference key `retroAchievementsHardcore`; `GlobalPrefs.retroAchievementsHardcore`

- [ ] Write failing tests. Active: the four `can…` checks for loading, cheats, frame advance and GameShark are false; `canSaveState()` true; `clampSpeed(50) == 100`, `clampSpeed(100) == 100`, `clampSpeed(250) == 250`. Inactive: all true; `clampSpeed(50) == 50`.
- [ ] Run `HardcorePolicyTest`; expect failure: class missing. Implement; expect pass.
- [ ] Add the switch to settings, default true in both the XML and `GlobalPrefs`. Title "Hardcore mode"; summary "Turns off cheats, loading save states and slow motion. Applies when a game starts."
- [ ] In `CoreService`, create the policy as active only when achievements are enabled, username and token are set, the preference is on, and netplay is off.
- [ ] When a game starts with the policy active, show "Hardcore mode is on. Saves won't load. You can turn it off in the pause menu."
- [ ] Guard `loadSlot`, `loadState`, the auto-save load before `emuStart`, the cheat loop, `setCustomSpeed`, `advanceFrame` and `emuGameShark`. The guard comes before `RetroAchievementsManager.loadProgress`.
- [ ] `loadSlot()` and `loadState(File)` return `boolean`. `CoreFragment` shows "Loading saves is off in hardcore mode" on false and must not show the "loading slot" message.
- [ ] Run tests and the full build; both pass. Commit: "Enforce hardcore rules in the emulator service".

### Task 3: Connect hardcore to RetroAchievements

**Files:** Modify `ae-bridge/src/ae_bridge.cpp`, `J/jni/AeBridgeLibrary.java`, `J/jni/RetroAchievementsManager.java`, `J/jni/CoreService.java`, `J/jni/CoreFragment.java`, `J/game/GameActivity.java`, `app/src/main/res/menu/game_drawer.xml`, `strings.xml`. Extend `T/jni/HardcorePolicyTest.java`.

**Interfaces:**
- Consumes `HardcorePolicy` from Task 2.
- Produces native and JNA `void rcheevosSetHardcoreEnabled(int)`, `int rcheevosCanPause()` (0 allowed, otherwise frames remaining); `static boolean HardcorePolicy.reportRichPresence(boolean preference, boolean hardcore)`; `void CoreService.setHardcore(boolean)`.

- [ ] Write failing test: `reportRichPresence` is false only for `(false, false)`. Run, implement, pass.
- [ ] Add the native functions, holding `g_ra_mutex`. Call set-hardcore from `RetroAchievementsManager.init` (new `boolean hardcore` parameter) before the game loads.
- [ ] `RC_CLIENT_EVENT_RESET` must reset the emulator as well as the client: add a Java callback `onResetRequested` that calls `CoreService.restart()` on the main thread.
- [ ] `setHardcore(true)`: disable every cheat added this session with `coreCheatEnabled(name, false)`, set speed to 100, activate the policy, then enable native hardcore (which raises the reset). `setHardcore(false)`: disable native hardcore, then deactivate the policy; no reset. Cheats stay off until the next launch.
- [ ] Add a checkable "Hardcore mode" pause-menu item. Turning it on confirms first: "Turn on hardcore mode? The game will restart and unsaved progress will be lost."
- [ ] In `CoreService.pauseEmulator` and the pausing half of `togglePause`, ask `rcheevosCanPause()` only for player-requested pauses. App backgrounding, dialogs and shutdown always pause. When refused, show "Wait a moment before pausing again".
- [ ] When the loaded set contains achievement ID 101000001 or higher, show its title once at game start plus "Unlocks may only count as casual."
- [ ] Run tests and the full build; both pass. Commit: "Connect hardcore mode to RetroAchievements".

### Task 4: Fix the stale achievement list

**Files:** Modify `ae-bridge/src/ae_bridge.cpp`.

- [ ] Move list building out of `ra_game_loaded_callback` into `static void ra_build_achievements_json(rc_client_t*)`, called by `rcheevosGetAchievementsJson()` each time; return `[]` when no game is loaded. Keep the JSON fields `t,d,p,b,u`.
- [ ] Make `esc` also escape control characters below 0x20 as `\u00XX`.
- [ ] Run the full build; passes. Phone check is in Task 7. Commit: "Rebuild achievement list on request".

### Task 5: Match library games to progress

**Files:** Create `J/util/LibraryProgress.java`, `T/util/LibraryProgressTest.java`. Modify `app/build.gradle` (`testImplementation 'org.json:json:20240303'`, because Android's own JSON classes are stubs in unit tests).

**Interfaces:** Produces
- `static Map<String,Integer> LibraryProgress.parseHashes(String json)`: `MD5List`, keys lower-cased
- `static Map<Integer,Counts> LibraryProgress.parseProgress(String json)`: `Response`
- `static final class Counts { final int total, casual, hardcore; }`
- `static String LibraryProgress.label(String md5, Map<String,Integer> hashes, Map<Integer,Counts> progress, boolean hardcore)`: null when unknown

Both parsers throw `org.json.JSONException` on malformed input or `Success: false`.

- [ ] Write failing tests using
`{"Success":true,"MD5List":{"ABCD":10003}}` and
`{"Success":true,"Response":{"10003":{"Achievements":80,"Unlocked":12,"UnlockedHardcore":5}}}`:
  label for `abcd` is `"12 / 80"` casual and `"5 / 80"` hardcore; an unknown hash gives null; a known game with no progress entry gives null; `"<html>"` and `{"Success":false}` throw.
- [ ] Run, implement, pass. Commit: "Match library games to achievement progress".

### Task 6: Show progress in the library

**Files:** Create `J/util/LibraryProgressStore.java`, `T/util/LibraryProgressStoreTest.java`. Modify `J/GalleryActivity.java`, `J/GalleryItem.java`, `J/persistent/RetroAchievementsPrefsActivity.java`, `app/src/main/res/layout/gallery_item_adapter.xml`.

**Interfaces:**
- Consumes `LibraryProgress` (Task 5), `RaHttp.userAgent` (Task 1).
- Produces `LibraryProgressStore(File dir, Fetcher fetcher)`; `interface Fetcher { String post(String form) throws IOException; }`; `boolean refresh(String user, String token)`; `String label(String user, String md5, boolean hardcore)`; `void clear()`.

- [ ] Write failing tests with a fake `Fetcher` and JUnit `TemporaryFolder`: refresh then label works; a new store on the same folder still labels; a failed or malformed fetch returns false and keeps old labels; `label` for a different user is null; `clear()` removes labels.
- [ ] Run, implement, pass. Requests: `r=hashlibrary&c=2` and `r=allprogress&u=…&t=…&c=2` to `https://retroachievements.org/dorequest.php`, URL-encoded, 10-second timeouts. Refetch hashes after 7 days. Write files via a temporary file and rename.
- [ ] Refresh on a background thread from `GalleryActivity.onResume`, at most once a minute, then update the grid. Skip when signed out or achievements are off.
- [ ] Add `@+id/raProgress` under the title; hidden when the label is null and on headings (cards are recycled, so set visibility every bind).
- [ ] Call `clear()` on sign-out and on successful sign-in.
- [ ] Run tests and the full build; both pass. Commit: "Show achievement progress in the library".

### Task 7: Phone test checklist and test build

**Files:** Create `docs/phone-test-checklist.md`. Modify `README.md`.

- [ ] Write the checklist: each hardcore block by menu and by controller shortcut; auto-save not resumed; restart on enabling; rapid pausing; a real unlock appearing in the pause-menu list; library counts signed in, offline and signed out; install beside M64Plus FZ.
- [ ] README: what this fork adds, credit to M64Plus FZ, GPL notice, casual-only note until approved.
- [ ] Run all unit tests and the full build. Copy the debug APK to `dist/` (git-ignored) for the user. Commit: "Add phone test checklist".
