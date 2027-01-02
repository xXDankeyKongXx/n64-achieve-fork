# Handoff

Mupen64 Afterscore Edition is an Android N64 emulator with its own achievements. It is the first app of **Afterscore**, a free
achievement service the owner is building: original achievements, games recognised by their ROM, and later accounts, friends and other consoles.
It is a fork of N64 Achieve, which is a fork of M64Plus FZ. Work goes straight to `main`.

**Read in this order:** this page, then [CLAUDE.md](CLAUDE.md) (the owner's rules; they apply to people too), then
[docs/achievements.md](docs/achievements.md) (how achievements and icons work).

## Settle these first

1. **The signing key.** Android only installs an update signed with the same key. Every test build, and the GitHub build, must use the one whose
   SHA-256 starts `c4a622a0`. The owner has saved it; ask them for it if you need to build updates for their app. It goes in
   `~/.android/debug.keystore` (back up any file already there). Never commit it or post it: its password is Android's standard one and doesn't protect it.
2. **The GitHub build needs that key.** The owner adds it as the repository secret `DEBUG_KEYSTORE`, as base64 text. The build stops if the
   secret is missing or is another key. It has never run, so try it before the first release.
3. **The app ID.** Test builds are `org.n64achieve.fork.debug`; a release is `org.n64achieve.fork`. They are separate apps, so a release won't update the
   owner's test app or carry its achievements over. Decide on the final ID, and how testers move, before the first release. It can't change later.

## Where it stands

| Game | Versions | Achievements | Points |
|---|---|---|---|
| Banjo-Kazooie | USA 1.0 | 58 | 1,260 |
| Beetle Adventure Racing! | USA | 28 | 720 |
| Bomberman 64 | USA | 34 | 835 |
| Chameleon Twist | USA 1.1 | 39 | 585 |
| Diddy Kong Racing | USA 1.0, USA 1.1, Europe 1.0, Europe 1.1, Japan | 27 | 615 |
| Glover | USA | 37 | 900 |
| Iggy's Reckin' Balls | USA | 43 | 760 |
| The Legend of Zelda: Majora's Mask | USA | 41 | 920 |
| The Legend of Zelda: Ocarina of Time | USA 1.0, USA 1.1, USA 1.2 | 32 | 705 |
| Magical Tetris Challenge | USA | 32 | 745 |
| Mario Kart 64 | USA | 41 | 710 |
| The New Tetris | USA | 33 | 975 |
| Rocket: Robot on Wheels | USA | 52 | 740 |
| Snowboard Kids 2 | USA | 46 | 815 |
| Tonic Trouble | USA 1.1 | 42 | 705 |
| Super Mario 64 | USA | 50 | 715 |
| Super Smash Bros. | USA | 43 | 830 |
| **Total** | 17 games | **678** | **13,535** |

Every achievement has an icon made on the device from the player's own game, and each game has a specially framed one for getting all the others.

Also working:

- Pop-ups, a list in the game menu and pause menu, and a count on each game in the library.
- A profile that stays on the device: name, picture, 5 chosen achievements, recent games and a milestone badge.
- Folders, renaming, own box art, a BPS patcher for romhacks, and separate portrait and landscape controls.

Not done:

- Nothing is online: no accounts, friends, messages or leaderboards.
- Nothing has been published, and the GitHub build has never run.
- **Little has been tested on a phone.** As far as we know, no game has been played through with its achievements. What was and wasn't
  checked is in [docs/achievement-checks.md](docs/achievement-checks.md).

## Good first jobs

1. Play on a phone with the [phone checklist](docs/phone-test-checklist.md). This is the biggest gap.
2. Settle the app ID with the owner, and try the GitHub build once the secret is set.
3. Add the next game.

## Next

The owner's plan, in this order:

1. **More N64 games.** Next are Pokémon Stadium (USA; only what's possible with rental Pokémon) and Mario Tennis (USA). Neither is started: the
   ROMs are needed first. Romhacks can have sets too; the owner hasn't chosen one. Smash Racers, the owner's Diddy Kong Racing mod,
   would need its own set and a new version entry for every build.
2. **Online accounts,** so unlocks are saved to a profile, including those earned offline before. Then a Friends tab that opens Add Friend (search by
   name), Online, Offline and Blocked, with messages; a Leaderboards tab for all players; privacy (public, friends or private); GIPHY
   and checks on uploaded pictures. The owner made a Supabase project (ask them for its address); the app doesn't use it. This is on hold until they say so.
3. **Afterscore as a hub:** one library for all consoles that opens a game in the right emulator app, or shows where to download it.

## Adding a game

1. Get the owner's own ROM and its MD5. ROMs, and pictures taken from them, never go into this public repository.
2. Write original achievements: titles, texts, goals and points. Don't look at RetroAchievements' sets. Leave out any that need a second player, as one player must be able to get them all.
3. Find the addresses. A public decompilation is the best source; check them in the running game.
4. Add `app/src/main/assets/achievements/<game>.json`, and a reader for its art (`achievement/<Game>Rom`, listed in `GameArt`) with a test.
5. Add `ae-bridge/test/<game>.cpp`, which plays made-up moments: each rule must unlock when it should, and not on the title screen, in demos, after losing or with the game's cheats.
6. Look at every icon with `RealRomsTest` (see [docs/achievements.md](docs/achievements.md)). Each needs real 3D models or drawn pictures, never a flat texture as a thing.
7. Try the rules in the real game. The scripts used for this so far aren't in the repository.
8. Update the README, this page, `docs/achievements.md`, `docs/achievement-checks.md` and the phone checklist.

Never change an achievement's `id` after players have it, as unlocks are saved under it.

An Android emulator has run the core's test ROM with test achievements, upright, sideways and turned in between.

## How the library and controls work

Touch layouts: a touchscreen profile holds both. Portrait keys start with `portrait-` and are only
written once portrait is first changed; until then it uses the landscape layout. See `profile/TouchscreenLayout`.

Controller mappings work the same way: `ControllerProfile` keeps a `portrait-map`, used while
`portraitMapping` is true. Dead zone and sensitivity are shared. The tabs are in
`ControllerProfileActivityBase`. When the phone turns, `GameActivity.onStop` lets go of held buttons,
as their release would be read with the other mapping.

Before a game starts, `GalleryActivity.chooseOrientation` asks for landscape or portrait. `GlobalPrefs.displayOrientation`
is then the answer. With "Ask before each game" off in the display settings, or on a television, it is the setting.

Names and box art:

- `util/GameLooks` saves the player's names and pictures in `files/looks`, by MD5, apart from
  `romInfoCache.cfg`, so a new scan doesn't lose them. `GalleryRefreshTask` applies them. Only
  `displayName` changes: saves are kept under `goodName`.
- "Change cover art" in a game's settings uses the same pictures.

Romhacks:

- "Patch ROM (BPS)" in a game's side menu. `util/BpsPatch` applies the patch and `util/PatchedRoms` saves the new
  ROM in `files/patched`, as the app may only read the games folder. A scan can't find it there, so
  `CacheRomInfoService` keeps those games when it clears the library. Removing one deletes its file.
- The emulator guesses how an unknown game saves, so `PatchedRoms.prepare` adds the original game's save type to
  `mupen64plus.ini` before it starts.
- A romhack has its own MD5, so it can have its own achievements: see "Romhacks" in docs/achievements.md.

Folders:

- `util/GameFolders` holds the rules and saves `files/folders/folders.json`. `LibraryDrag` does the
  dragging. `FolderEditActivity` makes, renames and deletes folders. `GalleryActivity.arrange` builds the list.
- Dragging a game onto the open folder's name takes it out. The game's side menu also has "Move to folder".
- Holding a game used to start it. It still does on a television. On a phone, tap it and choose Resume.

## Where the code is

Under `app/src/main/java/paulscode/android/mupen64plusae`, unless it says otherwise:

- `achievement`: sets, icons, each game's art reader, pop-ups, `UnlockStore` (saved unlocks) and `Milestone` (badges, 1,000 to 50,000 points).
- `jni/AchievementTracker` and, at the top of the repository, `ae-bridge/src/achievements.cpp`: check the rules while a game runs.
- `player`: the player's profile. `profile/ProfileActivity` is something else: emulator presets.
- `util/AppUpdate`: updates from this repository's GitHub releases.
- The app's look: `app_*` colours in `values/colors.xml`, and the Chakra Petch font in `res/font`.
- The save folder is still called `N64AchieveFork`, so test installs keep their data.

## Building

Use JDK 21, the Android SDK, NDK 30.0.16248370 and CMake 3.22.1. On Linux, also install `file` and `gawk`.

```
./gradlew :app:testDebugUnitTest     # also saves screenshots to app/build/screenshots
sh ae-bridge/test/run.sh            # checks every game's achievement rules
./gradlew :app:assembleDebug -Pandroid.injected.build.abi=arm64-v8a -Pandroid.injected.testOnly=false
```

- **Keep `testOnly=false`.** Choosing one ABI otherwise marks the app "test only", and phones refuse to install it.
- **Signing:** your build is signed with your own computer's key, so it won't install over the owner's app. Don't uninstall
  theirs to get around that: it deletes their data. See "Settle these first".
- **Test screens:** `TestLibrary` makes a library of invented games. `ShadowCoreInterface` stands in
  for the emulator engine.
- **HTTP 429 from Maven Central while building:** add Google's mirror,
  `https://maven-central.storage-download.googleapis.com/maven2`, in your own `~/.gradle/init.d`.
- **Running games without a phone:** build with `abi=x86_64` and add a temporary achievements file for
  `m64p_test_rom.v64` with a rule such as `1=1.100.`, which fires after 100 pictures. Android's emulator runs without
  hardware support if `ANDROID_I_WANT_MY_TCG=yes` is set; then set `ro.hw_timeout_multiplier` to 20 and restart
  Android, or it times out. The small `atd` images also need `debug.hwui.drawing_enabled` set to 1 to draw the app.
- **The game screen has two layouts,** `layout` and `layout-land`. Test changes to it both ways.
- **Dragging tests:** keep the `ShadowChoreographer` lines, or a drag to the top edge never ends.

## Before a release

1. Finish "Settle these first", and have the owner try the app with the [phone checklist](docs/phone-test-checklist.md).
2. Raise `versionCode` and `versionName` in `build_common/version_common.gradle`. Every test build so far is 3.0.401.
3. Check [the 3.0.401 notes](release-notes/3.0.401.txt), then follow
   [Publishing](docs/superpowers/specs/2026-12-30-in-app-updates-design.md).
