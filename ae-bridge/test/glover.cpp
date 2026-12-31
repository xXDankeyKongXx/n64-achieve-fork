// Glover
#include "moments.h"

static uint32_t state, saves, stats;
static int current; // Save slot
static const int score = 0, garibs = 1, lives = 2, health = 3, levelTime = 4;
static const int stageDone = 1, worldDone = 3, bonusDone = 5, toCastle = 13;

static uint32_t get32(uint32_t at) { return ram[at ^ 3] << 24 | ram[(at + 1) ^ 3] << 16 | ram[(at + 2) ^ 3] << 8 | ram[(at + 3) ^ 3]; }
static void stat(int number, uint32_t value) { put32(stats + number * 4, value); }
static uint32_t save() { return saves + current * 28; }
static void slot(int number) { current = number; put16(addresses["slot"], number); }

static void menu() { put8(state, 1); put8(state + 0x54, 0); frames(5); }
static void startOnTitleScreen()
{
	memset(ram, 0, sizeof(ram));
	const uint16_t best[] = {90, 150, 270, 135, 225, 450, 360, 330, 120, 110, 500, 315, 360, 150, 190, 180, 450, 450, 135, 85, 315, 225, 315, 270, 40, 315, 180, 600, 360, 190};
	for (int i = 0; i < 30; i++) put16(addresses["times"] + i * 6, best[i]);
	put32(addresses["actor"], 0x80300000);
	menu(); startRules();
}
static void enter(int level)
{
	put8(state + 2, ram[(state + 1) ^ 3]); put8(state + 1, level); put8(state, 8); frames(3); // The level changes before the mode does
	put8(state + 3, level < 10 || level > 41 ? 0 : level >= 40 ? 6 : (level - 10) / 5 + 1);
	put8(state + 0x54, 0); stat(garibs, 0); stat(levelTime, 0);
	put8(state, level >= 46 ? 5 : 4); frames(5);
	for (int i = 1; i < 10; i++) { stat(levelTime, i); frames(3); }
}
static void newGame(int difficulty = 1)
{
	startOnTitleScreen(); slot(0); put8(save() + 0x11, difficulty);
	stat(lives, 5); stat(health, 3); enter(46); enter(0);
}
/** Leaves through an exit that counts, unless reason is toCastle */
static void leave(int reason, bool allGaribs = false)
{
	int level = ram[(state + 1) ^ 3], place = level == 41 ? 29 : level == 40 ? 28 : level - 10;
	put8(state + 0x11, reason); put8(state + 0x54, reason == toCastle ? 1 : 3); frames(20);
	put8(state, reason == worldDone ? 9 : reason == toCastle ? 8 : 7); frames(1);
	if (reason != toCastle) put32(save() + 4, get32(save() + 4) | 1u << place);
	if (allGaribs) put32(save() + 8, get32(save() + 8) | 1u << place);
	frames(20);
}
static void play(int level, bool allGaribs = false, int reason = stageDone) { enter(level); leave(reason, allGaribs); }
static void hurt() { stat(health, 2); frames(10); }

int main()
{
	read();
	state = addresses["state"]; saves = addresses["saves"]; stats = addresses["stats"];

	newGame(); enter(42); enter(10); leave(toCastle); enter(0); check("looking around", {});
	play(10); check("a stage", {"stage", "untouched"});
	play(12); check("another", {});
	newGame(); enter(10); hurt(); leave(stageDone); check("hurt", {"stage"});
	enter(11); stat(health, 3); frames(3); stat(lives, 4); frames(3); leave(stageDone); check("fell", {});

	const char* worlds[] = {"atlantis", "carnival", "pirates", "prehistoric", "fortress", "space"};
	for (int i = 0; i < 6; i++) {
		std::string name = worlds[i];
		newGame(); enter(i == 5 ? 40 : 13 + i * 5); hurt(); leave(worldDone); check("a boss", {name});
		newGame(); play(i == 5 ? 41 : 14 + i * 5, false, bonusDone); check("a bonus level", {name + "-bonus"});
		newGame(); enter(i == 5 ? 41 : 14 + i * 5); put8(state + 0x11, 5); put8(state + 0x54, 1); frames(20); check("time up in one", {});
		newGame(); play(10 + i * 5, true); play(11 + i * 5, true); play(12 + i * 5); check("missed one", {"stage", "untouched"});
		play(12 + i * 5, true); check("every Garib", {name + "-garibs"});
	}
	newGame(); play(13, false, worldDone); check("a boss without being hurt", {"atlantis", "boss-clean"});

	// All of a world
	newGame(); hurt(); play(17); play(15); play(16); play(18, false, worldDone); check("one world", {"stage", "untouched", "carnival", "boss-clean", "one-world"});
	newGame(); play(35); play(36); play(37); enter(38); enter(39); play(40, false, worldDone); check("space", {"stage", "untouched", "space", "boss-clean", "one-world"});
	newGame(); play(10); play(11); enter(0); play(12); play(13, false, worldDone); check("back to the castle", {"stage", "untouched", "atlantis", "boss-clean"});
	newGame(); play(10); play(11); enter(12); stat(lives, 4); frames(5); leave(stageDone); play(13, false, worldDone);
	check("lost a life", {"stage", "untouched", "atlantis", "boss-clean"});
	newGame(); play(10); play(12); play(13, false, worldDone); check("two stages", {"stage", "untouched", "atlantis", "boss-clean"});

	// The end
	newGame(0); enter(8); put8(save() + 0x12, 1); frames(5); check("in the cave", {});
	put8(save() + 0x13, 1); frames(5); check("a crystal", {"crystal"});
	put8(save() + 0x13, 7); frames(5); enter(47); check("the end on Easy", {"ending"});
	newGame(); enter(47); check("the credits", {}); enter(8); enter(47); check("the end", {"ending", "ending-normal"});

	newGame(); put32(save() + 8, 0x0E739CE7 & ~1); put32(save() + 4, 0x21084210 & ~0x10); play(15); check("almost everything", {"stage", "untouched", "carnival-garibs"});
	newGame(); put32(save() + 8, 0x0E739CE7); play(15); check("all Garibs", {"stage", "untouched", "carnival-garibs", "all-garibs"});
	newGame(); put32(save() + 4, 0x21084210); play(15); check("all bonus levels", {"stage", "untouched", "all-bonus"});

	// The ball
	newGame(); uint32_t ball = addresses["ball"] + 3;
	enter(15); put8(ball, 1); frames(3); put8(ball, 3); frames(3); enter(16); put8(ball, 6); frames(3); check("two levels", {});
	put8(ball, 0); frames(3); put8(ball, 3); frames(3); put8(ball, 1); frames(3); put8(ball, 6); frames(3); check("four balls", {"shapes"});
	leave(stageDone); check("a crystal ball", {"stage", "untouched", "glass"});
	newGame(); put16(0x300004, 20); frames(1700); put16(0x300004, 2); frames(5); put16(0x300004, 20); frames(1700); check("fell off", {});
	frames(200); check("30 seconds", {"on-ball"});

	newGame(); uint32_t combo = addresses["combo"] + 2;
	put16(combo, 5); frames(5); check("five", {}); put16(combo, 7); frames(5); check("500 points", {"combo"});
	stat(lives, 19); frames(5); check("19 lives", {}); stat(lives, 20); frames(5); check("20 lives", {"lives"});
	stat(score, 499990); frames(5); check("not yet", {}); stat(score, 500490); frames(5); check("the score", {"score"});
	for (int i = 8; i < 11; i++) { stat(i, 300); frames(5); stat(i, 0); frames(5); }
	check("three potions", {}); stat(11, 300); frames(5); check("four", {"potions"});
	newGame(); menu(); stat(lives, 25); stat(score, 600000); enter(0); check("loading a save", {});

	// Best times
	newGame(); menu(); slot(6); put8(save() + 0x11, 2); enter(20); put8(state + 0x11, 23); put8(state + 0x54, 1); frames(9); check("time up", {});
	enter(20); leave(stageDone); check("a best time", {"time-trial"});
	for (int i = 0; i < 18; i++) put16(addresses["times"] + (i / 3 * 5 + i % 3) * 6, i == 17 ? 600 : 80);
	enter(20); leave(stageDone); check("17 best times", {}); put16(addresses["times"] + 27 * 6, 599); frames(5); check("all", {"all-times"});

	// Not playing
	newGame(); put32(addresses["demo"], 2); play(10); check("a demo", {});
	newGame(); put32(addresses["cheats"], 8); play(10, true); play(11, true); play(12, true); play(13, false, worldDone); check("a cheat", {});
	newGame(); put32(addresses["cheats"], 1); play(10); check("Easy shows where Garibs are", {"stage", "untouched"});
	return finish();
}
