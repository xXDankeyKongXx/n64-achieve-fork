# Handoff, December 30, 2026

An Android N64 emulator with RetroAchievements (RA), forked from M64Plus FZ. Work goes straight to
`main`. The [README](README.md) says what the app does. [CLAUDE.md](CLAUDE.md) has the owner's
rules for screens: RA colours, and screenshots with every visual change.

## State

- All 82 app tests pass and the arm64 debug app builds. They were run just before this was written.
- **The app has never run on a phone or emulator.** Tests open the real screens on a computer, but
  can't run games. No real RA sign-in has been tried, and the GitHub build has never run.
- News, in-app updates, the new look and folders haven't been reviewed by anyone else.
- RA hasn't approved the app, so hardcore unlocks may count as casual.

## In progress

This is what the owner asked for last.

| Request | State |
|---|---|
| Folder icon at the top of the library; name a folder and choose its picture | Done |
| Hold a game to drag it into order, or onto a folder | Done, not tried on a phone |
| Friends and leaderboards data | `RaPlayers` reads it and is tested with made-up replies, but **no screen uses it yet** |
| News page: the player's RA picture next to the game pak. First tap shows their last 5 games in a grid, second tap opens their RA page | Not started |
| Side menu: Friends, with each friend's score and last 5 games | Not started |
| Side menu: Leaderboards | Not started |

Folders, for anyone changing them:

- `util/GameFolders` holds the rules and saves `files/folders/folders.json`. `LibraryDrag` does the
  dragging. `FolderEditActivity` makes, renames and deletes folders. `GalleryActivity.arrange` builds the list.
- Dragging a game onto the open folder's name takes it out. The game's side menu also has "Move to folder".
- Holding a game used to start it. It still does on a television. On a phone, tap it and choose Resume.

### What RA allows

Read from RA's public source code, not yet tried with a real account:

- **The normal sign-in is enough for** the player's picture and score, and up to 100 friends with
  their scores and *latest* game (`login2` and `getfriendlist` on `dorequest.php`).
- **The last 5 games, the top 10 and the player's rank need a Web API key.** Each player copies
  their own from their RA settings page. RA requires each player's own sign-in, so don't ship a shared key.
- RA's top list has only ten players.

### Suggested next steps

These are the previous plan, not decisions by the owner.

1. Add a Web API key setting next to the RA sign-in, hidden like a password and cleared on log out.
2. Add an image loader with a saved copy on disk. The app has no library for web pictures.
   `RaHttp.get` returns text, so it needs a version that returns bytes.
3. Build the profile picture, then Friends and Leaderboards. Without a key, show what the sign-in
   allows and explain how to add one.
4. Load friends' games one at a time as rows come into view, and slow down if RA answers 429.

`ic_person` and `ic_leaderboard` are ready for these screens and unused so far.

## Building

Use JDK 21, the Android SDK, NDK 30.0.16248370 and CMake 3.22.1. On Linux, also install `file` and `gawk`.

```
./gradlew :app:testDebugUnitTest     # also saves screenshots to app/build/screenshots
./gradlew :app:assembleDebug -Pandroid.injected.build.abi=arm64-v8a
ae-bridge/test/run.sh                # C++ tests
```

- **Signing:** Android only installs an update signed with the same key. An app you build with your
  own key won't install over the owner's, and uninstalling theirs deletes its data. The key is a
  GitHub secret, `DEBUG_KEYSTORE`. Never commit it.
- **Test screens:** `TestLibrary` makes a library of invented games. `ShadowCoreInterface` stands in
  for the emulator engine.
- **Dragging tests:** keep the `ShadowChoreographer` lines, or a drag to the top edge never ends.

## Before a release

1. The owner tries the app with the [phone checklist](docs/phone-test-checklist.md). It doesn't cover folders yet.
2. The repository must be public for in-app updates to work. The owner is still deciding on this, so ask them first.
3. Add folders to [the 3.0.401 notes](release-notes/3.0.401.txt), then follow
   [Publishing](docs/superpowers/specs/2026-12-30-in-app-updates-design.md). Nothing has been published yet.
