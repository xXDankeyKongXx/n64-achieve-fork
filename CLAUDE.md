# Mupen64 Afterscore Edition

- After changing how a screen looks, send the owner screenshots of it. Run
  `./gradlew :app:testDebugUnitTest`; `AppScreensTest` and the other screen tests open the real screens
  and save pictures to `app/build/screenshots`. Add a test for any new screen. The emulator engine
  can't run there, so gameplay and the pause menu need a phone.
- The look is vaporwave: use the `app_*` colours in `values/colors.xml` (pink titles, cyan details, purple cards).
- The owner is building their own achievement system. Don't bring RetroAchievements back or copy its sets.
  After changing achievements, run `ae-bridge/test/run.sh` and read [docs/achievements.md](docs/achievements.md).
