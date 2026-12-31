// The New Tetris
#include "moments.h"

static uint32_t players, game, results, level;
static const uint32_t me = 0x290030, other = 0x29C150, record = 0x2584B0;
static const int marathon = 0, sprint = 1, ultra = 2, falling = 2, over = 8, silver = 1, gold = 2;

static void lines(uint32_t total, uint32_t player = me) { put32(player + 0x6820, total & 0xAAAAAAAA); put32(player + 0x6824, total & 0x55555555); }

static void begin(int mode, int computer = 0, int people = 1, bool demo = false)
{
	put32(players, 0); put32(players + 4, 0); frames(3);
	memset(ram + 0x280000, 0, 0x40000);
	put8(game + 4, mode); put8(game + 0x38, people + (computer != 0)); put8(game + 0x39, computer != 0); put8(level, computer); put32(game, 0);
	for (int i = 0; i < people + (computer != 0); i++) {
		uint32_t player = i ? other : me;
		put8(player, 1); put8(player + 4, demo); put8(player + 8, falling);
		for (int cell = 0; cell < 200; cell++) { put32(player + 0x3BDC + cell * 4, 0x80000000 | (player + 0x7000 + cell * 16)); put8(player + 0x7000 + cell * 16 + 1, 7); }
		put32(players + i * 4, 0x80000000 | player);
	}
	frames(3);
}
static void start(int mode, int computer = 0, int people = 1, bool demo = false) { memset(ram, 0, sizeof(ram)); startRules(); begin(mode, computer, people, demo); }
static void squares(std::vector<int> types) { put8(me + 0x44F, types.size()); for (size_t i = 0; i < 10; i++) put8(me + 0x450 + 0x12 * i, i < types.size() ? types[i] : 0); frames(3); }
static void earn(uint32_t from, uint32_t to) { lines(from); frames(5); unlocked.clear(); lines(to); frames(3); }

/** @param loser Who filled up, if anyone: 1 or 2 */
static void end(int loser = 0)
{
	if (loser) put8((loser == 1 ? me : other) + 1, 1);
	put8(me + 8, over); put8(other + 8, over); frames(5);
}
static void leave(uint32_t name = 0, uint32_t rows = 0, uint32_t bonus = 0)
{
	put32(record + 0xC8, rows); put32(record + 0xCC, bonus); put32(results + 0x3C, name ? 0x80000000 | name : 0); frames(5);
	put32(players, 0); put32(players + 4, 0); frames(5);
}

int main()
{
	read();
	players = addresses["players"]; game = addresses["game"]; results = addresses["results"]; level = addresses["level"];

	// On the board
	start(marathon); check("nothing yet", {});
	put32(me + 0x440, 1); put32(me + 0x444, 1); lines(1); put8(me + 0x7000 + 195 * 16 + 1, 3); frames(3); check("a line", {"first"});
	put32(me + 0x444, 0); frames(2); put32(me + 0x440, 5); put32(me + 0x444, 4); lines(6); frames(3); check("four rows", {"tetris"});
	squares({silver}); check("a silver square", {"silver"}); squares({silver, gold}); check("and a gold one", {"gold", "both"});
	squares({silver, gold, gold}); check("three", {"squares-3"}); squares({silver, gold, gold, silver}); check("four", {"squares-4"});
	squares({}); put8(me + 0x7000 + 195 * 16 + 1, 7); put8(me + 8, 6); frames(3); check("still clearing", {});
	put8(me + 8, falling); frames(3); check("an empty board", {"clean"});
	start(marathon); squares({0, 0, 0, 0, 0, 0, 0, 0, 0, silver}); check("the last place for squares", {"silver", "squares-3", "squares-4"});
	start(marathon); squares({gold}); check("only gold", {"gold"}); squares({}); squares({silver}); check("then only silver", {"silver"});

	// Lines at once
	start(marathon); earn(7, 31); check("24 lines", {}); earn(31, 56); check("25", {"lines-25"}); earn(0, 45); check("45", {"lines-45"});
	earn(50, 115); check("65", {"lines-65", "marathon-100"}); earn(150, 235); check("85", {"lines-85"});
	start(marathon); lines(80); frames(2); unlocked.clear(); begin(marathon); check("a new game after 80 lines", {});

	// Marathon
	start(marathon); for (int i = 0; i <= 520; i += 5) { lines(i); frames(2); if (i == 95) check("95 lines", {}); }
	check("520 lines", {"marathon-100", "marathon-250", "marathon-500"});
	start(ultra); for (int i = 0; i < 150; i += 5) { lines(i); frames(2); } check("Ultra isn't Marathon", {});

	// Sprint
	start(sprint); for (int i = 0; i <= 40; i += 5) { lines(i); frames(2); } check("still going", {}); end(); check("40 lines", {"sprint-40"});
	start(sprint); for (int i = 0; i <= 125; i += 5) { lines(i); frames(2); } end(); check("125 lines", {"sprint-40", "sprint-80", "sprint-120"});
	start(sprint); for (int i = 0; i <= 125; i += 5) { lines(i); frames(2); } end(1); check("filled up", {});
	start(sprint); for (int i = 0; i <= 125; i += 5) { lines(i); frames(2); } put8(me + 8, 0); frames(2); leave(); check("quit", {});

	// Ultra
	for (int seconds : {239, 240, 359, 360}) {
		start(ultra); for (int i = 0; i <= 150; i += 5) { lines(i); frames(2); } put32(game, seconds * 60); frames(2); check("the last line", {}); end();
		if (seconds == 239) check("under 4 minutes", {"ultra", "ultra-6", "ultra-4"}); else if (seconds < 360) check("under 6 minutes", {"ultra", "ultra-6"}); else check("6 minutes", {"ultra"});
	}
	start(ultra); for (int i = 0; i <= 140; i += 5) { lines(i); frames(2); } end(1); check("filled up in Ultra", {});

	// The computer
	const char* names[] = {"", "beat-easy", "beat-medium", "beat-hard", "beat-very-hard"};
	for (int i = 1; i <= 4; i++) { start(marathon, i); end(2); check("a win", {names[i]}); start(marathon, i); end(1); check("a loss", {}); }
	start(marathon, 1); put8(other + 1, 1); put8(game + 0x39, 0); put8(me + 8, over); frames(1); put8(game + 0x39, 1); frames(3); check("the count of computers blinks", {"beat-easy"});
	start(ultra, 4); lines(20); frames(2); end(2); check("Very Hard in Ultra", {});
	start(marathon, 0, 2); put8(level, 4); end(2); check("two people", {});

	// Wonders
	struct { int total; const char* id; } wonders[] = {{2500, "wonder-mayan"}, {7500, "wonder-greek"}, {20000, "wonder-egyptian"}, {50000, "wonder-celtic"},
			{100000, "wonder-african"}, {250000, "wonder-japanese"}, {500000, "wonder-russian"}};
	start(marathon);
	for (auto& wonder : wonders) {
		begin(marathon); end(1); leave(record, wonder.total / 2, wonder.total / 2 - 1); check("one line short", {});
		begin(marathon); end(1); leave(record, wonder.total / 2, wonder.total / 2); check("a wonder", {wonder.id});
	}
	start(marathon); end(1); leave(0, 600000, 0); check("a guest", {});

	// The title screen's demo
	start(marathon, 0, 1, true); put32(me + 0x440, 4); put32(me + 0x444, 4); lines(260); squares({silver, gold, gold, gold}); end(); check("the demo", {});
	return finish();
}
