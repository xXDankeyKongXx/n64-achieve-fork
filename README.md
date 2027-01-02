# Mupen64 Afterscore Edition

An N64 emulator for Android with its own achievements. In development.
Games with achievements: The Legend of Zelda: Ocarina of Time, The Legend of Zelda: Majora's Mask (USA), Diddy Kong Racing, Bomberman 64 (USA), Super Smash Bros. (USA), Banjo-Kazooie (USA 1.0), Glover (USA), Beetle Adventure Racing! (USA), Magical Tetris Challenge (USA), The New Tetris (USA), Mario Kart 64 (USA), Super Mario 64 (USA), Rocket: Robot on Wheels (USA), Iggy's Reckin' Balls (USA), Snowboard Kids 2 (USA), Tonic Trouble (USA 1.1) and Chameleon Twist (USA 1.1).

- New here? Start with [HANDOFF.md](HANDOFF.md): current state, next steps and how to work on it.

What it adds to M64Plus FZ:

- Achievements. [How they work](docs/achievements.md).
- A profile with your picture, points, badges, favorite achievements and last games. It stays on your device for now.
- Folders for your games. Hold a game to drag it into order or onto a folder.
- Tap a game to rename it or give it your own box art.
- Patch a game with a romhack's BPS file. The romhack becomes its own game in the library.
- Choose landscape or portrait before each game. The screen stays that way while you play.
- Separate on-screen button layouts and controller mappings for portrait and landscape.
- A new look, and updates from inside the app.

It has no RetroAchievements support; it has its own system.

To publish a new version, follow
[Publishing](docs/superpowers/specs/2026-12-30-in-app-updates-design.md).
To build it, see [.github/workflows/build.yml](.github/workflows/build.yml).
Tests: `./gradlew :app:testDebugUnitTest`, which also saves screenshots to
`app/build/screenshots`. Before a release, go through the
[phone checklist](docs/phone-test-checklist.md).

Based on [M64Plus FZ](https://github.com/mupen64plus-ae/mupen64plus-ae) by its
authors; their README is in [README-M64PlusFZ.md](README-M64PlusFZ.md).
Licensed under the GPL; see [gpl-license](gpl-license). No games are included.
