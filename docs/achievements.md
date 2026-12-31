# Achievements

Each game has one file in `app/src/main/assets/achievements`. The app finds it by the game's exact
version, so any version not listed gets no achievements.

- `versions`: the MD5 of each version, and where it keeps its `save` data and the current scene (`play`).
  MD5s are in `mupen64plus.ini`.
- `achievements`: `id` (never change it: unlocks are saved under it), `title`, `text`, `points`, and `rule`.
- `rule` uses [rcheevos](https://github.com/RetroAchievements/rcheevos)' format. The app only uses that
  library to check rules; it never contacts RetroAchievements. `{save+A4}` is an address in the save
  data. `{playing}` is the file's own condition for "a saved game is being played", which keeps the title
  screen and opening a file from counting.
- The rule `all` means every other achievement in the game. It isn't saved, so when achievements are added it
  locks again until the player has those too. Each game should end with one.
- Memory is stored as 32-bit words in reverse byte order. The byte at `X` in a Nintendo 64 address is at `X ^ 3`,
  a 16-bit value at `X ^ 2`; 32-bit values stay where they are.

## Icons

Every achievement has an icon made from the game's own art, and it shows what the achievement is about:
usually the reward, with a smaller clue such as the item used to get it. Locked ones are grey.

The app and this repository contain no artwork from games. The first time a game or its list is opened,
`achievement/AchievementIcons` makes the icons from the player's own copy and keeps them on the device.
If that fails, trophies show instead.

- `files` (in each version): where the ROM's list of files (`dmadata`) starts.
- `art`: pictures in the ROM: the number of the `file`, where it is `at` in that file (hexadecimal), and its
  `format` and size.
- `icon`: `back` has the top and bottom background colours. `layers` are drawn in order: art name, left, top,
  width and height on a 64 × 64 square, then an optional colour for white art.

`ZeldaRom` reads Ocarina of Time. Majora's Mask uses the same kind of file list; other games store pictures
differently and need their own reader. Ocarina's positions come from the decompilation's `assets/xml` and
`baseroms/*/segments.csv` (a file's number is its line there, counting `makerom` as 0).

Write original titles, descriptions and rules. Don't copy RetroAchievements' sets.

Run `ae-bridge/test/run.sh` after any change. It plays made-up moments through the real rules; add the
new ones there. It can't prove the addresses are right: only playing the game can.

Ocarina of Time's layout comes from the [decompilation](https://github.com/zeldaret/oot) (`include/save.h`,
`play_state.h`) and the [CloudModding wiki](https://wiki.cloudmodding.com/oot/Save_Format).

How it runs: `jni/AchievementTracker` starts with a game, `ae-bridge/src/achievements.cpp` checks the rules for
each picture shown, and `achievement/UnlockStore` saves unlocks on the device. Achievements are off with cheats or
netplay. Loading a save state unlocks nothing by itself.
