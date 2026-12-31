// Plays made-up moments of Ocarina of Time through the real rules. Run with run.sh.
#include "../src/achievements.h"

#include <iostream>
#include <map>
#include <set>
#include <sstream>
#include <string>
#include <string.h>
#include <vector>

static uint8_t ram[0x800000];
static std::map<int, std::string> names;
static std::set<std::string> unlocked;
static std::vector<std::pair<std::string, std::string>> rules;
static uint32_t save, play;
static int failures = 0;

static void onUnlocked(int id) { unlocked.insert(names[id]); }

// The console is big-endian and the emulator keeps its memory as native 32-bit words
static void put8(uint32_t address, uint8_t value) { ram[address ^ 3] = value; }
static void put16(uint32_t address, uint16_t value) { put8(address, value >> 8); put8(address + 1, value & 0xFF); }
static void put32(uint32_t address, uint32_t value) { put16(address, value >> 16); put16(address + 2, value & 0xFFFF); }
static void frames(int count) { while (count-- > 0) achievementsFrame(ram); }

static void check(const char* what, std::set<std::string> expected)
{
	if (unlocked != expected) {
		failures++;
		std::cout << "FAILED: " << what << ", got:";
		for (const std::string& name : unlocked) std::cout << " " << name;
		std::cout << std::endl;
	}
	unlocked.clear();
}

static void startOnTitleScreen()
{
	memset(ram, 0, sizeof(ram));
	put32(save + 0x1354, 0xFF); // no file
	put32(save + 0x135C, 1);
	put16(save + 0x2E, 0x30);
	put16(save + 0x30, 0x30);
	for (int slot = 0; slot < 24; slot++) put8(save + 0x74 + slot, 0xFF); // nothing
	names.clear();
	unlocked.clear();
	achievementsStart(onUnlocked);
	for (size_t i = 0; i < rules.size(); i++) {
		names[(int) i + 1] = rules[i].first;
		int error = achievementsAdd((int) i + 1, rules[i].second.c_str());
		if (error != 0) { failures++; std::cout << "FAILED: rule " << rules[i].first << " error " << error << std::endl; }
	}
	frames(5);
}

static void openFile()
{
	put32(save + 0x1354, 0);
	put32(save + 0x135C, 2);
	frames(5);
	put32(save + 0x135C, 0);
	frames(5);
}

static void newGame() { startOnTitleScreen(); openFile(); }
static void scene(uint16_t id, uint32_t clear) { put16(play + 0xA4, id); put32(play + 0x1D3C, clear); }

int main()
{
	std::string line;
	std::getline(std::cin, line);
	std::istringstream(line) >> std::hex >> save >> play;
	while (std::getline(std::cin, line)) rules.push_back({line.substr(0, line.find('\t')), line.substr(line.find('\t') + 1)});

	newGame(); frames(200); check("a new game", {});

	put16(save + 0x9C, 0x1101); frames(2); check("sword", {"kokiri-sword"});
	frames(50); check("only once", {});

	const std::pair<int, std::string> gear[] = {{4, "deku-shield"}, {5, "hylian-shield"}, {9, "goron-tunic"},
		{10, "zora-tunic"}, {13, "iron-boots"}, {14, "hover-boots"}};
	uint16_t equipment = 0x1101;
	for (auto& each : gear) {
		equipment |= 1u << each.first; put16(save + 0x9C, equipment); frames(2); check(each.second.c_str(), {each.second});
	}
	const int fireArrow = 0x78, iceArrow = 0x7E, lightArrow = 0x84, bottles = 0x86;
	put8(save + lightArrow, 0x12); frames(2); check("light arrow", {});
	put8(save + fireArrow, 0x04); frames(2); check("two arrows", {});
	put8(save + iceArrow, 0x0C); frames(2); check("three arrows", {"all-arrows"});
	put8(save + bottles, 0x14); put8(save + bottles + 1, 0x18); frames(2); put8(save + bottles + 2, 0x1A); frames(2);
	put8(save + bottles + 3, 0x1B); frames(50); check("three bottles and Ruto's Letter", {});
	put8(save + bottles + 3, 0x14); frames(2); check("four bottles", {"all-bottles"});

	const std::pair<int, std::string> quest[] = {{18, "kokiri-emerald"}, {19, "goron-ruby"}, {20, "zora-sapphire"},
		{5, "light-medallion"}, {0, "forest-medallion"}, {1, "fire-medallion"}, {2, "water-medallion"},
		{4, "shadow-medallion"}, {3, "spirit-medallion"}, {13, "eponas-song"}, {15, "suns-song"}, {17, "song-of-storms"}};
	uint32_t items = 0;
	for (auto& each : quest) {
		items |= 1u << each.first; put32(save + 0xA4, items); frames(2); check(each.second.c_str(), {each.second});
	}
	for (int bit = 6; bit <= 16; bit++) if (bit != 13 && bit != 15) {
		items |= 1u << bit; put32(save + 0xA4, items); frames(2);
		check("songs", bit == 16 ? std::set<std::string>{"all-songs"} : std::set<std::string>{});
	}
	put16(save + 0xD0, 9); frames(2); check("9 tokens", {});
	put16(save + 0xD0, 10); frames(2); check("10 tokens", {"skulltulas-10"});
	put16(save + 0xD0, 50); frames(2); check("50 tokens", {"skulltulas-50"});
	put16(save + 0xD0, 100); frames(2); check("100 tokens", {"skulltulas-100"});
	put16(save + 0x9C, equipment | 0x40); frames(2); check("mirror shield", {"mirror-shield"});
	put8(save + 0x3E, 1); frames(2); check("Biggoron's Sword", {"biggoron-sword"});
	put16(save + 0x2E, 0x130); frames(2); check("19 hearts", {});
	put16(save + 0x2E, 0x140); frames(2); check("20 hearts", {"all-hearts"});
	put32(save + 0x135C, 3); frames(2); check("ending", {"hero-of-time"});

	// With 3 hearts and 3 pieces of a fourth, then with 4 hearts
	newGame(); put32(save + 0xA4, 3u << 28); frames(5); put32(save + 0x135C, 3); frames(2);
	check("ending with 3 hearts", {"hero-of-time", "three-hearts"});
	newGame(); put16(save + 0x2E, 0x40); frames(5); put32(save + 0x135C, 3); frames(2);
	check("ending with 4 hearts", {"hero-of-time"});

	// The last bottle can also be a new one
	newGame(); for (int i = 0; i < 3; i++) put8(save + 0x86 + i, 0x14);
	frames(5); check("three bottles", {}); put8(save + 0x89, 0x20); frames(2); check("a new last bottle", {"all-bottles"});

	// Opening a finished file earns nothing
	startOnTitleScreen();
	put32(save + 0x1354, 0); put32(save + 0x135C, 2); frames(3);
	put32(save + 0xA4, 0x00FFFFFF); put16(save + 0x9C, 0x7777); put16(save + 0xD0, 100); put16(save + 0x2E, 0x140); put8(save + 0x3E, 1);
	put8(save + 0x78, 0x04); put8(save + 0x7E, 0x0C); put8(save + 0x84, 0x12); put32(save + 0x86, 0x14141414);
	frames(3); put32(save + 0x135C, 0); frames(100); check("opening a finished file", {});

	// Nor does loading a save state, but playing on from it does
	newGame();
	put32(save + 0xA4, 1u << 13); achievementsStateLoaded(); frames(50); check("loading a state", {});
	put32(save + 0xA4, 1u << 13 | 1u << 17); frames(2); check("playing on", {"song-of-storms"});

	// Queen Gohma
	newGame(); scene(0, 0); frames(50); scene(17, 0); frames(500); scene(17, 1); frames(2); check("Gohma unhurt", {"gohma-untouched"});
	newGame(); scene(0, 0); frames(50); scene(17, 0); frames(100); put16(save + 0x30, 0x28); frames(500);
	scene(17, 1); frames(9); check("Gohma, hurt", {});
	scene(0, 0); frames(50); scene(17, 1); frames(200); check("coming back after the fight", {});
	newGame(); scene(0, 0); frames(50); scene(17, 0); frames(1); scene(17, 1); frames(200); check("room already cleared", {});
	newGame(); scene(0, 0); frames(50); scene(17, 0); achievementsStateLoaded(); frames(200); scene(17, 1); frames(9);
	check("state from the middle of the fight", {});
	achievementsStop(); frames(5); check("stopped", {});

	std::cout << (failures ? "FAILED" : "OK") << std::endl;
	return failures ? 1 : 0;
}
