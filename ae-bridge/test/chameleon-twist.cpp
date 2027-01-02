// Chameleon Twist
#include "moments.h"

enum { PLAY = 0, SELECT = 1, LOAD = 3, DEMO = 4, TITLE = 6, GAME_OVER = 9, CLEARED = 11, NEW = 12, INTRO = 13, CREDITS = 20 }; // What the game is doing
enum { JUNGLE, ANT, BOMB, DESERT, KIDS, GHOST, BATTLE = 7, BOSSES = 9, HUB = 15 }; // Stages
static const int total[] = {25, 25, 21, 24, 23, 23};
static const int minute = 1800; // In the game's own clock

static void byte(const char* what, int value) { put8(addresses[what] ^ 3, value); }
static void saved(uint32_t what, int value) { put8(addresses["save"] + what, value); }
static void number(const char* what, int value) { put32(addresses[what], value); }
static void mode(int value, int after = 3) { number("mode", value); frames(after); }
static void health(int value) { number("health", value); frames(2); }
static void crowns(int value) { number("crowns", value); frames(2); }
static void mouth(int value) { number("mouth", value); frames(2); }
static void flow(int value) { number("flow", value); frames(2); }
static void zone(int value) { number("zone", value); frames(2); }

/** As the game does it: the player's health is full before the new place is shown */
static void place(int stage, int room = 0)
{
	number("flow", 0); number("stage", stage); number("zone", room); frames(3); flow(1); frames(3);
}

static void start()
{
	memset(ram, 0, sizeof(ram));
	number("mode", TITLE); number("health", 10); startRules(); frames(5);
}

static void land(int stage)
{
	mode(SELECT); number("stage", stage); mode(INTRO);
	number("health", 10); number("crowns", 0); number("time", 0); number("zone", 0); number("flow", 0);
	mode(PLAY); flow(1);
}

/** The boss is beaten, and then the game saves while it shows the time */
static void win(int stage, bool ending = false)
{
	flow(3); frames(10);
	mode(CLEARED); int have = ram[addresses["crowns"]];
	saved(0x27, 1 << stage);
	if (have >= 20) saved(0x28, ram[addresses["save"] + (0x28 ^ 3)] | 1 << stage);
	if (have > ram[addresses["save"] + ((0x2A + stage) ^ 3)]) saved(0x2A + stage, have);
	frames(5);
	mode(ending ? CREDITS : SELECT);
}

static void boss(int stage) { place(BOSSES + stage); }
static void hub() { mode(SELECT); number("stage", BATTLE); mode(INTRO); number("stage", HUB); number("zone", 0); number("flow", 0); mode(PLAY); flow(1); }
static void rematch(int which) { place(BOSSES + which, 1); flow(3); mode(CLEARED); mode(PLAY); place(HUB); }

static const char* clears[] = {"clear-jungle", "clear-ant", "clear-bomb", "clear-desert", "clear-kids", "clear-ghost"};
static const char* safe[] = {"safe-jungle", "safe-ant", "safe-bomb", "safe-desert", "safe-kids", "safe-ghost"};
static const char* most[] = {"crowns-jungle", "crowns-ant", "crowns-bomb", "crowns-desert", "crowns-kids", "crowns-ghost"};

/** Gets hurt first, and again in the boss's room, and is too slow for a record */
static void rough(int stage, int found = 0)
{
	land(stage); health(8); crowns(found); number("time", 30 * minute); boss(stage); health(6); win(stage);
}

int main()
{
	read();
	start(); frames(60); check("the title", {});
	start(); mode(NEW); mode(PLAY); frames(60); check("a new game", {});
	start(); land(JUNGLE); frames(60); check("the first land", {});

	// Lands
	for (int i = 0; i < 6; i++) {
		start(); rough(i); check(clears[i], {clears[i]});
		start(); rough(i, 19); check("19 crowns", {clears[i]});
		start(); rough(i, 20); check("20 crowns", {clears[i], "twenty"});
		start(); rough(i, total[i] - 1); check("one crown is missing", {clears[i], "twenty"});
		start(); rough(i, total[i]); check(most[i], {clears[i], "twenty", most[i]});
		start(); land(i); health(8); number("time", 30 * minute); boss(i); win(i); check(safe[i], {clears[i], safe[i]});
		start(); land(i); health(8); number("time", 30 * minute); boss(i); health(7); health(8); win(i); check("hurt by the boss", {clears[i]});
		start(); land(i); number("time", 30 * minute); health(9); boss(i); health(0); flow(4); place(BOSSES + i); health(10); win(i);
		check("a second try at the boss", {clears[i], safe[i]});
	}
	start(); land(GHOST); health(9); number("time", 30 * minute); boss(GHOST); health(8); win(GHOST, true); check("the ending", {"clear-ghost"});
	start(); land(JUNGLE); boss(JUNGLE); mode(SELECT); check("leaving the boss", {});
	start(); mode(DEMO); place(BOSSES); mode(CLEARED); check("the title's demo", {});
	start(); mode(BATTLE); place(BATTLE); mode(CLEARED); check("a game against friends", {});

	// The records
	start(); for (int i = 0; i < 6; i++) { rough(i, 20); if (i == 4) check("five lands with 20 crowns", {clears[0], clears[1], clears[2], clears[3], clears[4], "twenty", "hundred"}); }
	check("the Boss Battle opens", {clears[5], "boss-battle"});
	start(); for (int i = 0; i < 5; i++) rough(i, 19);
	check("95 crowns", {clears[0], clears[1], clears[2], clears[3], clears[4]});
	start(); mode(LOAD); saved(0x28, 63); for (int i = 0; i < 6; i++) saved(0x2A + i, 20); frames(5); mode(PLAY); check("loading a save with everything", {});

	// Fast and careful
	start(); land(JUNGLE); health(9); number("time", 6 * minute - 1); boss(JUNGLE); health(8); win(JUNGLE); check("Jungle Land is fast", {"clear-jungle", "fast-jungle"});
	start(); land(JUNGLE); health(9); number("time", 6 * minute); boss(JUNGLE); health(8); win(JUNGLE); check("Jungle Land isn't fast", {"clear-jungle"});
	start(); land(KIDS); health(9); number("time", 8 * minute - 1); boss(KIDS); health(8); win(KIDS); check("Kids Land is fast", {"clear-kids", "fast-kids"});
	start(); land(GHOST); health(9); number("time", 10 * minute - 1); boss(GHOST); health(8); win(GHOST); check("Ghost Castle is fast", {"clear-ghost", "fast-ghost"});
	start(); land(ANT); health(9); number("time", minute); boss(ANT); health(8); win(ANT); check("another land is fast", {"clear-ant"});
	start(); mode(LOAD); number("stage", JUNGLE); number("time", 100); number("health", 10); mode(PLAY); flow(1); health(9); boss(JUNGLE); health(8); win(JUNGLE);
	check("a loaded game has the wrong time", {"clear-jungle"});
	start(); land(JUNGLE); mode(LOAD); mode(PLAY); health(9); boss(JUNGLE); health(8); win(JUNGLE); check("a load after the start", {"clear-jungle"});
	start(); land(JUNGLE); number("time", 20 * minute); boss(JUNGLE); win(JUNGLE); check("Jungle Land isn't hurt", {"clear-jungle", "safe-jungle", "unhurt-jungle"});
	start(); land(BOMB); health(9); health(10); number("time", 20 * minute); boss(BOMB); win(BOMB); check("hurt and healed", {"clear-bomb", "safe-bomb"});
	start(); land(BOMB); number("time", 20 * minute); boss(BOMB); win(BOMB); check("Bomb Land isn't hurt", {"clear-bomb", "safe-bomb", "unhurt-bomb"});
	start(); land(BOMB); health(5); mode(SELECT); land(BOMB); number("time", 20 * minute); boss(BOMB); win(BOMB); check("once more from the start", {"clear-bomb", "safe-bomb", "unhurt-bomb"});
	start(); land(DESERT); number("time", 20 * minute); boss(DESERT); health(1); win(DESERT); check("the last ball", {"clear-desert", "last-ball"});

	// Hearts and mouthfuls
	start(); land(JUNGLE); health(1); health(10); check("a yellow heart", {"yellow-heart"});
	start(); land(JUNGLE); health(2); health(10); check("a yellow heart with two balls", {});
	start(); land(JUNGLE); health(1); health(4); check("an orange heart", {});
	start(); land(JUNGLE); health(1); health(0); flow(4); mode(GAME_OVER); number("health", 10); mode(PLAY); check("a game over", {});
	start(); land(JUNGLE); health(1); flow(4); number("health", 10); frames(3); number("flow", 0); frames(3); flow(1); check("starting a room again", {});
	start(); land(ANT); mouth(4); mouth(0); check("four ants", {});
	start(); land(ANT); mouth(5); check("five ants", {"mouthful"});
	start(); land(ANT); mouth(6); mouth(10); check("ten ants", {"mouthful", "big-mouthful"});
	start(); mode(PLAY); place(BATTLE); mouth(12); check("a mouthful against friends", {});

	// Special rooms
	start(); land(ANT); crowns(5); zone(20); for (int i = 6; i < 13; i++) crowns(i); check("seven of the treasure", {});
	crowns(13); check("the treasure room", {"treasure-room"});
	start(); land(ANT); zone(20); for (int i = 1; i < 5; i++) crowns(i); mode(SELECT); land(ANT); zone(20); for (int i = 1; i < 5; i++) crowns(i); check("half the treasure twice", {});
	start(); land(ANT); zone(19); for (int i = 1; i < 12; i++) crowns(i); check("crowns in another room", {});
	start(); land(GHOST); zone(14); health(9); check("the billiard table", {});
	crowns(1); check("the billiard table's crown", {"billiards"});
	start(); land(GHOST); zone(13); crowns(1); check("another crown", {});
	start(); land(BOMB); zone(14); crowns(1); check("another land's room", {});

	// Chameleons
	start(); byte("who", 1); rough(JUNGLE); check("Jack", {"clear-jungle", "as-jack"});
	start(); byte("who", 2); rough(ANT); check("Fred", {"clear-ant", "as-fred"});
	start(); byte("who", 3); rough(KIDS); check("Linda", {"clear-kids", "as-linda"});

	// The Boss Battle
	start(); hub(); check("the Boss Battle", {});
	health(8); rematch(2); check("one boss again", {"rematch"});
	start(); hub(); for (int i = 0; i < 5; i++) rematch(i); health(9); rematch(4); check("five bosses", {"rematch"});
	rematch(5); check("six bosses", {"all-rematches"});
	start(); hub(); for (int i = 5; i >= 0; i--) rematch(i); check("six bosses without a scratch", {"rematch", "all-rematches", "unhurt-rematches"});
	start(); hub(); rematch(0); rematch(1); rematch(2); hub(); rematch(3); rematch(4); rematch(5); check("leaving halfway", {"rematch"});
	start(); hub(); rematch(0); rematch(1); rematch(2); mode(GAME_OVER); hub(); rematch(3); rematch(4); rematch(5); check("a game over halfway", {"rematch"});

	return finish();
}
