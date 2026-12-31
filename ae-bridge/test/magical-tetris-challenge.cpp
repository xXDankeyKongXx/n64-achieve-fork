// Magical Tetris Challenge
#include "moments.h"

static uint32_t game, p1, p2;
static const int cutscene = 1, battle = 2, after = 3, again = 7, ending = 9, choosing = 10, menus = 11, results = 17;
static const int magical = 0, updown = 1, endless = 2;
static const int practice = 3, normal = 0, expert = -3;

static void state(int main, int part = 0) { put8(game, main); put8(game + 1, part); frames(3); }
static void start() { memset(ram, 0, sizeof(ram)); put8(game, menus); startRules(); }

/** @param option The Difficulty option: 2 is Normal, and higher is harder */
static void choose(int character, int mode, int level = normal, bool endlessModes = false, bool two = false, int option = 2)
{
	state(menus);
	for (uint32_t p : {p1, p2}) {
		for (uint32_t i = 0; i < 0x120; i += 4) put32(p + i, 0);
		put8(p + 0x5A, mode); put8(p + 0x56, level); put8(p + 0x74, level + 7 - option);
	}
	put8(p1, 1); put8(p2, two); put8(p2 + 5, two ? 1 : 0x81);
	put8(game + 0x28, endlessModes); put8(game + 0x1B, character << 4); put8(game + 0x15, 1);
	state(choosing);
}
static void begin(int stage)
{
	put32(game + 0x44, 0); put8(game + 0x11, 0); put8(game + 0x12, 0); put8(game + 0x15, stage);
	for (uint32_t p : {p1, p2}) put32(p + 0x70, 0); // Counters, all clears and combos
	state(battle, 2); state(battle, 4);
}
static void time(int minutes, int seconds) { put8(game + 0x12, minutes); put8(game + 0x11, seconds); frames(2); }
static void over(bool won) { put32(game + 0x44, 0x80000000 | (won ? p1 : p2)); put8(game + 1, 5); frames(5); state(battle, 6); }
static void win(int stage, int minutes = 2) { begin(stage); time(minutes, 5); over(true); state(stage == 6 ? ending : after); }
static void story(int from = 1) { for (int i = from; i <= 6; i++) { win(i); if (i < 6) state(cutscene, 5); } }

int main()
{
	read();
	game = addresses["main"]; p1 = addresses["p1"]; p2 = addresses["p2"];

	// Stories
	const char* names[] = {"story-mickey", "story-minnie", "story-donald", "story-goofy"};
	for (int i = 0; i < 4; i++) {
		start(); choose(i, magical); win(1); check("the first battle", {"first"});
		win(2); win(3); check("two more", {}); win(4); check("the weasel", {"weasel"}); win(5); check("the wolf", {"wolf"});
		win(6); check("the end", {"pete", names[i], "one-take"});
	}
	start(); choose(0, magical, expert); win(1); check("on Expert", {"first", "expert"});
	story(2); check("all of it", {"weasel", "wolf", "pete", "story-mickey", "expert-story", "one-take"});
	start(); choose(0, magical, expert, false, false, 1); story(); check("Expert made easier", {"first", "weasel", "wolf", "pete", "story-mickey", "one-take"});
	start(); choose(0, magical, practice); story(); check("Practice", {});
	start(); choose(2, updown); win(1); check("Updown", {"first", "updown"});
	story(2); check("the Updown story", {"weasel", "wolf", "pete", "updown-story", "one-take"});
	start(); choose(2, updown, expert); story(); check("the Updown story on Expert", {"first", "updown", "expert", "weasel", "wolf", "pete", "updown-story", "one-take"});

	// Losing
	start(); choose(3, magical); win(1); begin(2); over(false); state(again); check("lost", {"first"});
	story(2); check("with a Continue", {"weasel", "wolf", "pete", "story-goofy"});
	choose(3, magical); story(); check("without", {"one-take"});
	start(); choose(3, magical); begin(1); over(false); state(again); state(menus); check("gave up", {});

	// Time
	start(); choose(0, magical); begin(1); time(0, 59); over(true); check("59 seconds", {"first", "fast"});
	start(); choose(0, magical); begin(1); time(1, 0); over(true); check("a minute", {"first"});
	start(); choose(0, magical); begin(1); time(0, 20); over(false); check("lost quickly", {});

	// Lines
	start(); choose(0, magical); begin(1); put16(p1 + 0x96, 1); put16(p1 + 0x98, 1); put16(p1 + 0x9A, 1); frames(3); check("up to three lines", {});
	put16(p1 + 0x9C, 1); frames(3); check("four", {"tetris"});
	put16(p1 + 0x9E, 1); frames(3); check("five", {"pentris"});
	time(2, 5); over(true); begin(2); check("the next battle", {"first"}); put16(p1 + 0x9E, 2); frames(3); check("five again", {"pentris-2"});
	start(); choose(0, magical); begin(1); put8(p1 + 0x71, 1); frames(3); check("nothing left", {"all-clear"});
	start(); choose(0, magical); begin(1); for (int i = 1; i < 5; i++) { put8(p1 + 0x70, i); frames(2); } check("4 counters", {});
	put8(p1 + 0x70, 5); frames(2); check("5 counters", {"counter"});
	start(); choose(0, magical); begin(1); for (int i = 1; i < 4; i++) { put8(p1 + 0x72, i); frames(2); } check("3 pieces", {});
	put8(p1 + 0x72, 4); frames(2); check("4 pieces", {"combo-4"}); put8(p1 + 0x72, 0); frames(2);
	for (int i = 1; i < 7; i++) { put8(p1 + 0x72, i); frames(2); } check("6 pieces", {}); put8(p1 + 0x72, 7); frames(2); check("7 pieces", {"combo-7"});
	start(); choose(0, magical); begin(1); put16(p2 + 0x9C, 1); put16(p2 + 0x9E, 1); put8(p2 + 0x71, 1); put8(p2 + 0x70, 9); put8(p2 + 0x72, 9); put32(p2 + 0x104, 2000000); frames(3); check("the opponent", {});

	// Score
	start(); choose(0, magical); begin(1); put32(p1 + 0x104, 999999); frames(3); check("not a million", {}); put32(p1 + 0x104, 1080000); frames(3); check("a million", {"million"});

	// Endless Tetris
	start(); choose(1, endless, normal, true); begin(4); put32(p1 + 0xA4, 99); put32(p1 + 0x104, 99999); put16(p1 + 0x9C, 1); frames(3); check("99 lines", {"tetris"});
	put32(p1 + 0xA4, 103); frames(3); check("100 lines", {"lines-100"}); put32(p1 + 0xA4, 200); frames(3); check("200 lines", {"lines-200"});
	put32(p1 + 0x104, 100500); frames(3); check("100,000 points", {"score-100"}); put32(p1 + 0x104, 250000); frames(3); check("250,000", {"score-250"});
	for (int i = 2; i < 10; i++) { put16(p1 + 0x9C, i); frames(2); } check("9 times 4 lines", {}); put16(p1 + 0x9C, 10); frames(2); check("10 times", {"tetrises"});
	put32(p1 + 0x104, 1200000); frames(3); over(false); state(results); check("the end of Endless Tetris", {});
	start(); choose(1, magical); begin(1); put32(p1 + 0xA4, 250); put32(p1 + 0x104, 300000); put16(p1 + 0x9C, 12); frames(3); check("the same in a story", {"tetris"});

	// Endless Magical Tetris
	start(); choose(1, magical, normal, true);
	for (int i = 1; i <= 20; i++) {
		win(4); put32(p1 + 0xA0, i); frames(3);
		if (i == 5) check("5 opponents", {"gauntlet-5"}); else if (i == 10) check("10 opponents", {"gauntlet-10"});
		else if (i != 20) check("not enough opponents", {});
	}
	check("20 opponents", {"gauntlet-20"});

	// Other people
	start(); choose(0, magical, normal, false, true); begin(1); check("two players", {}); over(false); check("one of them won", {"friends"});
	start(); choose(0, magical, normal, false, true); begin(1); time(0, 30); over(true); check("the other one won", {"friends"});
	start(); choose(0, magical); put8(p1 + 5, 0x80); put8(p1, 0); begin(1); put16(p1 + 0x9C, 1); put8(p1 + 0x71, 1); frames(3); over(true); check("a demo", {});
	return finish();
}
