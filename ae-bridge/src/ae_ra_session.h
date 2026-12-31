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

// After a switch to hardcore the core hard resets on its next interrupt. Ignore memory until some
// frames of the restarted game have run, otherwise the old session could unlock achievements. This
// must not rely on RC_CLIENT_EVENT_RESET, which is not raised if the game isn't identified yet.
class RaResetDelay {
public:
    void start() { mFramesLeft = 10; }
    void processFrame(rc_client_t* client);
private:
    int mFramesLeft = 0;
};
