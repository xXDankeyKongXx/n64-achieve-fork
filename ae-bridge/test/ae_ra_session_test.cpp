// Drives the real rcheevos client with canned server responses.
#include "ae_ra_session.h"
#include <cstdio>
#include <cstring>
#include <string>

static uint8_t memory[16];
static int unlocks;
static bool withWarning;
static RaResetDelay resetDelay;
static int failures;

#define CHECK(cond) do { if (!(cond)) { printf("FAIL line %d: %s\n", __LINE__, #cond); failures++; } } while (0)

static uint32_t readMemory(uint32_t address, uint8_t* buffer, uint32_t size, rc_client_t*) {
    if (address + size > sizeof(memory)) return 0;
    memcpy(buffer, memory + address, size);
    return size;
}

static void serverCall(const rc_api_request_t* request, rc_client_server_callback_t callback,
                       void* data, rc_client_t*) {
    std::string params = request->post_data ? request->post_data : request->url;
    std::string body = "{\"Success\":true}";
    if (params.find("r=login2") != std::string::npos)
        body = "{\"Success\":true,\"User\":\"tester\",\"Token\":\"t\",\"Score\":0,\"SoftcoreScore\":0,\"Messages\":0}";
    else if (params.find("r=achievementsets") != std::string::npos) {
        std::string warning = withWarning ?
            ",{\"ID\":101000001,\"Title\":\"Warning: Unknown Emulator\",\"Description\":\"d\",\"Flags\":3,"
            "\"Points\":0,\"MemAddr\":\"1=1.300.\",\"Author\":\"\",\"BadgeName\":\"0\",\"Created\":1,\"Modified\":1}" : "";
        body = "{\"Success\":true,\"GameId\":1,\"Title\":\"Test\",\"ConsoleId\":2,\"ImageIconUrl\":\"\","
            "\"RichPresenceGameId\":1,\"RichPresencePatch\":\"\",\"Sets\":[{\"AchievementSetId\":1,\"GameId\":1,"
            "\"Title\":\"Test\",\"Type\":\"core\",\"ImageIconUrl\":\"\",\"Leaderboards\":[],\"Achievements\":["
            "{\"ID\":5,\"Title\":\"Say \\\"hi\\\"\",\"Description\":\"line1\\nline2\",\"Flags\":3,\"Points\":10,"
            "\"MemAddr\":\"0xH0001=1\",\"Author\":\"a\",\"BadgeName\":\"1\",\"Created\":1,\"Modified\":1}"
            + warning + "]}]}";
    } else if (params.find("r=startsession") != std::string::npos)
        body = "{\"Success\":true,\"Unlocks\":[],\"HardcoreUnlocks\":[],\"ServerNow\":1}";
    else if (params.find("r=awardachievement") != std::string::npos)
        body = "{\"Success\":true,\"Score\":10,\"SoftcoreScore\":10,\"AchievementID\":5,\"AchievementsRemaining\":0}";
    rc_api_server_response_t response;
    memset(&response, 0, sizeof(response));
    response.body = body.c_str();
    response.body_length = body.size();
    response.http_status_code = 200;
    callback(&response, data);
}

static void onEvent(const rc_client_event_t* event, rc_client_t*) {
    if (event->type == RC_CLIENT_EVENT_ACHIEVEMENT_TRIGGERED) unlocks++;
}

static void onDone(int result, const char* error, rc_client_t*, void*) {
    if (result != RC_OK) { printf("setup failed: %s\n", error); failures++; }
}

static rc_client_t* startGame(bool hardcore, bool warning) {
    memset(memory, 0, sizeof(memory));
    unlocks = 0;
    withWarning = warning;
    resetDelay = RaResetDelay();
    rc_client_t* client = rc_client_create(readMemory, serverCall);
    rc_client_set_event_handler(client, onEvent);
    rc_client_set_hardcore_enabled(client, hardcore);
    rc_client_begin_login_with_token(client, "tester", "t", onDone, nullptr);
    uint8_t rom[64] = {0x80, 0x37, 0x12, 0x40};
    rc_client_begin_identify_and_load_game(client, 2, nullptr, rom, sizeof(rom), onDone, nullptr);
    return client;
}

static void frames(rc_client_t* client, int count) {
    for (int i = 0; i < count; i++) resetDelay.processFrame(client);
}

static bool has(const std::string& text, const char* part) { return text.find(part) != std::string::npos; }

static void listShowsAnUnlockMadeDuringPlay() {
    rc_client_t* client = startGame(false, false);
    frames(client, 2);
    CHECK(has(ra_achievements_json(client), "\"u\":0"));
    memory[1] = 1;
    frames(client, 1);
    CHECK(unlocks == 1);
    CHECK(has(ra_achievements_json(client), "\"u\":1"));
    rc_client_destroy(client);
}

static void listIsValidJsonWithQuotesAndLineBreaks() {
    rc_client_t* client = startGame(false, false);
    std::string json = ra_achievements_json(client);
    CHECK(has(json, "\"t\":\"Say \\\"hi\\\"\""));
    CHECK(has(json, "line1\\u000aline2"));
    CHECK(!has(json, "\n"));
    rc_client_destroy(client);
}

static void listIsEmptyWithoutAGame() {
    CHECK(ra_achievements_json(nullptr) == "[]");
    rc_client_t* client = rc_client_create(readMemory, serverCall);
    CHECK(ra_achievements_json(client) == "[]");
    rc_client_destroy(client);
}

static void serverWarningIsReportedButNotListed() {
    rc_client_t* client = startGame(true, true);
    CHECK(ra_emulator_warning(client) == "Warning: Unknown Emulator");
    CHECK(!has(ra_achievements_json(client), "Unknown Emulator"));
    rc_client_destroy(client);
    client = startGame(true, false);
    CHECK(ra_emulator_warning(client).empty());
    rc_client_destroy(client);
}

static void memoryFromBeforeTheRestartCannotUnlockInHardcore() {
    rc_client_t* client = startGame(false, false);
    frames(client, 2);
    rc_client_set_hardcore_enabled(client, 1);
    resetDelay.start();
    frames(client, 1);
    memory[1] = 1; // the old session still runs until the core restarts
    frames(client, 3);
    CHECK(unlocks == 0);
    memory[1] = 0; // restarted
    frames(client, 20);
    CHECK(unlocks == 0);
    memory[1] = 1; // earned properly
    frames(client, 1);
    CHECK(unlocks == 1);
    rc_client_destroy(client);
}

// The player can switch before the server has said which game this is
static void switchingBeforeTheGameIsKnownIsAlsoSafe() {
    rc_client_t* client = startGame(true, false); // identified after the switch
    resetDelay.start();
    frames(client, 1);
    memory[1] = 1; // old session
    frames(client, 3);
    CHECK(unlocks == 0);
    memory[1] = 0;
    frames(client, 20);
    memory[1] = 1;
    frames(client, 1);
    CHECK(unlocks == 1);
    rc_client_destroy(client);
}

int main() {
    listShowsAnUnlockMadeDuringPlay();
    listIsValidJsonWithQuotesAndLineBreaks();
    listIsEmptyWithoutAGame();
    serverWarningIsReportedButNotListed();
    memoryFromBeforeTheRestartCannotUnlockInHardcore();
    switchingBeforeTheGameIsKnownIsAlsoSafe();
    if (failures == 0) printf("6 tests passed\n");
    return failures != 0;
}
