# Handoff

An Android N64 emulator, forked from N64 Achieve, which is itself a fork of M64Plus FZ. Work goes
straight to `main`. The [README](README.md) says what the app does. [CLAUDE.md](CLAUDE.md) has the
owner's rules.

## State

- It is a separate app: ID `org.n64achieve.fork`, its own name, icon background and save folder
  (`N64AchieveFork`), so it installs next to N64 Achieve. The name is a working name; the owner
  hasn't chosen one. The ID can't change after a release without losing players' data.
- Everything for RetroAchievements is gone, including what M64Plus FZ had: sign-in, news, friends,
  leaderboards, hardcore mode, pop-ups in games, and the `rcheevos` library. Git history has it.
- **The app has never run on a phone or emulator.** Tests open the real screens on a computer, but
  can't run games. The GitHub build has never run.

## Next: the owner's own achievement system

It hasn't been designed. Ask the owner what it should do first. Useful places in the code:

- **Reading the game's memory:** the emulator core exports `DebugMemGetPointer`
  (`mupen64plus-core/upstream/src/api/m64p_debugger.h`); `M64P_DBG_PTR_RDRAM` gives the console's
  memory. `overrideAeVidExtFuncs` in `ae-bridge/src/ae_bridge.cpp` already opens the core.
- **Checking once per frame:** `VidExtFuncGLSwapBuf` in the same file runs for each picture shown,
  on the emulation thread. `isPaused` says if the game is paused.
- **Telling games apart:** each game has an MD5 (`mRomMd5` in `jni/CoreService`, `md5` in `GalleryItem`).
- **Save states:** `CoreService` saves and loads them in `saveSlot`, `loadSlot`, `saveState`,
  `loadState`, and the auto-save when a game starts. Anything counted during play may need saving with them.
- **Showing things:** `game/GameActivity` for the game screen, `menu/game_drawer.xml` for the pause
  menu, `menu/gallery_game_drawer.xml` for a tapped game, and `itemCount` in `gallery_item_adapter.xml`
  for text under a game. Only folders use that text now.

## How the library and controls work

Touch layouts: a touchscreen profile holds both. Portrait keys start with `portrait-` and are only
written once portrait is first changed; until then it uses the landscape layout. See `profile/TouchscreenLayout`.

Controller mappings work the same way: `ControllerProfile` keeps a `portrait-map`, used while
`portraitMapping` is true. Dead zone and sensitivity are shared. The tabs are in
`ControllerProfileActivityBase`. When the phone turns, `GameActivity.onStop` lets go of held buttons,
as their release would be read with the other mapping.

Names and box art:

- `util/GameLooks` saves the player's names and pictures in `files/looks`, by MD5, apart from
  `romInfoCache.cfg`, so a new scan doesn't lose them. `GalleryRefreshTask` applies them. Only
  `displayName` changes: saves are kept under `goodName`.
- "Change cover art" in a game's settings uses the same pictures.

Folders:

- `util/GameFolders` holds the rules and saves `files/folders/folders.json`. `LibraryDrag` does the
  dragging. `FolderEditActivity` makes, renames and deletes folders. `GalleryActivity.arrange` builds the list.
- Dragging a game onto the open folder's name takes it out. The game's side menu also has "Move to folder".
- Holding a game used to start it. It still does on a television. On a phone, tap it and choose Resume.

## Building

Use JDK 21, the Android SDK, NDK 30.0.16248370 and CMake 3.22.1. On Linux, also install `file` and `gawk`.

```
./gradlew :app:testDebugUnitTest     # also saves screenshots to app/build/screenshots
./gradlew :app:assembleDebug -Pandroid.injected.build.abi=arm64-v8a -Pandroid.injected.testOnly=false
```

- **Keep `testOnly=false`.** Choosing one ABI otherwise marks the app "test only", and phones refuse to install it.
- **Signing:** Android only installs an update signed with the same key. An app you build with your
  own key won't install over the owner's, and uninstalling theirs deletes its data. The key is a
  GitHub secret, `DEBUG_KEYSTORE`. Never commit it.
- **Test screens:** `TestLibrary` makes a library of invented games. `ShadowCoreInterface` stands in
  for the emulator engine.
- **HTTP 429 from Maven Central while building:** add Google's mirror,
  `https://maven-central.storage-download.googleapis.com/maven2`, in your own `~/.gradle/init.d`.
- **Dragging tests:** keep the `ShadowChoreographer` lines, or a drag to the top edge never ends.

## Before a release

1. The owner picks the app's name and tries the app with the [phone checklist](docs/phone-test-checklist.md).
2. The GitHub build needs the signing key as the secret `DEBUG_KEYSTORE`. This repository doesn't have it yet.
3. Check [the 3.0.401 notes](release-notes/3.0.401.txt), then follow
   [Publishing](docs/superpowers/specs/2026-12-30-in-app-updates-design.md). Nothing has been published yet.
