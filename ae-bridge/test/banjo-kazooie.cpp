// Banjo-Kazooie
#include "moments.h"

static uint32_t mode, map, jiggies, honeycombs, moves, flags, notes, times, items, puzzles;
enum { normal = 3, demo = 7, puzzleMode = 8 };
enum { mountain = 1, mumbos = 2, valley = 0x12, lair = 0x69, beforeFurnace = 0x80, house = 0x8C, furnace = 0x8E, top = 0x90, choose = 0x91 };
enum { noteItem = 0xC, eggs = 0xD, red = 0xF, gold = 0x10, health = 0x14, healthTotal = 0x15, lives = 0x16 };
static const uint32_t allMoves = 0x7FFFF;

static uint8_t get(uint32_t address) { return ram[address ^ 3]; }
static void bit(uint32_t table, int number, bool value = true)
{
	uint32_t at = table + number / 8;
	put8(at, value ? get(at) | 1 << number % 8 : get(at) & ~(1 << number % 8));
}
/** Jiggies and honeycombs are counted from 1, and every eighth one has the first bit of its byte */
static void counted(uint32_t table, int number) { uint32_t at = table + (number - 1) / 8; put8(at, get(at) | 1 << (number & 7)); }
static void jiggy(int number) { counted(jiggies, number); frames(2); }
static void comb(int number) { counted(honeycombs, number); frames(2); }
static void flag(int number) { bit(flags, number); frames(2); }
static void item(int number, uint32_t value) { put32(items + 4 * number, value); frames(1); }
static uint32_t item(int number) { uint32_t at = items + 4 * number; return get(at) << 24 | get(at + 1) << 16 | get(at + 2) << 8 | get(at + 3); }
static void time(int level, float seconds) { uint32_t value; memcpy(&value, &seconds, 4); put32(times + 4 * level, value); }
static void go(int number) { put32(map, number); frames(5); }

static void clear()
{
	memset(ram + (jiggies & ~0x3F), 0, 0x80);
	memset(ram + flags, 0, 0x28); memset(ram + notes, 0, 16); memset(ram + times, 0, 0x38); memset(ram + items, 0, 0xB0);
	put32(moves, 0);
	put32(items + 4 * health, 5); put32(items + 4 * healthTotal, 5); put32(items + 4 * lives, 3);
}
/** A new game, after the first lesson */
static void start()
{
	memset(ram, 0, sizeof(ram)); clear(); put32(mode, normal); put32(map, 0x1F); startRules();
	go(choose); go(0x85); go(mountain); put32(moves, 0x38); frames(5);
}
static void note(int level, int count) { item(noteItem, count); if (get(notes + level) < count) put8(notes + level, count); frames(1); }
static void everything()
{
	memset(ram + jiggies, 0xFF, 16); memset(ram + honeycombs, 0xFF, 4); memset(ram + flags, 0xFF, 0x28);
	bit(flags, 0xA8, false); memset(ram + notes, 100, 16); put32(moves, allMoves);
	for (int i = 1; i <= 11; i++) time(i, 100);
	put32(items + 4 * eggs, 200); put32(items + 4 * red, 100); put32(items + 4 * gold, 20); put32(items + 4 * lives, 9);
}

int main()
{
	read();
	mode = addresses["mode"]; map = addresses["map"]; jiggies = addresses["jiggies"]; honeycombs = addresses["honeycombs"];
	moves = addresses["moves"]; flags = addresses["flags"]; notes = addresses["notes"]; times = addresses["times"];
	items = addresses["items"]; puzzles = addresses["puzzles"];
	const std::map<int, std::string> worlds = {{1, "mumbos-mountain"}, {2, "treasure-trove-cove"}, {3, "clankers-cavern"}, {4, "bubblegloop-swamp"},
		{5, "freezeezy-peak"}, {7, "gobis-valley"}, {8, "click-clock-wood"}, {9, "rusty-bucket-bay"}, {10, "mad-monster-mansion"}};

	// Jiggies
	start(); jiggy(0x33); check("the first Jiggy", {"first-jiggy"}); jiggy(0x34); check("the next", {});
	const std::map<int, std::string> special = {{0xA, "conga"}, {0x12, "nipper"}, {0x10, "sandcastle"}, {0x17, "clanker"}, {0x28, "vile"},
		{0x27, "tiptup"}, {0x2F, "twinklies"}, {0x41, "maze"}, {0x40, "memory"}, {0x4D, "flower"}, {0x49, "eyrie"}, {0x4C, "zubbas"},
		{0x56, "boom-box"}, {0x57, "propeller"}, {0x53, "snorkel"}, {0x5D, "napper"}, {0x60, "organ"}, {0x64, "loggo"}};
	start(); jiggy(0x33); check("start", {"first-jiggy"}); time(1, 901);
	bool jinjo = false;
	for (int number = 1; number <= 100; number++) {
		std::set<std::string> expected;
		if (special.count(number)) expected.insert(special.at(number));
		if (number % 10 == 1 && number != 0x33 && !jinjo) { expected.insert("jinjos"); jinjo = true; }
		if (number == 0x30) expected.insert("boggy"); // The last of his three
		if (number == 100) expected.insert("jiggies");
		jiggy(number); check(("Jiggy " + std::to_string(number)).c_str(), expected);
	}
	for (auto& each : worlds) { put8(notes + each.first, 99); frames(2); check("99 notes", {}); std::set<std::string> expected = {each.second};
		if (each.first == 10) expected.insert("notes");
		put8(notes + each.first, 100); frames(2); check(each.second.c_str(), expected); }
	start(); put8(notes + 1, 100); frames(2); for (int i = 1; i < 10; i++) jiggy(i); check("9 Jiggies", {"first-jiggy", "jinjos"});
	time(1, 900); jiggy(10); check("in 15 minutes", {"mumbos-mountain", "mountain-fast", "conga"});

	// Honeycombs, story and Mumbo
	start(); for (int i = 0x13; i < 0x18; i++) comb(i); check("5 honeycombs", {}); comb(0x18); check("6 honeycombs", {"spiral-mountain"});
	for (int i = 1; i <= 0x11; i++) { comb(i); check("a honeycomb", i == 0xC ? std::set<std::string>{"gobi"} : std::set<std::string>{}); }
	comb(0x12); check("all honeycombs", {"honeycombs"});
	auto all = [](int first, int last, std::set<std::string> each, std::set<std::string> end) {
		for (int i = first; i <= last; i++) { flag(i); check("a flag", i == last ? end : i == first ? each : std::set<std::string>{}); }
	};
	all(0x31, 0x39, {}, {"worlds"}); all(0x90, 0x94, {"mumbo"}, {"wardrobe"}); all(0xAD, 0xAF, {}, {"cheato"}); all(0xE9, 0xF2, {}, {"brentilda"});
	all(0x3A, 0x45, {"note-door"}, {"note-882"}); flag(0xB9); check("double energy", {"double-health"});
	put32(moves, allMoves & ~0x40000); frames(2); check("not every move", {}); put32(moves, allMoves); frames(2); check("moves", {"moves"});

	// Things to carry
	start(); item(eggs, 100); item(red, 50); item(gold, 9); check("not enough", {}); item(gold, 10); check("pockets", {"pockets"});
	for (int i = 4; i <= 8; i++) item(lives, i);
	check("eight", {}); item(lives, 9); check("nine", {"lives"});

	// 100 notes without losing energy
	start(); go(mumbos); for (int i = 1; i <= 100; i++) note(1, i); check("untouched", {"untouched"});
	start(); go(mumbos); for (int i = 1; i <= 100; i++) { note(1, i); if (i == 50) item(health, 4); } check("touched", {});
	go(lair); item(noteItem, 0); item(health, 5); go(mumbos); for (int i = 1; i <= 100; i++) note(1, i); check("the second time", {"untouched"});
	start(); go(mumbos); for (int i = 1; i <= 50; i++) note(1, i); item(noteItem, 0); for (int i = 50; i <= 100; i++) note(1, i); check("starting halfway", {});

	// Furnace Fun takes the moves away, and gives them back at the end
	auto quiz = [](int loss, int minigame) {
		uint32_t before = get(moves) << 24 | get(moves + 1) << 16 | get(moves + 2) << 8 | get(moves + 3);
		go(lair); go(beforeFurnace); go(furnace); put32(moves, 0); frames(20);
		if (loss == 1) item(health, 4);
		if (minigame) { put32(moves, before); go(minigame); if (loss == 2) item(health, 4); go(furnace); put32(moves, 0); frames(5); }
		bit(flags, 0xA6); put32(moves, before); frames(5);
	};
	start(); put32(moves, allMoves & ~1); quiz(1, 0); check("Furnace Fun", {"furnace-fun"});
	start(); put32(moves, 0x1FFF); quiz(0, 0x13); check("clean Furnace Fun", {"furnace-fun", "furnace-clean"});
	start(); quiz(2, 0x13); check("lost energy in a minigame", {"furnace-fun"});
	start(); go(beforeFurnace); go(furnace); item(health, 0); go(lair); item(health, 5); quiz(0, 0); check("clean the second time", {"furnace-fun", "furnace-clean"});

	// Gruntilda
	auto fight = [](bool hurt) { go(0x93); go(top); frames(20); if (hurt) item(health, item(health) - 1); bit(flags, 0xFC); frames(20); };
	start(); flag(0xA8); item(healthTotal, 6); item(health, 6); for (int i = 1; i <= 11; i++) time(i, 1310); fight(true); check("Gruntilda", {"grunty"});
	start(); flag(0xA8); item(healthTotal, 6); item(health, 6); for (int i = 1; i <= 11; i++) time(i, 1309); fight(true); check("in 4 hours", {"grunty", "grunty-fast"});
	start(); time(6, 20000); item(healthTotal, 8); item(health, 8); fight(true); check("without losing a life", {"grunty", "no-deaths"});
	start(); time(6, 20000); flag(0xA8); fight(true); check("with 5 pieces", {"grunty", "grunty-basic"});
	start(); time(6, 20000); flag(0xA8); item(healthTotal, 16); item(health, 16); fight(false); check("without losing energy", {"grunty", "grunty-clean"});
	start(); time(6, 20000); flag(0xA8); item(healthTotal, 8); item(health, 8); go(top); item(health, 0); frames(5); item(health, 8); frames(30);
	bit(flags, 0xFC); frames(5); check("at once after losing", {"grunty", "grunty-clean"});

	// Picture puzzles, which use a game of their own
	start(); go(house); put32(mode, puzzleMode); clear(); frames(5);
	put8(puzzles, 1); frames(2); check("a puzzle", {"puzzle"});
	for (int i = 1; i < 6; i++) put8(puzzles + i, 1);
	frames(2); check("6 puzzles", {}); put8(puzzles + 6, 1); frames(2); check("7 puzzles", {"puzzles"});

	// Games that are loaded, and the demos, unlock nothing
	start(); go(choose); everything(); frames(5); clear(); frames(5); everything(); frames(5); go(lair); go(mumbos); check("a finished game", {});
	clear(); frames(20); everything(); frames(20); check("back from the characters or a puzzle", {});
	memset(ram, 0, sizeof(ram)); startRules(); put32(mode, demo); clear(); go(mumbos); put32(moves, 0xFFFFFFFF); everything(); frames(5); clear(); frames(5); check("a demo", {});
	put32(mode, normal); go(choose); everything(); go(lair); check("the menu", {});
	return finish();
}
