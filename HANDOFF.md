# Handoff

Mupen64 Afterscore Edition: an Android N64 emulator with its own achievements, forked from N64 Achieve, which is itself a
fork of M64Plus FZ. Work goes straight to `main`. The [README](README.md) says what the app does.
[CLAUDE.md](CLAUDE.md) has the owner's rules.

## State

- The owner named this app **Mupen64 Afterscore Edition**. Afterscore is the achievement service. The app ID (`org.n64achieve.fork`), save folder
  (`N64AchieveFork`) and repository keep the old name, so test installs keep their data. Decide on the ID
  before the first release: it can't change later without losing players' data.
- Achievements work offline: 32 for Ocarina of Time (USA 1.0, 1.1, 1.2), 41 for Majora's Mask (USA), 27 for Diddy Kong Racing (all 5 versions), 34 for Bomberman 64 (USA), 43 for Super Smash Bros. (USA), 58 for Banjo-Kazooie (USA 1.0), 37 for Glover (USA), 28 for Beetle Adventure Racing! (USA), 32 for Magical Tetris Challenge (USA), 33 for The New Tetris (USA), 41 for Mario Kart 64 (USA), 50 for Super Mario 64 (USA), 52 for Rocket: Robot on Wheels (USA), 43 for Iggy's Reckin' Balls (USA) and 46 for Snowboard Kids 2 (USA), a list in the game menu and pause
  menu, pop-ups, and a count on every game in the library. Icons are made on the device from the player's own game. See [docs/achievements.md](docs/achievements.md).
- The Profile tab in the menu opens a small profile; "View full profile" opens the rest (package `player`). It is only on
  this device: name, round picture (GIFs move), 5 chosen achievements, last 5 games, full history, and a milestone badge
  (`achievement/Milestone`: 1,000 to 50,000 points). `profile/ProfileActivity` is something else: emulator presets.
- The whole app uses the Chakra Petch font (`res/font`), set in the themes.
- The owner plays on a phone. Ocarina of Time's first achievement was detected there and its icons work.
  Diddy Kong Racing's icons and addresses were checked with the real USA 1.0 game on a computer; no achievement
  has been earned in it yet. Majora's Mask's icons and 31 of its
  rules were checked with the real game on a computer (a filled save file, compared with the game's pause menu). Not checked
  there: the great spin, ranch, frogs, full notebook, first return, Goht unhurt and the three Majora ones. Bomberman 64's icons, memory
  layout, a real boss win and a real final-stage win (Draco's fight set to count as Sirius's) were checked the same way; nobody has played it through.
  Super Smash Bros.' icons and memory layout were checked the same way too, with real wins (enemies were moved off the stage or weakened first)
  for the first fight, Master Hand, Captain Falcon's challenge, Break the Targets and a VS battle. The other rules only ran on made-up data.
  Banjo-Kazooie's icons, memory layout, saving and loading, losing a life and entering the final battle were checked in the real game, with its
  progress filled in rather than played. Furnace Fun, the picture puzzles and beating Gruntilda only ran on made-up data.
  Glover's icons and memory layout were checked in the real game too. Leaving levels through their exits was real, but started from outside:
  a whole world with every Garib, the last boss, a bonus level and a placed crystal. The ball, potion, score, lives and time rules only ran on made-up data.
  Beetle Adventure Racing!'s icons and memory layout were checked in the real game: a race win with all 100 points, a record, a Continue and the end of
  the Novice circuit, first and second. A script moved the car and filled in some crates and points. The other tracks and circuits only ran on made-up data.
  Magical Tetris Challenge's icons and memory layout were checked in the real game: Mickey's whole story, Donald's on Expert, an Updown win, a lost
  battle, 4 lines at once, an all clear, lines and points in Endless Tetris and a win in Endless Magical Tetris. A script filled the boards. 5 lines at
  once, sent-back attacks, two players, a Continue, Minnie's and Goofy's stories and the higher totals only ran on made-up data.
  Mario Kart 64's icons and memory layout were checked in the real game, with its rules running along: a whole cup won with 36 points, the
  gold trophies of a class, a home win, a real rocket start, mini-turbos, coming back from 8th, the thunderbolt, the star, the ice, the castle,
  Time Trials before and after the ghost, and the title screen's races. A script drove and held the rivals back, and some moments were set in memory.
  Down to the Wire, Empty-Handed, 150cc and Extra trophies, and the other courses' ghosts were only checked with made-up memory.
  Super Mario 64's icons and memory layout were checked in the real game, with its rules running along: stars taken with and without being hurt,
  with one piece of power and out of a cannon, all 120 stars, the three cap switches, 150 coins, Yoshi, Hoot, the Koopa Shell, Metal Mario
  underwater, 30 seconds of flight, falling asleep, the clock and the title screen's demos. A script put Mario in place and filled in the
  save's other stars. The Bowser fights' ends, the slide and the lost cap were set in memory.
  Rocket: Robot on Wheels' icons and memory layout were checked in the real game: its rules ran along while a script moved Rocket to a booster pack,
  the DuneDog, HoverSplat, FinBot and SpiderRider. Real machine parts and a ticket were picked up, and the pause menu showed which bit is which
  ticket and move. The other tickets, Tinker's upgrades, the BeamLift, ShagFlyer, GliderBike and catching Jojo weren't played.
  Iggy's Reckin' Balls' icons and memory layout were checked in the real game: its rules ran along while a script moved racers to the finish, and
  the race wins, power-ups, a battle, Time Trial, Mix Up, Easy Street with ten gold medals and the Challenge with Lizzy unlocked. Every world was
  seen to save its win. No race was driven from start to finish by hand, and all ten worlds weren't won in a row.
  Snowboard Kids 2's icons and memory layout were checked in the real game: its rules ran along while a script put the player on the finish line, landed
  jumps, bought a board, had one painted and won battles. The courses, bosses, skill games and the demo were tried, but no race was played from start to finish by hand.
  The New Tetris' icons and memory layout were checked in the real game, with its rules running along: silver and gold squares, 65 and 85 lines at
  once, an empty board, the ends of Sprint and Ultra, a win over the Easy computer, the Mayan wonder, quitting and the demo. A script played, chose the
  pieces and filled in line totals and times. 4 squares, the other computers and the later wonders only ran on made-up data.
  In an Android emulator,
  the core's test ROM ran with test achievements, upright, sideways and turned in between. The GitHub build has never run.

## Next

The owner's plan, in this order:

1. More N64 games' achievements. Smash Racers, the owner's Diddy Kong Racing mod (private repository
   `dkr-smash-racers`), would need its own set, and a new version entry for every build.
2. Online accounts, so unlocks are saved to a profile. Then a Friends tab that opens Add Friend (search by name), Online,
   Offline and Blocked, with messages between players; a Leaderboards tab for all players; privacy (public, friends or
   private); GIPHY and checks on uploaded pictures. The owner writes the achievements; the
   service is free. The owner chose Supabase and made a
   project (ask them for its address); the app doesn't use it yet.
3. Afterscore as a hub: one library for all consoles that opens a game in the right emulator app, or shows
   where to download it.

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
- **Running games without a phone:** build with `abi=x86_64` and add a temporary achievements file for
  `m64p_test_rom.v64` with a rule such as `1=1.100.`, which fires after 100 pictures. Android's emulator runs without
  hardware support if `ANDROID_I_WANT_MY_TCG=yes` is set; then set `ro.hw_timeout_multiplier` to 20 and restart
  Android, or it times out. The small `atd` images also need `debug.hwui.drawing_enabled` set to 1 to draw the app.
- **The game screen has two layouts,** `layout` and `layout-land`. Test changes to it both ways.
- **Dragging tests:** keep the `ShadowChoreographer` lines, or a drag to the top edge never ends.

## Before a release

1. The owner picks the app's name and tries the app with the [phone checklist](docs/phone-test-checklist.md).
2. The GitHub build needs the signing key as the secret `DEBUG_KEYSTORE`. This repository doesn't have it yet.
3. Check [the 3.0.401 notes](release-notes/3.0.401.txt), then follow
   [Publishing](docs/superpowers/specs/2026-12-30-in-app-updates-design.md). Nothing has been published yet.
