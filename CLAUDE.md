# N64 Achieve

- After changing how a screen looks, send the owner screenshots of it. Run
  `./gradlew :app:testDebugUnitTest`; `NewsActivityTest` and `AppScreensTest` open the real screens
  and save pictures to `app/build/screenshots`. Add a test for any new screen. The emulator engine
  can't run there, so gameplay and the pause menu need a phone.
- Colours follow retroachievements.org: use the `ra_*` colours in `values/colors.xml`.
