// Plays made-up moments of a game through the real rules. Run with run.sh.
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
static std::map<std::string, uint32_t> addresses; // Of this version of the game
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

static void startRules()
{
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

static void read()
{
	std::string line;
	std::getline(std::cin, line);
	std::istringstream in(line);
	std::string name;
	while (in >> name) in >> std::hex >> addresses[name];
	while (std::getline(std::cin, line)) rules.push_back({line.substr(0, line.find('\t')), line.substr(line.find('\t') + 1)});
}

static int finish()
{
	achievementsStop(); frames(5); check("stopped", {});
	std::cout << (failures ? "FAILED" : "OK") << std::endl;
	return failures ? 1 : 0;
}
