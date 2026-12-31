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
- Memory is stored as 32-bit words in reverse byte order. The byte at `X` in a Nintendo 64 address is at `X ^ 3`,
  a 16-bit value at `X ^ 2`; 32-bit values stay where they are.

Write original titles, descriptions and rules. Don't copy RetroAchievements' sets.

Run `ae-bridge/test/run.sh` after any change. It plays made-up moments through the real rules; add the
new ones there. It can't prove the addresses are right: only playing the game can.

Ocarina of Time's layout comes from the [decompilation](https://github.com/zeldaret/oot) (`include/save.h`,
`play_state.h`) and the [CloudModding wiki](https://wiki.cloudmodding.com/oot/Save_Format).

How it runs: `jni/AchievementTracker` starts with a game, `ae-bridge/src/achievements.cpp` checks the rules for
each picture shown, and `achievement/UnlockStore` saves unlocks on the device. Achievements are off with cheats or
netplay. Loading a save state unlocks nothing by itself.
