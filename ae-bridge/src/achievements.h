#ifndef AE_ACHIEVEMENTS_H
#define AE_ACHIEVEMENTS_H

#include <stdint.h>

// Checks a game's achievements against the console's memory, once per picture shown.
// The rules use the rcheevos library's format; see docs/achievements.md.

typedef void (*AchievementUnlocked)(int id);

// Called on the emulation thread. ram is the console's memory, 8 MB.
void achievementsFrame(const uint8_t* ram);

extern "C" {
// Forgets any earlier game. unlocked is called on the emulation thread.
void achievementsStart(AchievementUnlocked unlocked);
// Returns 0, or an error code if the rule can't be read
int achievementsAdd(int id, const char* rule);
// A save state replaced the memory, so nothing in it counts as just earned
void achievementsStateLoaded();
void achievementsStop();
}

#endif
