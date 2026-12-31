// Mario Kart 64
#include "moments.h"

static uint32_t me, hud, records, menu;
static const int grandPrix = 0, timeTrials = 1, versus = 2, racing = 3, finished = 5;
static const int mario = 0, luigi = 1, toad = 3, peach = 6;
static const int marioRaceway = 0, bowsersCastle = 2, banshee = 3, royal = 7, luigiRaceway = 8, turnpike = 10, sherbet = 12;

static void setRace(int state) { put16(addresses["race"] + 2, state); }
static void setRank(int rank) { put16(me + 4, rank); }
static void setLap(int lap) { put16(me + 8, lap); }
static void item(int number) { put16(me + 0x10, number); }
static void effect(uint32_t bits) { put32(me + 0xBC, bits); }
static void standings(int first, int second = 1, int third = 2) { put8(addresses["order"], first); put8(addresses["order"] + 1, second); put8(addresses["order"] + 2, third); }

/** Lakitu is about to start the race */
static void line(int course, int racer, int speed, int mode = grandPrix, int demo = 0)
{
	put32(addresses["state"], 4); put32(addresses["mode"], mode); put32(addresses["class"], speed); put32(addresses["demo"], demo << 16);
	put16(addresses["course"] - 2, course); put8(addresses["chosen"], racer); put16(addresses["replay"] - 2, 0);
	put32(hud + 8, 0); put8(hud + 0x70, 0); put32(me + 0x14, 0);
	setRace(0); frames(2); setLap(-1); setRank(7); item(0); effect(0); put16(me + 0xCA, 0);
	setRace(2); frames(3); setRace(racing); frames(3);
}
static void start(int course, int racer, int speed, int mode = grandPrix, int demo = 0)
{
	memset(ram, 0, sizeof(ram));
	for (int i = 0; i < 16; i++) { put8(records + i * 0x18, 0xC0); put8(records + i * 0x18 + 1, 0x27); put8(records + i * 0x18 + 2, 9); }
	put16(addresses["ghost"] + 2, 1); standings(4);
	startRules(); line(course, racer, speed, mode, demo);
}
static void lap(int number, int rank) { setRank(rank); frames(2); setLap(number); frames(3); }
static void end(int rank, uint32_t time = 20000)
{
	setRank(rank); frames(2); setLap(3); frames(1);
	put32(hud + 8, time); put8(hud + 0x70, 1); setRace(finished); frames(5);
}
static void win() { lap(0, 0); lap(1, 0); lap(2, 0); end(0); }
static void ceremony(int first, int cup = 0, int points = 30, int second = 1, int third = 2)
{
	put8(menu + 1, cup); put8(menu + 3, 3); standings(first, second, third); put8(addresses["points"] + first, points);
	frames(3); put32(addresses["state"], 255); frames(3); put32(addresses["state"], 5); frames(3);
}

int main()
{
	read();
	me = addresses["players"]; hud = addresses["hud"]; records = addresses["records"]; menu = addresses["menu"];

	// Races
	start(marioRaceway, luigi, 0); lap(0, 3); lap(1, 2); lap(2, 1); end(1); check("second is no win", {});
	start(marioRaceway, luigi, 0); lap(0, 3); lap(1, 2); lap(2, 0); check("not yet", {}); end(0); check("a win", {"first-win"});
	start(marioRaceway, luigi, 0, grandPrix, 1); win(); check("the demo", {});
	start(marioRaceway, luigi, 2, versus); win(); check("versus", {});
	start(marioRaceway, mario, 0); win(); check("at home but slow", {"first-win"});
	start(marioRaceway, mario, 1); win(); check("at home", {"first-win", "home-mario", "wire-to-wire"});
	const int homes[][2] = {{0, 0}, {1, 8}, {6, 7}, {3, 10}, {2, 4}, {4, 18}, {5, 14}, {7, 2}};
	const char* names[] = {"mario", "luigi", "peach", "toad", "yoshi", "dk", "wario", "bowser"};
	for (int i = 0; i < 8; i++) {
		start(homes[i][1], homes[i][0], 1); win(); check(names[i], {"first-win", std::string("home-") + names[i], "wire-to-wire"});
		start(homes[i][1], homes[(i + 1) % 8][0], 1); win(); check("someone else's home", {"first-win", "wire-to-wire"});
	}

	// Ways to win
	start(9, luigi, 1); lap(0, 0); lap(1, 0); lap(2, 1); end(0); check("lost the lead at a line", {"first-win"});
	start(9, luigi, 1); lap(0, 5); lap(1, 7); lap(2, 3); end(0); check("from the back", {"first-win", "comeback"});
	start(9, luigi, 0); lap(0, 5); lap(1, 7); lap(2, 3); end(0); check("from the back, slow", {"first-win"});
	start(9, luigi, 1); lap(0, 5); lap(1, 7); line(9, luigi, 1); lap(0, 5); lap(1, 2); lap(2, 3); end(0); check("tried again", {"first-win"});
	start(9, luigi, 2); lap(0, 5); lap(1, 2); lap(2, 3); end(0); check("no items, no knocks", {"first-win", "no-items", "untouched"});
	start(9, luigi, 2); lap(0, 5); item(1); frames(3); item(0); frames(3); lap(1, 2); lap(2, 3); end(0); check("held a banana", {"first-win", "untouched"});
	line(9, luigi, 2); lap(0, 5); lap(1, 2); lap(2, 3); end(0); check("the next race counts", {"no-items"});
	for (uint32_t hit : {0x40u, 0x80u, 0x400u, 0x4000u, 0x10000u, 0x20000u, 0x1000000u, 0x2000000u, 0x4000000u}) {
		start(9, luigi, 2); lap(0, 5); lap(1, 2); effect(hit); frames(3); effect(0); lap(2, 3); end(0); check("knocked", {"first-win", "no-items"});
	}
	start(9, luigi, 2); lap(0, 5); lap(1, 2); put16(me + 0xCA, 0x0109); frames(3); put16(me + 0xCA, 0); lap(2, 3); end(0); check("fished out", {"first-win", "no-items"});
	start(9, luigi, 0); lap(0, 5); lap(1, 2); lap(2, 3); effect(0x200); end(0); check("a star at the end", {"first-win", "star-finish"});
	start(9, luigi, 0); lap(0, 5); lap(1, 2); effect(0x200); frames(5); effect(0); lap(2, 3); end(0); check("a star before that", {"first-win"});
	start(9, luigi, 0); lap(0, 4); item(8); frames(3); item(0); frames(3); lap(1, 2); lap(2, 3); end(0); check("a thunderbolt from 5th", {"first-win", "thunder"});
	start(9, luigi, 0); lap(0, 3); item(8); frames(3); item(0); frames(3); lap(1, 2); lap(2, 3); end(0); check("a thunderbolt from 4th", {"first-win"});
	start(turnpike, luigi, 2); lap(0, 5); lap(1, 2); item(1); lap(2, 3); end(0); check("no crash", {"first-win", "untouched", "turnpike"});
	start(turnpike, luigi, 2); lap(0, 5); lap(1, 2); item(1); effect(0x1000000); frames(2); effect(0); lap(2, 3); end(0); check("crash", {"first-win"});
	start(bowsersCastle, luigi, 2); lap(0, 5); lap(1, 2); item(1); effect(0x80); frames(2); effect(0); lap(2, 3); end(0); check("not squashed", {"first-win", "thwomps"});
	start(bowsersCastle, luigi, 2); lap(0, 5); lap(1, 2); item(1); effect(0x4000000); frames(2); effect(0); lap(2, 3); end(0); check("squashed", {"first-win"});
	start(sherbet, luigi, 0); lap(0, 5); put16(me + 0xCA, 0x019B); frames(3); put16(me + 0xCA, 0); lap(1, 2); lap(2, 3); end(0); check("frozen", {"first-win", "ice"});

	// On the road
	start(9, luigi, 0); put32(hud + 8, 10); effect(0x2000); frames(3); check("a rocket start", {"rocket-start"});
	start(9, luigi, 0); lap(0, 5); put32(hud + 8, 900); effect(0x2000); frames(3); check("a mushroom", {});
	start(9, luigi, 0, timeTrials); effect(0x2000); frames(3); check("mushrooms are given in time trials", {});
	start(9, luigi, 0); lap(0, 5);
	for (int i = 0; i < 9; i++) { effect(0x100); frames(20); effect(0); frames(20); }
	check("9 mini-turbos", {}); effect(0x100); frames(3); check("10 mini-turbos", {"mini-turbos"});
	start(9, luigi, 0); lap(0, 5);
	for (int i = 0; i < 9; i++) { effect(0x100); frames(20); effect(0); frames(20); }
	line(9, luigi, 0); effect(0x100); frames(3); check("not in one race", {});
	start(banshee, luigi, 0); lap(0, 5); effect(0x80000000); frames(3); check("a Boo", {"boo"});
	start(9, luigi, 0); lap(0, 5); effect(0x80000000); frames(3); check("a Boo elsewhere", {});
	start(royal, luigi, 0); lap(0, 5); put32(me + 0x14, 0xC5178000); frames(3); check("on the road at -2424", {});
	put32(me + 0x14, 0xC5480000); frames(3); check("at the castle at -3200", {"castle"});
	start(9, luigi, 0); lap(0, 5); put32(me + 0x14, 0xC5480000); frames(3); check("not there", {});

	// Cups
	start(9, luigi, 0); ceremony(3, 0, 30, 4, 5); check("fourth", {});
	start(9, luigi, 0); ceremony(3, 0, 30, 4, luigi); check("third", {"podium"});
	const char* cups[] = {"mushroom-cup", "flower-cup", "star-cup", "special-cup"};
	for (int i = 0; i < 4; i++) { start(9, luigi, 0); ceremony(luigi, i, 30, 4); check(cups[i], {"podium", cups[i]}); }
	const char* classes[] = {"all-50", "all-100", "all-150", "all-extra"};
	for (int i = 0; i < 4; i++) {
		start(9, luigi, i); put8(records + 0x180 + i, 0xFF); ceremony(luigi, 0, 30); check(classes[i], {"podium", "mushroom-cup", classes[i]});
		start(9, luigi, i); put8(records + 0x180 + i, 0xFE); ceremony(luigi, 0, 30); check("one is silver", {"podium", "mushroom-cup"});
	}
	start(9, luigi, 1); ceremony(luigi, 0, 36); check("36 points", {"podium", "mushroom-cup", "perfect-cup"});
	start(9, luigi, 0); ceremony(luigi, 0, 36); check("36 points, slow", {"podium", "mushroom-cup"});
	start(9, luigi, 1); ceremony(3, 0, 36, luigi); check("someone else's 36 points", {"podium"});
	start(9, luigi, 0); put8(menu + 3, 3); standings(4); line(9, luigi, 0); ceremony(luigi); check("took the lead at last", {"podium", "mushroom-cup", "last-race"});
	start(9, luigi, 0); standings(luigi); put8(menu + 3, 3); line(9, luigi, 0); ceremony(luigi); check("led already", {"podium", "mushroom-cup"});
	start(9, luigi, 0, timeTrials); ceremony(luigi); check("no cup", {});

	// Time trials
	const int tracks[][2] = {{8, 11200}, {0, 9000}, {7, 16000}};
	const char* places[] = {"luigi", "mario", "royal"};
	for (int i = 0; i < 3; i++) {
		std::string time = std::string("time-") + places[i], ghost = std::string("ghost-") + places[i];
		start(tracks[i][0], toad, 1, timeTrials); end(0, tracks[i][1] + 1); check("too slow", {});
		start(tracks[i][0], toad, 1, timeTrials); end(0, tracks[i][1]); check("fast enough", {time});
		start(tracks[i][0], toad, 1, timeTrials); put16(addresses["ghost"] + 2, 0); put16(me + 0xDD8 * 2 + 8, 2); end(0, 8000); check("before the ghost", {time, ghost});
		start(tracks[i][0], toad, 1, timeTrials); put16(addresses["ghost"] + 2, 0); put16(me + 0xDD8 * 2 + 8, 3); end(0, 8000); check("after the ghost", {time});
		start(tracks[i][0], toad, 1, timeTrials); put16(addresses["replay"] - 2, 1); end(0, 8000); check("a replay", {});
	}
	start(9, toad, 1, timeTrials);
	for (int i = 0; i < 15; i++) put8(records + i * 0x18, 0x11);
	end(0); check("15 records", {});
	put8(records + 15 * 0x18 + 2, 0x30); frames(3); check("16 records", {"all-times"});
	return finish();
}
