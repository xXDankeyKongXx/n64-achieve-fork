# Handoff, December 30, 2026

An Android N64 emulator with RetroAchievements (RA), forked from M64Plus FZ. Work goes straight to
`main`. The [README](README.md) says what the app does. [CLAUDE.md](CLAUDE.md) has the owner's
rules for screens: RA colours, and screenshots with every visual change.

## State

- All 103 app tests pass and the arm64 debug app builds. They were run just before this was written.
- **The app has never run on a phone or emulator.** Tests open the real screens on a computer, but
  can't run games. No real RA sign-in has been tried, and the GitHub build has never run.
- News, in-app updates, the new look, folders, Friends and Leaderboards haven't been reviewed by anyone else.
- RA hasn't approved the app, so hardcore unlocks may count as casual.

## In progress

This is what the owner asked for last.

| Request | State |
|---|---|
| Folder icon at the top of the library; name a folder and choose its picture | Done |
| Hold a game to drag it into order, or onto a folder | Done, not tried on a phone |
| News page: the player's RA picture next to the game pak. First tap shows their last 5 games in a grid, second tap opens their RA page | Done, not tried with a real account |
| Tap a game: rename it, choose its box art, see its achievements | Done, not tried on a phone or with a real account |
| Side menu: Friends, with each friend's score and last 5 games | Done, not tried with a real account |
| Side menu: Leaderboards | Done, not tried with a real account |
| Button mapping for both horizontal and vertical play | On-screen buttons and physical controllers done, not tried on a phone |

Friends, leaderboards and the profile, for anyone changing them:

- `util/RaPlayers` reads the data and `RaAccount` the saved sign-in and Web API key. `PlayersActivity`
  is the shared list for `FriendsActivity` and `LeaderboardsActivity`. `ProfilePanel` is on the news page.
- `util/RaRecentGames` loads friends' games one at a time as rows come into view, and waits when RA answers 429.
- `RaImages` shows web pictures and saves them in the cache folder for 30 days.
- The second tap also closes the games, so the next tap shows them again.
- Leaderboards also ranks the player among their friends. The owner didn't ask for that; it is there
  because it works without a key.

Touch layouts: a touchscreen profile holds both. Portrait keys start with `portrait-` and are only
written once portrait is first changed; until then it uses the landscape layout. See `profile/TouchscreenLayout`.

Controller mappings work the same way: `ControllerProfile` keeps a `portrait-map`, used while
`portraitMapping` is true. Dead zone and sensitivity are shared. The tabs are in
`ControllerProfileActivityBase`. When the phone turns, `GameActivity.onStop` lets go of held buttons,
as their release would be read with the other mapping.

Names, box art and achievements, for anyone changing them:

- `util/GameLooks` saves the player's names and pictures in `files/looks`, by MD5, apart from
  `romInfoCache.cfg`, so a new scan doesn't lose them. `GalleryRefreshTask` applies them. Only
  `displayName` changes: saves are kept under `goodName`.
- "Change cover art" in a game's settings uses the same pictures.
- `AchievementsActivity` needs only the sign-in (`patch` and `unlocks` on `dorequest.php`). RA adds
  made-up achievements, with IDs from 101000001, to warn about apps it doesn't know; `RaPlayers` drops them.

Folders, for anyone changing them:

- `util/GameFolders` holds the rules and saves `files/folders/folders.json`. `LibraryDrag` does the
  dragging. `FolderEditActivity` makes, renames and deletes folders. `GalleryActivity.arrange` builds the list.
- Dragging a game onto the open folder's name takes it out. The game's side menu also has "Move to folder".
- Holding a game used to start it. It still does on a television. On a phone, tap it and choose Resume.

### What RA allows

Read from RA's public source code, not yet tried with a real account, except that a bad key does get HTTP 401:

- **The normal sign-in is enough for** the player's picture and score, and up to 100 friends with
  their scores and *latest* game (`login2` and `getfriendlist` on `dorequest.php`).
- **The last 5 games, the top 10 and the player's rank need a Web API key.** Each player copies
  their own from their RA settings page into the app's RA settings. RA requires each player's own sign-in, so don't ship a shared key.
- RA's top list has only ten players.

## Building

Use JDK 21, the Android SDK, NDK 30.0.16248370 and CMake 3.22.1. On Linux, also install `file` and `gawk`.

```
./gradlew :app:testDebugUnitTest     # also saves screenshots to app/build/screenshots
./gradlew :app:assembleDebug -Pandroid.injected.build.abi=arm64-v8a -Pandroid.injected.testOnly=false
ae-bridge/test/run.sh                # C++ tests
```

- **Keep `testOnly=false`.** Choosing one ABI otherwise marks the app "test only", and phones refuse to install it.
- **Signing:** Android only installs an update signed with the same key. An app you build with your
  own key won't install over the owner's, and uninstalling theirs deletes its data. The key is a
  GitHub secret, `DEBUG_KEYSTORE`. Never commit it.
- **Test screens:** `TestLibrary` makes a library of invented games. `ShadowCoreInterface` stands in
  for the emulator engine.
- **HTTP 429 from Maven Central while building:** add Google's mirror,
  `https://maven-central.storage-download.googleapis.com/maven2`, in your own `~/.gradle/init.d`.
- **Dragging tests:** keep the `ShadowChoreographer` lines, or a drag to the top edge never ends.

## Before a release

1. The owner tries the app with the [phone checklist](docs/phone-test-checklist.md). It doesn't cover folders yet.
2. The repository must be public for in-app updates to work. The owner is still deciding on this, so ask them first.
3. Check [the 3.0.401 notes](release-notes/3.0.401.txt), then follow
   [Publishing](docs/superpowers/specs/2026-12-30-in-app-updates-design.md). Nothing has been published yet.
