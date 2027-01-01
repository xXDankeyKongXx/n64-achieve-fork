// Iggy's Reckin' Balls
#include "moments.h"

static const uint32_t racer = 0x1F0000, lap = 0x4EA, flags = 0x4E2, who = 0x4E6, item = 0xCA0, hits = 0xD54;
static const int won = 0x28, cups = 0x38, perfect = 0, opened = 0x18, easy = 1, medium = 2, hard = 3; // In the save
static const uint32_t none = 0xFF;

/** The 16-bit values are at the other half of the word in the rules */
static uint32_t at(const char* name) { return addresses[name] ^ 2; }
static uint32_t save(int part, int difficulty) { return addresses["save"] + part + 2 * difficulty; }
static void set(const char* name, int value) { put16(at(name), value); frames(3); }
static void racing(uint32_t what, int value) { put16(racer + what, value); frames(3); }
static void hold(int value) { put8(racer + item, value); frames(3); }

static void start()
{
	memset(ram, 0, sizeof(ram));
	for (int difficulty = 1; difficulty <= 3; difficulty++) {
		put16(save(opened, difficulty), 5);
		for (int world = 0; world < 11; world++) put16(addresses["save"] + cups + 22 * difficulty + 2 * world, 4);
	}
	put32(addresses["chars"], 0xFF); put32(addresses["humans"], 1); put32(addresses["racers"], 4);
	put32(addresses["racer"], 0x80000000 | racer); put8(racer + item, none); put16(racer + lap, 1);
	put16(at("laps"), 2); put16(at("place"), 2);
	for (int tower = 0; tower < 100; tower++) put32(addresses["records"] + 4 * tower, 0x41200000);
	startRules(); frames(3);
}

static void tower(int number, int laps) { put16(racer + flags, 1); put16(racer + lap, 1); set("laps", laps); set("tower", number); }
/** After that, the game uses the lap to count up the scores */
static void finish(int laps)
{
	racing(lap, 0x10 + laps); put8(racer + item, none); racing(flags, 0x6001);
	put16(at("place"), 0);
	for (int i = 0; i <= 4; i++) racing(lap, i);
}
static void medal(int count) { set("gold", count); }

static void champion(int world, int difficulty, bool all = false)
{
	static int wins[4], aces[4];
	if (world < 0) { memset(wins, 0, sizeof(wins)); memset(aces, 0, sizeof(aces)); return; }
	put16(addresses["save"] + cups + 22 * difficulty + 2 * world, 0);
	put16(save(won, difficulty), wins[difficulty] |= 1 << world);
	if (all) put16(save(perfect, difficulty), aces[difficulty] |= 1 << world);
	frames(3);
}

static void battle(int mode, int left, int opponents, bool out)
{
	start(); set("mode", mode); put32(addresses["racers"], opponents + 1); put8(racer + hits, 3); frames(3);
	put8(racer + hits, left); frames(3); racing(flags, out ? 0x3801 : 0x2001);
}

int main()
{
	read();
	start(); frames(60); check("a new game", {});

	// Races
	medal(1); check("a race", {"first-win"});
	start(); put32(addresses["humans"], 0); set("tower", 40); hold(4); hold(none); medal(1); check("the game's own demo", {});
	start(); put32(addresses["cheats"] + 8, 0x01000000); frames(3); medal(1); check("a cheat is on", {});
	start(); set("tower", 101); medal(1); check("not in a race", {});
	start(); tower(9, 1); finish(1); medal(7); check("the last tower", {"first-win", "boss-tower"});
	start(); tower(24, 3); medal(4); unlocked.clear(); medal(5); check("five of five", {"high-five"});
	start(); tower(25, 3); medal(4); unlocked.clear(); medal(5); check("five of six", {});

	// First all the time
	start(); set("place", 0); racing(lap, 2); finish(2); medal(1); check("always first", {"first-win", "never-behind"});
	start(); set("place", 1); racing(lap, 2); set("place", 0); finish(2); medal(1); check("first on the second lap", {"first-win"});
	start(); set("place", 0); tower(3, 3); racing(lap, 2); set("place", 1); set("place", 0); racing(lap, 3); finish(3); medal(1);
	check("second for a moment", {"first-win"});
	tower(4, 2); set("place", 0); racing(lap, 2); finish(2); medal(2); check("always first in the next race", {"never-behind"});

	// From fourth to first
	for (int laps = 2; laps <= 3; laps++) {
		start(); tower(1, laps); set("place", 3); racing(lap, 2);
		if (laps == 3) racing(lap, 3);
		set("place", 0); finish(laps); medal(1); check("fourth on the last lap", {"first-win", "comeback"});
	}
	start(); tower(1, 3); set("place", 3); racing(lap, 2); set("place", 2); racing(lap, 3); set("place", 0); finish(3); medal(1);
	check("fourth on the lap before", {"first-win"});
	start(); set("place", 3); racing(lap, 2); finish(2); tower(2, 2); set("place", 0); medal(1); check("fourth in the last race", {"first-win"});

	// Worlds
	const char* worlds[] = {"easy-street", "downtown", "candy-lane", "the-deep", "soft-sun-bay", "funkville", "tektricity", "sun-canyon", "patchwork", "tiki-woods"};
	for (int difficulty = easy; difficulty <= hard; difficulty++) {
		start(); champion(-1, 0);
		for (int world = 0; world < 10; world++) {
			unlocked.clear(); champion(world, difficulty);
			std::set<std::string> expected = {worlds[world]};
			if (world == 0 && difficulty == hard) expected.insert("hard-world");
			if (world == 9) expected.insert("all-worlds");
			if (world == 9 && difficulty == hard) expected.insert("hard-worlds");
			check(worlds[world], expected);
		}
		unlocked.clear(); champion(10, difficulty); check("Iggy's Challenge", {"challenge"});
	}
	start(); champion(-1, 0); put16(save(won, medium), 1); put16(addresses["save"] + cups + 22 * medium, 1); frames(3); check("second", {});
	for (int world = 0; world < 10; world++) champion(world, world % 3 + 1);
	unlocked.clear(); frames(3); check("ten worlds on three difficulties", {});
	start(); champion(-1, 0); put16(save(opened, medium), 6); frames(3); check("a sixth world", {"sixth-world"});

	// Worlds with ten gold medals
	for (int difficulty = easy; difficulty <= hard; difficulty++) {
		start(); champion(-1, 0);
		for (int world = 0; world < 10; world++) {
			champion(world, difficulty, true);
			for (const char* name : worlds) unlocked.erase(name);
			for (const char* name : {"hard-world", "hard-worlds", "all-worlds"}) unlocked.erase(name);
			if (world == 0) check("one perfect world", {"perfect-world"});
			else if (world == 4) check("five perfect worlds", {"five-perfect"});
			else if (world == 9) check("ten perfect worlds", {"all-perfect"});
			else check("more perfect worlds", {});
		}
	}

	// Racers
	start(); put32(addresses["chars"], 0x40FF); frames(3); check("a secret racer", {"secret-racer"});
	put32(addresses["chars"], 0xFDFF); frames(3); check("seven", {}); put32(addresses["chars"], 0xFFFF); frames(3); check("eight", {"secret-racers"});
	put32(addresses["chars"], 0x1FFFF); frames(3); check("Lizzy", {"lizzy"});

	// Power-ups
	const std::map<int, const char*> uses = {{4, "star"}, {1, "freeze"}, {3, "reverse"}, {2, "shrink"}, {7, "shrink"}, {9, "bombs"}, {10, "heli"}};
	for (auto& use : uses) {
		start(); hold(use.first); check("a power-up", {"goodie"}); hold(none); check("use it", {use.second});
		start(); hold(use.first); unlocked.clear(); finish(2); hold(none); check("gone after the race", {});
	}
	start();
	for (int kind : {0, 1, 2, 3, 4, 5, 6, 8, 9}) { hold(kind); hold(none); }
	unlocked.clear(); hold(10); check("nine kinds", {}); unlocked.clear(); hold(none); check("ten kinds", {"heli", "all-items"});
	start(); put8(racer + item, 0); put16(racer + lap, 0); frames(3); put8(racer + item, none); put16(racer + lap, 1); frames(3);
	for (int kind : {1, 7, 3, 4, 5, 6, 8, 9, 10}) { hold(kind); hold(none); }
	unlocked.erase("all-items") ? check("a new racer isn't a power-up", {"fail"}) : unlocked.clear();

	// Battles
	battle(1, 2, 1, false); check("win a battle", {"battle"});
	battle(1, 3, 1, false); check("no hits", {"battle", "battle-clean"});
	battle(1, 1, 3, false); check("one hit left, three opponents", {"battle", "battle-thread", "battle-three"});
	battle(1, 0, 3, true); check("lose", {});
	battle(0, 3, 3, false); check("a race isn't a battle", {});

	// Time Trial and Mix Up
	start(); set("mode", 3); set("tower", 12); racing(lap, 2); check("finish a lap", {"time-trial"});
	put32(addresses["records"] + 4 * 13, 0x40000000); frames(3); check("another tower's record", {});
	put32(addresses["records"] + 4 * 12, 0x41100000); frames(3); check("a record", {"record"});
	start(); set("mode", 4); medal(1); check("Mix Up", {"mix-up"});

	// Every racer
	start();
	for (int i = 0; i < 8; i++) {
		unlocked.clear(); racing(who, i); medal(i + 1);
		if (i < 7) check("another racer", i == 0 ? std::set<std::string> {"first-win"} : std::set<std::string> {});
	}
	check("all eight", {"everyone"});
	return finish();
}
