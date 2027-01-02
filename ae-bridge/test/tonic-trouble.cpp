// Tonic Trouble
#include "moments.h"

static const uint32_t darts = 0, dominoes = 2, propellers = 4, stones = 6, pigs = 8, feathers = 0xA, springs = 0xC, castle = 0x34; // In the save
static const uint32_t object = 0x1A0000, body = 0x1A0100, health = 0x1A0200; // Ed's

static uint32_t save(uint32_t what) { return addresses["save"] + what; }
static uint32_t antidotes(int level) { return 0xE + level * 4; }
static uint32_t thermometers(int level) { return 0x10 + level * 4; }
static void have(uint32_t what, int count) { put16(save(what), count); frames(3); }
static void byte(const char* what, int value) { put8(addresses[what] ^ 3, value); }
static void boss(int left, int most = 4) { put8(addresses["boss"], left); put8(addresses["boss"] + 1, most); frames(3); }
static void hurt(int left) { put8(health + 0x1C, left); frames(3); }

static void name(const char* level)
{
	char text[9] = {};
	strncpy(text, level, 8);
	for (int i = 0; i < 8; i++) put8(addresses["level"] + i, text[i]);
}

/** As the game does it: the name first, then no section while it loads */
static void go(const char* level, int section = 0)
{
	byte("mode", 6); frames(1);
	name(level); byte("mode", 5); frames(2);
	put32(addresses["section"], 0xFFFF); frames(5);
	put32(addresses["section"], section); frames(5);
	byte("mode", 9); frames(3);
}

static void start(const char* level = "", bool demo = false)
{
	memset(ram, 0, sizeof(ram));
	put32(addresses["pak"], 0x80000000 | addresses["save"]);
	put16(save(darts), 20); byte("lives", 6); byte("demo", demo);
	put32(addresses["best"], 95000); put32(addresses["section"], 0xFFFF);
	put32(addresses["ed"], 0x80000000 | object); put32(object + 4, 0x80000000 | body); put32(body + 4, 0x80000000 | health);
	put8(health + 0x1C, 5); put8(health + 0x1D, 5);
	byte("mode", 3); startRules(); frames(3);
	if (*level) go(level);
}

/** As the game does it: back to the last place for that, without loading the level */
static void again(int lives)
{
	byte("mode", 8); frames(1); byte("mode", 7); byte("lives", lives); frames(5); byte("mode", 9); frames(3);
}

static void ski(int time, int best)
{
	go("totalski");
	for (int i = 0; i <= time; i += 500) { put32(addresses["clock"], i); frames(1); }
	if (time < best) put32(addresses["best"], time);
	frames(3);
	go("sud0");
}

static void fill(int levels) { for (int i = 0; i < levels; i++) { put16(save(antidotes(i)), 20); put16(save(thermometers(i)), 10); } }

int main()
{
	read();
	start(); frames(60); check("the title", {});
	start("sud0"); check("a new game", {});

	// The Ski Slope
	start(); ski(120000, 95000); check("down the slope", {"ski-slope", "ski-safe"});
	start(); ski(87400, 95000); check("a record", {"ski-slope", "ski-safe", "ski-record"});
	start(); go("totalski"); put32(addresses["clock"], 60000); frames(3); again(5); put32(addresses["clock"], 66000); frames(3); go("sud0");
	check("lost a life there", {"ski-slope"});
	ski(120000, 95000); check("down again", {"ski-safe"});
	start(); go("totalski"); put32(addresses["clock"], 5000); frames(3); go("sud0"); check("another file", {});
	start(); go("sud0"); put32(addresses["best"], 80000); frames(3); check("a file with a record", {});

	// Pickups
	start("sud0"); have(antidotes(1), 1); check("an antidote", {"first-antidote"});
	have(antidotes(1), 2); check("another one", {});
	have(thermometers(1), 1); check("a thermometer", {"first-thermometer"});
	for (int i = 2; i <= 9; i++) have(thermometers(1), i);
	check("nine of them", {});
	have(thermometers(2), 1); check("ten of them", {"ten-thermometers"});
	start("sud0", true); have(antidotes(1), 1); have(thermometers(1), 1); go("north"); check("the game shows itself", {});
	start("sud0"); byte("mode", 13); have(antidotes(1), 1); check("not while playing", {});

	const std::pair<uint32_t, const char*> parts[] = {{springs, "springs"}, {propellers, "propellers"}, {stones, "stones"}, {feathers, "feathers"},
			{dominoes, "dominoes"}, {pigs, "pigs"}};
	for (auto part : parts) {
		start("sud0");
		for (int i = 1; i <= 5; i++) have(part.first, i);
		check("five", {});
		have(part.first, 6); check(part.second, {part.second});
	}
	start("sud0"); for (auto part : parts) have(part.first, 6);
	check("the code for all items", {});

	// Levels
	const char* levels[] = {"all-ski", "all-south", "all-cave", "all-hq", "all-north", "all-canyon", "all-glacier", "all-pyramid", "all-cooker"};
	for (int i = 0; i < 9; i++) {
		start("sud0"); put16(save(antidotes(i)), 15); put16(save(thermometers(i)), 9); frames(3); check("loaded", {});
		have(antidotes(i), 20); check("all antidotes", {});
		have(thermometers(i), 10); check(levels[i], i == 0 ? std::set<std::string>{levels[i], "ten-thermometers"} : std::set<std::string>{levels[i], "ten-thermometers"});
		start("sud0"); put16(save(antidotes(i)), 15); put16(save(thermometers(i)), 10); frames(3); check("loaded", {});
		have(antidotes(i), 20); check("with the bonus", {levels[i]});
	}
	start("sud0"); fill(9); frames(3); check("loaded a full file", {});
	start("sud0"); fill(2); have(antidotes(2), 9); check("49 antidotes", {});
	have(antidotes(2), 10); check("50 antidotes", {"antidotes-50"});
	start("sud0"); fill(4); have(antidotes(4), 17); check("97 antidotes", {});
	have(antidotes(5), 5); check("102 antidotes", {"antidotes-100"});
	start("sud0"); fill(7); have(antidotes(7), 19); have(antidotes(7), 20); check("160 antidotes", {"antidotes-160"});
	start("sud0"); fill(8); have(antidotes(8), 19); check("179 antidotes", {});
	have(antidotes(8), 20); check("180 antidotes", {"antidotes-180"});
	start("sud0"); fill(4); have(thermometers(4), 9); have(castle, 1); check("50 thermometers", {"thermometers-50"});
	start("land"); unlocked.clear(); fill(9); frames(3); for (int i = 1; i <= 9; i++) have(castle, i);
	check("99 thermometers", {});
	have(castle, 10); check("100 thermometers", {"thermometers-100", "castle-thermometers"});

	// Places
	const std::pair<const char*, const char*> places[] = {{"carota", "vegetables"}, {"north", "north"}, {"lecanyon", "canyon"}, {"cock01", "glacier"},
			{"pyramide", "pyramid"}, {"marmite", "cooker"}, {"land", "castle"}};
	for (auto place : places) { start("sud0"); go(place.first); check(place.second, {place.second}); }
	start("sud0"); go("cavedoc", 2); go("skymap"); go("death"); check("other places", {});
	start("sud0"); go("bigboss"); go("outro"); check("the code for the last battle", {});
	start("sud0"); fill(8); frames(3); go("bigboss"); check("the last battle", {"robot"});
	go("outro"); check("the ending", {"ending", "ending-perfect"});
	start("sud0"); fill(8); frames(3); go("bigboss"); again(5); check("lost a life", {"robot"});
	byte("lives", 6); go("outro"); check("the ending after that", {"ending"});
	start("sud0"); fill(8); frames(3); go("bigboss"); go("death"); go("bigboss"); go("outro");
	check("another try", {"robot", "ending", "ending-perfect"});
	start("sud0"); fill(8); frames(3); go("bigboss"); again(5); go("sud0"); go("bigboss"); go("outro");
	check("another try from somewhere else", {"robot", "ending", "ending-perfect"});

	// Mr. Robosuitcase
	start("cavedoc"); boss(4); go("cavedoc", 2); for (int i = 3; i > 0; i--) boss(i);
	check("one more hit", {});
	boss(0); check("the suitcase", {"suitcase", "suitcase-perfect"});
	start("cavedoc"); boss(4); go("cavedoc", 2); hurt(4); hurt(5); for (int i = 3; i >= 0; i--) boss(i);
	check("got hurt", {"suitcase"});
	start("cavedoc"); boss(4); go("cavedoc", 2); boss(2); hurt(4); hurt(5); boss(4); again(5);
	for (int i = 3; i >= 0; i--) boss(i);
	check("tried again", {"suitcase", "suitcase-perfect"});
	start("pyramide"); unlocked.clear(); go("pyramide", 2); boss(4); for (int i = 3; i >= 0; i--) boss(i);
	check("something else there", {});

	start("sud0"); for (int i = 7; i <= 9; i++) { byte("lives", i); frames(3); }
	check("nine lives", {});
	byte("lives", 10); frames(3); check("ten lives", {"lives"});
	return finish();
}
