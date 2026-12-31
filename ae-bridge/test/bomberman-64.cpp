// Bomberman 64
#include "moments.h"

static uint32_t save, game;
static const int map = 0x21, files = 0x1F, custom = 0x25;

static void scene(int number) { put32(game + 4, number); frames(5); }
static void bit(int number, bool on = true)
{
	uint32_t at = save + number / 8;
	int flag = 1 << number % 8;
	put8(at, on ? ram[at ^ 3] | flag : ram[at ^ 3] & ~flag);
}
static void card(int stage, int number, bool on = true) { bit(44 + stage * 5 + number, on); }
static void part(int group, int number, bool on = true) { bit(group * 11 + number, on); }

static void startOnTitleScreen() { memset(ram, 0, sizeof(ram)); put32(game + 4, 0x19); startRules(); }
static void openFile()
{
	scene(files); scene(map);
	for (int group = 0; group < 4; group++) part(group, 1);
	frames(5);
}
static void newGame() { startOnTitleScreen(); openFile(); }
static void enter() { scene(map); put32(game + 0x70, 0); scene(0x28); }
static void win(int stage)
{
	put32(game + 0x70, 5000); frames(5);
	put32(save + 0x6C + stage * 4, 5000); put32(game + 0x40, 8); frames(30);
	put32(game + 0x40, 0); frames(5);
}
static void play(int stage) { enter(); win(stage); scene(map); }
/** Wins the first stage again, which counts what is there now */
static void again() { play(0); }

int main()
{
	read();
	save = addresses["save"];
	game = addresses["game"];

	newGame(); enter(); frames(200); scene(map); check("a new game", {});

	const std::map<int, std::string> wins = {{0, "first-stage"}, {1, "sirius-test"}, {3, "green-garden"}, {5, "artemis"},
		{7, "blue-resort"}, {9, "orion"}, {11, "red-mountain"}, {13, "regulus"}, {15, "white-glacier"}, {17, "cerberus"},
		{19, "altair"}, {21, "palace-magician"}, {23, "sirius"}};
	for (int stage = 0; stage < 24; stage++) {
		if (stage == 23) put32(game + 0x78, 10801);
		play(stage);
		std::set<std::string> expected;
		auto found = wins.find(stage);
		if (found != wins.end()) expected.insert(found->second);
		if (stage == 15) expected.insert("four-anchors");
		check("winning a stage", expected);
		play(stage); check("winning it again", {});
	}

	newGame(); play(15); play(11); play(7); check("three worlds, last ones first", {"white-glacier", "red-mountain", "blue-resort"});
	play(3); check("the fourth", {"green-garden", "four-anchors"});

	newGame(); put32(game + 0x78, 10800); play(23); check("Sirius in 3 hours", {"sirius", "sirius-fast"});
	newGame(); put32(save + 0x24, 1); play(19); check("Altair in Hard mode", {"altair", "altair-hard"});

	// Gold Cards
	newGame(); play(0); check("no cards", {"first-stage"});
	enter(); card(0, 0); frames(50); check("a card, not won yet", {});
	card(0, 0, false); scene(map); again(); check("left the stage, which takes it back", {});
	enter(); card(0, 0); win(0); scene(map); check("first card", {"first-card"});
	enter(); card(0, 4); win(0); scene(map); check("target time", {"target-time"});
	const std::map<int, std::string> worlds = {{3, "green-garden-cards"}, {7, "blue-resort-cards"}, {11, "red-mountain-cards"},
		{15, "white-glacier-cards"}, {19, "black-fortress-cards"}, {23, "rainbow-palace-cards"}};
	for (int stage = 0; stage < 24; stage++) {
		enter();
		for (int number = 0; number < 5; number++) card(stage, number);
		win(0); scene(map);
		std::set<std::string> expected;
		auto found = worlds.find(stage);
		if (found != worlds.end()) expected.insert(found->second);
		if (stage == 1) expected.insert("ten-cards");
		if (stage == 9) expected.insert("fifty-cards");
		if (stage == 11) expected.insert("twelve-targets");
		if (stage == 19) expected.insert("rainbow-palace");
		if (stage == 23) expected.insert("all-cards");
		check("five cards a stage", expected);
	}
	newGame(); play(0); check("start", {"first-stage"});
	enter(); for (int stage = 1; stage < 24; stage++) for (int number = 0; number < 5; number++) card(stage, number);
	for (int number = 0; number < 4; number++) card(0, number);
	win(0); scene(map);
	check("119 cards", {"first-card", "target-time", "ten-cards", "fifty-cards", "twelve-targets", "rainbow-palace", "blue-resort-cards",
		"red-mountain-cards", "white-glacier-cards", "black-fortress-cards", "rainbow-palace-cards"});

	// Custom parts
	newGame(); play(0); check("4 parts", {"first-stage"});
	scene(custom); scene(map); enter(); part(0, 2); frames(50); check("found a part, not won yet", {}); win(0); scene(map); check("first part", {"new-outfit"});
	enter(); for (int number = 3; number < 7; number++) part(0, number);
	win(0); scene(map); check("9 parts", {});
	enter(); part(3, 10); win(0); scene(map); check("10 parts", {"ten-parts"});
	enter(); for (int number = 2; number < 7; number++) part(1, number);
	win(0); scene(map); check("15 parts", {});
	enter(); part(2, 10); win(0); scene(map); check("16 parts", {"sixteen-parts"});

	// Lives
	newGame(); enter(); for (int lives = 2; lives < 12; lives++) { put32(game + 0x54, lives); frames(5); }
	check("lives", {"nine-lives"});

	// Opening a finished file unlocks nothing, not even when a stage is won again
	startOnTitleScreen(); enter(); frames(50); // The game plays by itself on the title screen
	scene(files);
	for (int number = 0; number < 164; number++) bit(number);
	for (int stage = 0; stage < 24; stage++) put32(save + 0x6C + stage * 4, 4000);
	put32(save + 0x24, 1); put32(game + 0x54, 9);
	scene(map); again(); scene(custom); again(); check("a finished file", {});
	scene(files); memset(ram + save, 0, 0xD0); scene(map); check("then an empty one", {});
	return finish();
}
