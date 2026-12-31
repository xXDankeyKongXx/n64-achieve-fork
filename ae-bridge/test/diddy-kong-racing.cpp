// Diddy Kong Racing
#include "moments.h"

static const uint32_t FILE_AT = 0x200000, BALLOONS = 0x200200, COURSES = 0x200300;
static const int KEYS = 0x08, BOSSES = 0x0C, TROPHIES = 0x0E, SCENES = 0x10, TAJ = 0x14, TT_AMULET = 0x16;
static const int IN_GAME = 0, IN_MENU = 1, FILE_SELECT = 6, TROPHY_RANKINGS = 21, CINEMATIC = 23;

static void mode(uint32_t value) { put32(addresses["mode"], value); }
static void menu(uint32_t value) { put32(addresses["menu"], value); }
static void file16(int at, uint16_t value) { put16(FILE_AT + at, value); }

static void startOnTitleScreen()
{
	memset(ram, 0, sizeof(ram));
	mode(-1);
	put32(addresses["tracks"], 1);
	startRules();
	put32(addresses["settings"], 0x80000000 + FILE_AT);
	put32(FILE_AT, 0x80000000 + BALLOONS);
	put32(FILE_AT + 4, 0x80000000 + COURSES);
	mode(IN_MENU);
	frames(5);
}

static void openFile() { put32(addresses["tracks"], 0); menu(FILE_SELECT); frames(5); mode(IN_GAME); frames(5); }
static void newGame() { startOnTitleScreen(); openFile(); }

static void finishedFile()
{
	put16(BALLOONS, 47); file16(KEYS, 0x1E); file16(BOSSES, 0x7BF); file16(TROPHIES, 0x3FF); file16(TAJ, 0x3F);
	put8(FILE_AT + TT_AMULET, 4); put32(FILE_AT + SCENES, 4);
	for (int i = 0; i < 40; i++) put32(COURSES + i * 4, 7);
}

int main()
{
	read();

	newGame(); frames(200); check("a new game", {});
	put16(BALLOONS, 1); frames(2); check("first balloon", {"golden-balloon"});
	put16(BALLOONS, 2); frames(50); check("only once", {});
	put32(COURSES + 5 * 4, 1); frames(2); put32(COURSES + 5 * 4, 3); frames(2); check("a race", {});
	put32(COURSES + 5 * 4, 7); frames(2); check("silver coins", {"silver-coins"});
	put32(COURSES + 6 * 4, 7); frames(2); check("silver coins again", {});

	uint16_t taj = 7;
	file16(TAJ, taj); frames(2); check("Taj has challenges", {});
	const char* vehicles[] = {"taj-car", "taj-hovercraft", "taj-plane"};
	for (int i = 0; i < 3; i++) { taj |= 8 << i; file16(TAJ, taj); frames(2); check(vehicles[i], {vehicles[i]}); }

	const std::pair<int, std::string> races[] = {{0x002, "tricky"}, {0x004, "bubbler"}, {0x008, "bluey"}, {0x010, "smokey"},
		{0x080, "tricky-rematch"}, {0x100, "bubbler-rematch"}, {0x200, "bluey-rematch"}, {0x400, "smokey-rematch"},
		{0x001, "wizpig"}, {0x020, "wizpig-rematch"}};
	uint16_t bosses = 0;
	for (auto& each : races) { bosses |= each.first; file16(BOSSES, bosses); frames(2); check(each.second.c_str(), {each.second}); }

	for (int keys : {0x02, 0x0A, 0x1A}) { file16(KEYS, keys); frames(2); check("some keys", {}); }
	file16(KEYS, 0x1E); frames(2); check("all keys", {"all-keys"});
	for (int pieces = 1; pieces < 4; pieces++) { put8(FILE_AT + TT_AMULET, pieces); frames(2); check("part of the amulet", {}); }
	put8(FILE_AT + TT_AMULET, 4); frames(2); check("the amulet", {"tt-amulet"});

	// The game gives trophies in a menu, and may open the next one at once
	const char* worlds[] = {"trophy-dino-domain", "trophy-sherbet-island", "trophy-snowflake-mountain", "trophy-dragon-forest", "trophy-future-fun-land"};
	uint16_t trophies = 0;
	for (int i = 0; i < 5; i++) {
		for (int trophy : {2, 3}) { // Silver, then gold
			mode(IN_MENU); menu(TROPHY_RANKINGS); frames(50);
			trophies |= trophy << (i * 2); file16(TROPHIES, trophies); menu(CINEMATIC); frames(5);
			if (trophy == 3) check(worlds[i], {worlds[i]}); else check("silver trophy", {});
			mode(IN_GAME); frames(5);
		}
	}

	put32(addresses["codes"], 4); frames(2); check("another magic code", {});
	put32(addresses["codes"], 6); frames(2); check("Drumstick", {"drumstick"});
	put32(addresses["tracks"], 1); frames(5); // Time trials are in Tracks mode
	put32(addresses["codes"], 7); frames(2); check("T.T.", {"tt"});
	put32(addresses["tracks"], 0); frames(5);
	put16(BALLOONS, 46); frames(2); check("46 balloons", {});
	put16(BALLOONS, 47); frames(2); check("47 balloons", {"all-balloons"});

	newGame(); put32(FILE_AT + SCENES, 4); file16(BOSSES, 0x7DF); frames(5); achievementsStateLoaded(); frames(5);
	check("Adventure Two so far", {"tricky", "bubbler", "bluey", "smokey", "tricky-rematch", "bubbler-rematch", "bluey-rematch", "smokey-rematch", "wizpig"});
	file16(BOSSES, 0x7FF); frames(2); check("the end of Adventure Two", {"wizpig-rematch", "adventure-two"});

	// A finished save file earns nothing by itself, whether in Adventure or in Tracks mode, nor after erasing it
	startOnTitleScreen(); put32(addresses["codes"], 3); menu(FILE_SELECT); frames(3); finishedFile(); frames(5); openFile(); frames(200);
	check("opening a finished file", {});
	startOnTitleScreen(); menu(15); frames(3); finishedFile(); frames(3); mode(IN_GAME); frames(200); check("Tracks mode", {});
	mode(IN_MENU); menu(TROPHY_RANKINGS); frames(5); file16(TROPHIES, 0); frames(5); file16(TROPHIES, 3); frames(5);
	check("a trophy race in Tracks mode", {});

	newGame(); finishedFile(); achievementsStateLoaded(); frames(50); check("loading a state", {});
	return finish();
}
