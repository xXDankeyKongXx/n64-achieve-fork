/* RetroAchievements logic that depends only on rcheevos, so it can be tested off-device. */
#pragma once

#include <rc_client.h>
#include <string>

// Achievements from this ID up are messages from the server, such as "Unknown Emulator".
// RC_CLIENT_ACHIEVEMENT_WARNING_ID in rc_client.c, not in the public header.
static const uint32_t RA_WARNING_ID = 101000001u;

// The current achievements as a JSON array, with t(itle), d(escription), p(oints), b(adge URL)
// and u(nlocked). "[]" if no game is loaded.
std::string ra_achievements_json(rc_client_t* client);

// The server's warning about this emulator, or empty
std::string ra_emulator_warning(rc_client_t* client);

// rcheevos stops processing after a switch to hardcore until rc_client_reset is called. The core
// restarts the game on its next interrupt, so wait for some frames of the restarted game;
// otherwise memory from before the restart could unlock achievements.
class RaResetDelay {
public:
    void start() { mFramesLeft = 10; }
    void processFrame(rc_client_t* client);
private:
    int mFramesLeft = 0;
};
