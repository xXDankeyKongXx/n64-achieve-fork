// Super Smash Bros.
#include "moments.h"

static uint32_t save, scene, vs, bonusStage;
enum { boot = 27, title = 1, message = 12, challenger = 13, intro = 14, vsBattle = 22, vsResults = 24, ending = 48, continues = 49,
	stageClear = 51, bonus = 53 };
enum { targetsStage = 3, platformsStage = 7, race = 11, masterHand = 13 };
static const int everyone = 12;

static void go(int number) { put8(scene + 1, ram[scene ^ 3]); put8(scene, number); }
static uint32_t record(int fighter) { return save + 0x45C + fighter * 0x20; }
static void difficulty(int level, int stocks = 3) { put8(save + 0x45A, level); put8(save + 0x45B, stocks - 1); }
static void start() { memset(ram, 0, sizeof(ram)); put8(scene, boot); startRules(); go(title); frames(5); difficulty(1); }
static void bonuses(std::set<int> list)
{
	uint32_t masks[2] = {0, 0};
	for (int each : list) masks[each / 32] |= 1u << each % 32;
	put32(scene + 0x2C, masks[0]); put32(scene + 0x30, masks[1]);
}
static void time(int seconds) { put32(scene + 0x60, seconds * 60); }

/** A fight of 1P Game, up to its results. The scene is the title's number while fighting. */
static void fight(int stage, std::set<int> list, int seconds = 100)
{
	go(intro); put8(scene + 0x17, stage); frames(10);
	go(title); put8(scene + 0x73, 2); time(0); frames(20); time(seconds);
	bonuses(list); put32(scene + 0x1C, 30); frames(3);
	go(stageClear); frames(10);
}
static void finishGame(int fighter)
{
	put8(record(fighter) + 0x1D, 1); put8(scene + 0x17, 14); go(ending);
	frames(10); go(56); frames(5); go(55); frames(5); go(boot); frames(5);
}
static void unlock(int number) { go(challenger); frames(5); go(title); frames(5); go(message); frames(20); put8(save + 0x457, ram[(save + 0x457) ^ 3] | 1 << number); go(boot); frames(5); }

/** Break the Targets or Board the Platforms, in 1P Game or for practice */
static void tasks(bool targets, int fighter, int done, int seconds, bool practice = false)
{
	const uint32_t count = addresses[targets ? "targets" : "platforms"] ^ 3;
	if (practice) { go(targets ? 19 : 20); frames(5); } else { go(intro); put8(scene + 0x17, targets ? targetsStage : platformsStage); frames(5); }
	go(bonus); put8(bonusStage + 0x11, 0); put8(count, 0); frames(2); put8(count, 10); frames(5);
	put8(bonusStage + 0x11, 1);
	for (int left = 9; left >= 10 - done; left--) {
		put32(bonusStage + 0x18, seconds * 60 / 10 * (10 - left)); put8(count, left);
		if (left == 0) put8(bonusStage + 0x11, 5);
		frames(3);
	}
	uint32_t best = record(fighter) + (targets ? 0x14 : 0x1C);
	if (ram[best ^ 3] < done) put8(best, done);
	bonuses(done == 10 ? std::set<int>{18} : std::set<int>{});
	go(practice ? (targets ? 19 : 20) : stageClear); frames(5);
}

/** Leaves the results on the screen */
static void battle(int stage, int computers, int level, int stocksLeft, int kos = 0, int falls = 0)
{
	go(vsBattle);
	put8(vs, 1); put8(vs + 1, stage); put8(vs + 3, 2); put8(vs + 4, 1); put8(vs + 5, computers);
	for (int player = 0; player < 4; player++) {
		uint32_t at = vs + 0x20 + player * 0x74;
		bool there = player <= computers;
		put8(at, player ? level : 9); put8(at + 2, player == 0 ? 0 : there ? 1 : 2);
		put8(at + 0xB, 2);
	}
	put32(vs + 0x30, 0); put32(vs + 0x3C, 0);
	frames(10);
	for (int player = 1; player <= computers; player++) put8(vs + 0x20 + player * 0x74 + 0xB, stocksLeft >= 0 ? 255 : 0);
	put8(vs + 0x2B, stocksLeft); put32(vs + 0x30, falls); put32(vs + 0x3C, kos / 2); put32(vs + 0x44, kos - kos / 2);
	go(vsResults); frames(3); put8(save + 0x5DD, ram[(save + 0x5DD) ^ 3] | (stage < 8 ? 1 << stage : 0));
	put8(save + 0x5DC, stage == 8 ? 1 : 0); frames(5);
}

int main()
{
	read();
	save = addresses["save"]; scene = addresses["scene"]; vs = addresses["vs"]; bonusStage = addresses["tasks"];

	start(); frames(100); check("nothing yet", {});
	go(intro); put8(scene + 0x17, 0); frames(5); go(title); time(20); bonuses({13, 20, 5}); frames(5); go(continues); frames(5);
	check("losing the first fight", {});
	fight(0, {}); check("first fight", {"first-fight"});
	fight(0, {}); check("again", {});

	// What a fight can be won with
	const std::map<int, std::string> ways = {{1, "star-ko"}, {11, "star-ko"}, {3, "shield"}, {4, "throws"}, {5, "aerials"}, {6, "projectiles"},
		{7, "two-hundred"}, {9, "items"}, {13, "half-minute"}, {29, "tomatoes"}, {36, "pokemon"}, {37, "mine"}, {38, "taunt"}};
	for (int number = 0; number < 58; number++) {
		start(); fight(2, {number});
		auto found = ways.find(number);
		check("one bonus", found == ways.end() ? std::set<std::string>{} : std::set<std::string>{found->second});
	}
	start(); fight(2, {20}); check("no damage on Easy", {});
	difficulty(2); fight(2, {20}); check("no damage on Normal", {"no-damage"});

	// Single stages
	start(); fight(1, {}, 61); check("Yoshi Team, slow", {}); fight(1, {}, 60); check("Yoshi Team", {"yoshi-team"});
	fight(4, {}); check("Mario Bros., ally lost", {}); fight(4, {24}); check("Mario Bros.", {"mario-bros"});
	start(); fight(4, {25}); check("Mario Bros., ally unharmed", {"mario-bros"});
	fight(6, {}); check("Giant DK, ally lost", {}); fight(6, {22}); check("Giant DK", {"giant-dk"});
	start(); fight(6, {23}); check("Giant DK, allies unharmed", {"giant-dk"});
	fight(10, {}, 61); check("Metal Mario, slow", {}); fight(10, {}, 60); check("Metal Mario", {"metal-mario"});
	fight(12, {}, 91); check("Polygon Team, slow", {}); fight(12, {}, 90); check("Polygon Team", {"polygons"});

	// Race to the Finish
	auto run = [](int left, int stocks, std::set<int> list) {
		go(intro); put8(scene + 0x17, race); frames(5); go(title); frames(5);
		put32(scene + 0x1C, left); put8(scene + 0x73, stocks); bonuses(list); go(stageClear); frames(5);
	};
	start(); difficulty(2);
	run(0, 2, {}); check("out of time", {});
	run(12, 255, {}); check("out of stocks", {});
	run(12, 0, {}); check("race", {"race"});
	start(); difficulty(2); run(12, 2, {20}); check("race without damage", {"race", "race-clean"});

	// The whole game
	start(); fight(masterHand, {22}); finishGame(0); check("finished on Easy", {"master-hand"});
	start(); fight(masterHand, {22, 23, 25}); finishGame(0); check("without falls on Easy", {"master-hand"});
	start(); difficulty(2); fight(masterHand, {22, 23, 25}); check("without falls", {"no-falls"}); finishGame(0); check("finished", {"master-hand"});
	start(); difficulty(2); put32(scene + 0x24, 1); fight(masterHand, {22, 23, 25}); finishGame(0); check("time ran out once", {"master-hand"});
	start(); fight(masterHand, {22, 26}); check("8 minutes", {"eight-minutes"}); finishGame(0); check("finished in time", {"master-hand"});
	start(); difficulty(3); fight(masterHand, {22}); finishGame(0); check("Hard", {"master-hand", "no-continues"});
	start(); difficulty(3); put32(scene + 0x24, 2); fight(masterHand, {22}); finishGame(0); check("Hard with continues", {"master-hand"});
	start(); difficulty(4); put32(scene + 0x24, 2); fight(masterHand, {22}); finishGame(0); check("Very Hard with continues", {"master-hand", "very-hard"});
	start(); difficulty(2, 1); fight(masterHand, {22}); finishGame(0); check("one stock", {"master-hand", "one-stock"});
	start(); difficulty(1, 1); fight(masterHand, {22}); finishGame(0); check("one stock on Easy", {"master-hand"});
	start(); fight(masterHand, {22}); finishGame(11); check("the first of all fighters", {"master-hand"});
	for (int fighter = everyone - 2; fighter >= 0; fighter--) {
		fight(masterHand, {22}); finishGame(fighter);
		check("each fighter", fighter ? std::set<std::string>{} : std::set<std::string>{"all-fighters"});
	}

	// Newcomers and the rest
	start();
	const char* prizes[] = {"luigi", "ness", "captain-falcon", "jigglypuff", "mushroom-kingdom", nullptr, "item-switch"};
	for (int number = 0; number < 7; number++) { unlock(number); check("a prize", prizes[number] ? std::set<std::string>{prizes[number]} : std::set<std::string>{}); }

	// Bonus stages
	start(); tasks(true, 0, 9, 25); check("9 targets", {}); tasks(true, 0, 10, 31); check("targets", {"targets"});
	start(); tasks(true, 0, 10, 30, true); check("targets in practice", {"targets", "targets-fast"});
	start(); tasks(false, 0, 9, 25); check("9 platforms", {}); tasks(false, 0, 10, 25); check("platforms", {"platforms"});
	start(); tasks(true, 0, 10, 50); tasks(false, 0, 10, 50); check("the first of each", {"targets", "platforms"});
	for (int fighter = 1; fighter < everyone; fighter++) {
		bool last = fighter == everyone - 1;
		if (last) { tasks(true, fighter, 9, 50); tasks(false, fighter, 9, 50, true); check("119 of each", {}); }
		tasks(true, fighter, 10, 50, fighter % 2); check("targets", last ? std::set<std::string>{"targets-all"} : std::set<std::string>{});
		tasks(false, fighter, 10, 50, fighter % 3); check("platforms", last ? std::set<std::string>{"platforms-all"} : std::set<std::string>{});
	}

	// VS
	start(); for (int stage = 8; stage >= 0; stage--) { battle(stage, 1, 3, 1); check("stages", stage ? std::set<std::string>{} : std::set<std::string>{"vs-stages"}); }
	start(); battle(0, 3, 8, 0); check("three of level 8", {}); battle(0, 2, 9, 0); check("two of level 9", {});
	battle(0, 3, 9, -1); check("lost", {}); battle(0, 3, 9, 0); check("three of level 9", {"vs-three"});
	start(); put8(vs + 2, 1); battle(0, 3, 9, 0, 10); check("teams", {}); put8(vs + 2, 0);
	put8(vs + 8, 1); battle(0, 3, 9, 0); check("handicap", {});
	start(); battle(0, 1, 3, 1, 9); check("9 KOs", {}); battle(0, 1, 3, 1, 10, 1); check("fell once", {}); battle(0, 1, 3, 1, 10); check("10 KOs", {"vs-ten"});

	// Starting with a finished save unlocks nothing
	memset(ram, 0, sizeof(ram)); startRules(); put8(scene, boot); frames(5);
	for (int fighter = 0; fighter < everyone; fighter++) { put8(record(fighter) + 0x14, 10); put8(record(fighter) + 0x1C, 10); put8(record(fighter) + 0x1D, 1); }
	put8(save + 0x457, 0x7F); put8(save + 0x5DC, 1); put8(save + 0x5DD, 0xFF); difficulty(4, 1); frames(5);
	go(28); frames(5); go(title); frames(5); go(7); frames(50); go(vsBattle); frames(5); go(title); frames(50);
	check("a finished save", {});
	fight(2, {}); battle(1, 1, 3, 1); check("and playing on", {});
	return finish();
}
