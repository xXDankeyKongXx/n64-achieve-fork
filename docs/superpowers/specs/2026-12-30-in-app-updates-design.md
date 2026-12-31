# In-app updates

**Why:** players should get new versions without finding and installing files by hand, and
without losing their sign-in or saves.

**Approaches considered**
- Public repository, updates read from its GitHub releases. **Chosen:** simplest, and it meets the GPL.
- Separate public repository for releases only: keeps the code private, but needs an access key
  that expires, and the code must still go to anyone who gets the app.
- An access key inside the app: rejected, anyone could extract it.

**Behaviour**
- The library screen checks for a newer release at most once a day. "Check for updates" in the
  About menu checks at once and always gives an answer. Automatic checks fail silently.
- The offer shows what's new, with Update and Later. It only appears over the library, never a game.
- The download shows progress and can be cancelled. The file must be the expected size, be this app,
  be newer, and have the same signing key. Then Android asks the player to confirm.
- Updating in place keeps the sign-in, saves and settings.

**Publishing**
1. Raise `versionCode` and `versionName` in `build_common/version_common.gradle`.
2. Write what's new in `release-notes/<version>.txt`.
3. Push the tag `v<version>`. GitHub builds, checks and publishes it.

The build stops if the signing key is missing or wrong, the tag doesn't match the version, or the
notes are missing.
