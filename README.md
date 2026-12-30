# n64-emulator-with-retroachievements-for-mobile

An N64 emulator for Android with RetroAchievements built in, including
hardcore mode and achievement progress in the games library. In development.

- Current state and next steps: [HANDOFF.md](HANDOFF.md)
- Design: [docs/superpowers/specs](docs/superpowers/specs)
- Plan: [docs/superpowers/plans](docs/superpowers/plans)

What it adds to M64Plus FZ:

- Hardcore mode, on by default once you sign in. It blocks cheats, loading
  save states and slow motion.
- RetroAchievements news when the app opens, with your last 5 games behind your picture.
- Friends and leaderboards in the side menu.
- Tap a game to see its achievements, rename it, or give it your own box art.
- Achievement progress under each game in the library.
- Separate on-screen button layouts and controller mappings for portrait and landscape.
- New unlocks show in the pause-menu list straight away.

RetroAchievements has not approved this app, so unlocks may only count as
casual, even in hardcore mode.

The app offers new versions itself. To publish one, follow
[Publishing](docs/superpowers/specs/2026-12-30-in-app-updates-design.md).

To build it, see [.github/workflows/build.yml](.github/workflows/build.yml).
Tests: `./gradlew :app:testDebugUnitTest` and `ae-bridge/test/run.sh`. The first also
saves screenshots to `app/build/screenshots`. Before
a release, go through the [phone checklist](docs/phone-test-checklist.md).

Based on [M64Plus FZ](https://github.com/mupen64plus-ae/mupen64plus-ae) by its
authors; their README is in [README-M64PlusFZ.md](README-M64PlusFZ.md).
Licensed under the GPL; see [gpl-license](gpl-license). No games are included.
