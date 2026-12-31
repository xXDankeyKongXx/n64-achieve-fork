# N64 Achieve Fork

An N64 emulator for Android that will get its own achievement system. In development.
The achievement system isn't there yet.

- Current state and next steps: [HANDOFF.md](HANDOFF.md)

What it adds to M64Plus FZ:

- Folders for your games. Hold a game to drag it into order or onto a folder.
- Tap a game to rename it or give it your own box art.
- Separate on-screen button layouts and controller mappings for portrait and landscape.
- A new look, and updates from inside the app.

It has no RetroAchievements support: that was taken out to make room for its own system.

To publish a new version, follow
[Publishing](docs/superpowers/specs/2026-12-30-in-app-updates-design.md).
To build it, see [.github/workflows/build.yml](.github/workflows/build.yml).
Tests: `./gradlew :app:testDebugUnitTest`, which also saves screenshots to
`app/build/screenshots`. Before a release, go through the
[phone checklist](docs/phone-test-checklist.md).

Based on [M64Plus FZ](https://github.com/mupen64plus-ae/mupen64plus-ae) by its
authors; their README is in [README-M64PlusFZ.md](README-M64PlusFZ.md).
Licensed under the GPL; see [gpl-license](gpl-license). No games are included.
