# N64 emulator with RetroAchievements (Android): design

Status: approach and behaviour approved in conversation, 2026-12-30.
Base: mupen64plus-ae (M64Plus FZ), commit df39948b.

## Intent

An N64 emulator for phones with RetroAchievements built in: pick a games
folder, see progress on each game, sign in once, get pop-ups, and choose
hardcore mode. The reason for wanting this over M64Plus FZ or Delta has not
been stated.

## Approaches

1. **Fork M64Plus FZ (picked).** Emulation, controls and most achievements
   work exist. We inherit an older Java codebase and the GPL.
2. New app around the Mupen64Plus core. Full control of the interface, but
   months of rebuilding what the fork already has.
3. New emulator core. Rejected: slowest route and worst compatibility.

## Already in the base

Folder scan, box art, movable touch controls, controllers, save states,
sign-in, unlock pop-ups, leaderboards, pause-menu achievement list.

## What we build

### 1. Hardcore mode
- A switch in RetroAchievements settings, on by default (the user's decision).
  It takes effect when a game starts, and only when signed in with
  achievements enabled; otherwise the game plays with no restrictions.
- When a game starts in hardcore, a short message says so and that it can be
  turned off from the pause menu, since saves will not load.
- Switching it on from the pause menu asks first, then resets the game.
  Switching it off mid-game takes effect at once, without a reset.
- While hardcore is active:
  - loading any save state is blocked (slot, file, auto-save, controller
    shortcut); a message says why. Saving still works.
  - the game starts fresh and does not resume from the auto-save.
  - cheats are not applied, and the GameShark button does nothing.
  - speed below 100% and frame advance are blocked. Fast-forward is allowed.
  - rich presence is always reported, whatever the setting says.
  - rapid pausing is limited using rcheevos' own pause check.
- Rules are enforced where the emulator is commanded (CoreService), not only
  in menus, so shortcuts cannot bypass them.
- If the server does not recognise the emulator, say that unlocks may only
  count as casual. The base currently hides that warning.

### 2. Progress on library cards
- Each recognised game shows "earned / total" under its title. With hardcore
  on, the earned number is the hardcore count.
- Counts come from the RetroAchievements hash list and all-progress request,
  cached on the device, refreshed when the library opens and after play.
- Signed out: no counts. Offline: last cached counts. Unrecognised: no count.

### 3. Fix: stale pause-menu list
The list is built only when a game loads, so new unlocks do not appear in it.
Build it on request instead.

### 4. Own identity
Unique app ID and user agent, so it installs beside M64Plus FZ and does not
present itself to RetroAchievements as that app. Working name "N64 Achieve",
app ID `org.n64achieve.app` (builder's call; rename before any release).

## Not doing

iPhone, new emulation work, a redesign of the library or controls, store
release, bundled games. No attempt to get around hardcore approval.

## Constraints

- GPL: anyone given the app must be able to get this source.
- RetroAchievements approval is theirs to give. The 6-month public rule was
  read on a mirror and must be checked on the official site before release.
- Speed, touch feel and real unlocks need a physical phone and an account.

## Testing

- Hardcore rules live in one plain Java class with unit tests for every rule.
- Progress matching and caching have unit tests using saved sample responses.
- Native changes are checked by compiling; the full app must build.
- On a phone: a checklist covering each hardcore block, a real unlock, and
  library counts.
