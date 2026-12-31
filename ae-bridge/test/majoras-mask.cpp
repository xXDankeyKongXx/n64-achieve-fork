// Majora's Mask
#include "moments.h"

static uint32_t save;
static const int items = 0x70, equipment = 0x6D, upgrades = 0xB8, quest = 0xBC, week = 0xEF8;

static void startOnTitleScreen()
{
	memset(ram, 0, sizeof(ram));
	put32(save + 0x3CA0, 0xFF); // no file
	put32(save + 0x3CA8, 1);
	put8(save + 0x20, 4); // human
	put16(save + 0x34, 0x30); put16(save + 0x36, 0x30);
	put8(save + equipment, 0x11);
	for (int slot = 0; slot < 48; slot++) put8(save + items + slot, 0xFF); // nothing
	startRules();
}

static void openFile()
{
	put32(save + 0x3CA0, 0); put32(save + 0x3CA8, 2); frames(5);
	put32(save + 0x3CA8, 0); frames(5);
}

static void newGame() { startOnTitleScreen(); openFile(); }
static void item(int slot, int id) { put8(save + items + slot, id); frames(2); }
static void entrance(int scene) { put32(save, scene << 9); frames(5); }
static void event(int number, int flags) { put8(save + week + number, flags); frames(2); }

static void hurt() { put16(save + 0x36, 0x28); frames(2); }
static void dieAndRetry()
{
	put16(save + 0x36, 0); frames(100);
	put32(save + 0x3CB0, (uint32_t) -2); put16(save + 0x36, 0x30); frames(5);
	put32(save + 0x3CB0, 0); frames(5);
}
static void beatGoht() { put32(save + quest, 1 << 1); frames(2); }
static void beatMajora() { entrance(0x2A); }

int main()
{
	read();
	save = addresses["save"];

	newGame(); frames(200); check("a new game", {});

	item(0, 0x00); check("ocarina", {"ocarina"});
	frames(50); check("only once", {});
	item(1, 0x01); check("bow", {});
	item(4, 0x04); item(2, 0x02); check("two arrows", {});
	item(3, 0x03); check("three arrows", {"all-arrows"});
	item(0x10, 0x10); check("Great Fairy's Sword", {"great-fairy-sword"});
	for (int slot = 0x12; slot < 0x17; slot++) item(slot, 0x12);
	check("five bottles", {});
	item(0x17, 0x1D); check("six bottles", {"all-bottles"});
	item(0x17, 0x12); check("an emptied bottle", {});

	const std::map<int, std::pair<int, std::string>> own = {{0x1A, {0x47, "blast-mask"}}, {0x1C, {0x40, "great-fairy-mask"}},
		{0x20, {0x39, "bunny-hood"}}, {0x24, {0x3C, "romani-mask"}}, {0x27, {0x3F, "couples-mask"}}};
	item(0x1D, 0x32); check("Deku Mask", {});
	item(0x23, 0x33); check("Goron Mask", {"goron-mask"});
	item(0x29, 0x34); check("Zora Mask", {"zora-mask"});
	for (int slot = 0x18; slot < 0x2F; slot++) {
		if (slot == 0x1D || slot == 0x23 || slot == 0x29) continue;
		auto found = own.find(slot);
		item(slot, found == own.end() ? 0x3E : found->second.first);
		std::set<std::string> expected;
		if (found != own.end()) expected.insert(found->second.second);
		if (slot == 0x2E) expected.insert("all-masks");
		check("masks", expected);
	}
	item(0x2F, 0x35); check("Fierce Deity's Mask", {"fierce-deity"});

	const std::pair<int, std::string> gains[] = {{0, "woodfall"}, {1, "snowhead"}, {2, "great-bay"}, {3, "stone-tower"},
		{13, "song-of-healing"}, {15, "song-of-soaring"}, {18, "notebook"}, {6, ""}, {7, ""}, {8, ""}, {9, ""}, {10, ""}, {12, ""}, {14, ""}, {16, "all-songs"}};
	uint32_t have = 0;
	for (auto& each : gains) {
		have |= 1u << each.first; put32(save + quest, have); frames(2);
		check("quest", each.second.empty() ? std::set<std::string>{} : std::set<std::string>{each.second});
	}

	put8(save + 0x40, 1); frames(2); check("magic", {});
	put8(save + 0x41, 1); frames(2); check("double magic", {"double-magic"});
	put8(save + 0x42, 1); frames(2); check("double defense", {"double-defense"});
	event(23, 0x02); check("great spin", {"great-spin"});
	event(22, 0x01); check("ranch", {"ranch-defended"});
	event(35, 0x80); check("frogs", {"frog-choir"});
	put8(save + equipment, 0x12); frames(2); check("Razor Sword", {});
	put8(save + equipment, 0x13); frames(2); check("Gilded Sword", {"gilded-sword"});
	put8(save + equipment, 0x23); frames(2); check("Mirror Shield", {"mirror-shield"});
	put32(save + upgrades, 0x1000); frames(2); check("Adult's Wallet", {});
	put32(save + upgrades, 0x2000); frames(2); check("Giant's Wallet", {"giants-wallet"});
	put16(save + 0x46, 0x1FF); frames(2); check("9 owls", {});
	put16(save + 0x46, 0x83FF); frames(2); check("10 owls", {"all-owls"});
	put16(save + 0xEC0, 29); frames(2); check("29 swamp tokens", {});
	put16(save + 0xEC0, 30); frames(2); check("30 swamp tokens", {"swamp-spiders"});
	put16(save + 0xEC2, 30); frames(2); check("30 ocean tokens", {"ocean-spiders"});
	put16(save + 0xEDE, 4999); frames(2); check("4,999 rupees", {});
	put16(save + 0xEDE, 5000); frames(2); check("5,000 rupees", {"bank"});
	put16(save + 0x34, 0x130); frames(2); check("19 hearts", {});
	put16(save + 0x34, 0x140); frames(2); check("20 hearts", {"all-hearts"});

	// The notebook is full whichever entry comes last
	for (int last = 66; last <= 72; last++) {
		newGame();
		for (int i = 66; i <= 72; i++) if (i != last) event(i, i == 72 ? 0x7F : 0xFF);
		event(last, 0x7E); check("all but one entry", {});
		event(last, last == 72 ? 0x7F : 0xFF); check("the last entry", {"notebook-complete"});
	}

	newGame(); put16(save + 0x2A, 1); frames(2); check("the first return", {"first-reset"});
	put16(save + 0x2A, 2); frames(2); check("the second return", {});

	// Goht
	newGame(); entrance(0x41); frames(100); beatGoht(); check("Goht untouched", {"snowhead", "goht-untouched"});
	newGame(); entrance(0x41); hurt(); beatGoht(); check("Goht after being hurt", {"snowhead"});
	newGame(); hurt(); entrance(0x41); beatGoht(); check("hurt before Goht", {"snowhead", "goht-untouched"});
	newGame(); entrance(0x41); hurt(); entrance(0x21); entrance(0x41); beatGoht(); check("Goht on another visit", {"snowhead", "goht-untouched"});
	newGame(); entrance(0x41); dieAndRetry(); beatGoht(); check("Goht after a game over", {"snowhead", "goht-untouched"});
	newGame(); beatGoht(); unlocked.clear(); entrance(0x41); event(33, 0x80); check("Goht in a later cycle", {"goht-untouched"});
	newGame(); beatGoht(); check("somewhere else", {"snowhead"});

	// Majora
	newGame(); entrance(1); beatMajora(); check("ending with 3 hearts", {"majora", "majora-no-deity", "three-hearts"});
	newGame(); put16(save + 0x34, 0x40); entrance(1); beatMajora(); check("ending with 4 hearts", {"majora", "majora-no-deity"});
	newGame(); put16(save + 0x34, 0x40); entrance(1); put8(save + 0x20, 0); frames(50); put8(save + 0x20, 4); frames(5); beatMajora();
	check("ending with the Fierce Deity", {"majora"});
	newGame(); put16(save + 0x34, 0x40); entrance(1); put8(save + 0x20, 0); frames(50); put8(save + 0x20, 4); dieAndRetry(); beatMajora();
	check("the Fierce Deity before a game over", {"majora", "majora-no-deity"});
	newGame(); entrance(0x64); beatMajora(); check("Termina Field from the Moon", {});
	newGame(); entrance(1); entrance(8); beatMajora(); check("time ran out", {});

	// Opening a finished file earns nothing
	startOnTitleScreen();
	put32(save + 0x3CA0, 0); put32(save + 0x3CA8, 2); frames(3);
	for (int i = 0; i < 48; i++) put8(save + items + i, i);
	put32(save + quest, 0xFFFFFFFF); put8(save + equipment, 0x23); put32(save + upgrades, 0x2000); put16(save + 0x46, 0x3FF);
	put16(save + 0x34, 0x140); put16(save + 0x2A, 1); put16(save + 0xEC0, 30); put16(save + 0xEC2, 30); put16(save + 0xEDE, 5000);
	put8(save + 0x41, 1); put8(save + 0x42, 1);
	for (int i = 0; i < 100; i++) put8(save + week + i, 0xFF);
	frames(3); put32(save + 0x3CA8, 0); frames(100); check("opening a finished file", {});

	return finish();
}
