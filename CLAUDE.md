# Mupen64 Afterscore Edition

- After changing how a screen looks, send the owner screenshots of it. Run
  `./gradlew :app:testDebugUnitTest`; `AppScreensTest` and the other screen tests open the real screens
  and save pictures to `app/build/screenshots`. Add a test for any new screen. The emulator engine
  can't run there, so gameplay and the pause menu need a phone.
- The look is vaporwave: use the `app_*` colours in `values/colors.xml` (pink titles, cyan details, purple cards).
- The owner is building their own achievement system. Don't bring RetroAchievements back or copy its sets.
  Every achievement needs an icon that fits it, made from the game's own art on the player's device. Never use a flat texture as
  a thing in an icon (a pasted square of a board's paint, a door that's only a panel): show real 3D models or the game's drawn pictures. Never add
  game artwork to this repository. After changing achievements, run `ae-bridge/test/run.sh` and read [docs/achievements.md](docs/achievements.md).
