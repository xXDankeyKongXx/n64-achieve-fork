// Beetle Adventure Racing!
#include "moments.h"

static uint32_t game, race, save;
static const uint32_t car = 0x80300000, module = 0x80200000;
static const int racing = 5, battle = 6, winnersStage = 7, menus = 14;
static const int single = 1, championship = 2, twoPlayers = 3;
static const int coventry = 5, woods = 6, mayhem = 7, sunset = 8, inferno = 9, metro = 10, stunts = 11;
static int points;

static uint32_t bits(float value) { uint32_t result; memcpy(&result, &value, 4); return result; }
static void bonus(int value) { put32((car & 0x7FFFFF) + 0x68, value); frames(3); }
static void continues(int value) { put32(race + 0x154, value); frames(3); }
static void best(int track, float seconds) { put32(save + track * 100 + 80, bits(seconds)); frames(3); }
static void menu() { put32(game + 0xA4, menus); frames(5); }

static void start()
{
	memset(ram, 0, sizeof(ram));
	put32(game + 0xA4, menus); put32(game + 0x24, 1); put32(game + 0x28, 7);
	const uint32_t times[] = {0x43C2547B, 0x43C44666, 0x44067148, 0x43F2CA3D, 0x43DFFD71, 0x439723D7}; // The game's own
	for (int i = 0; i < 6; i++) put32(save + i * 100 + 80, times[i]);
	put32(save + 0x258, 2); put32(save + 0x25C, 3); put32(save + 0x260, 1); put32(save + 0x264, 3);
	points = 0;
	startRules();
}
static void enter(int mode, int circuit, int track, int number = 0, bool manual = false)
{
	put32(race + 0x164, mode); put32(game + 0x180, circuit); put32(game + 0x44, track); put8(game + 0x13C, manual ? 0 : 1);
	put16(race + 0x9E, number); put16(race + 0xB0, points); put16(game + 0x88, 1); frames(2);
	put32(game + 0xA4, racing); frames(3);
	put32(addresses["player"], module); put32((module & 0x7FFFFF) + 0x6B58, car); put32((car & 0x7FFFFF) + 0x68, 0);
	put16(game + 0x88, 3); frames(3); put16(game + 0x88, 0); frames(10);
}
static void finishRace(int position, int bonusPoints = 0)
{
	put32(race + 0x15C, bonusPoints);
	for (int i = 0; i < 8; i++) put32(race + 0xF0 + i * 4, bits(i == 0 ? 200.0f : i < position ? 190.0f + i : 210.0f + i));
	put16(race + 0x186, 1); frames(5);
	const int worth[] = {0, 10, 8, 6, 5, 4, 3, 2, 1};
	put16(race + 0xC0, worth[position]); frames(5); put16(race + 0x186, 0); frames(5);
	points += worth[position];
}
static void won() { put32(game + 0xA4, winnersStage); put32(game + 0x44, 33); frames(5); }
static void circuit(int number, int races, int lost = -1, bool useContinue = false)
{
	points = 0;
	for (int i = 0; i < races; i++) {
		enter(championship, number, stunts, i);
		if (useContinue && i == 1) { continues(1); continues(0); }
		finishRace(i == lost ? 2 : 1);
	}
	won();
}

int main()
{
	read();
	game = addresses["game"]; race = addresses["race"]; save = addresses["save"];

	const int tracks[] = {coventry, mayhem, inferno, sunset, metro, woods};
	const char* names[] = {"coventry", "mayhem", "inferno", "sunset", "metro", "woods"};
	for (int i = 0; i < 6; i++) {
		std::string win = std::string("win-") + names[i], crates = std::string("crates-") + names[i];
		start(); enter(single, 0, tracks[i]); check("the start", {}); finishRace(2); check("second", {});
		enter(single, 0, tracks[i]); finishRace(1); check("a single race", {win});
		start(); enter(championship, 0, tracks[i]); finishRace(3, 99); check("99 points", {});
		menu(); enter(championship, 0, tracks[i]); finishRace(4, 100); check("all points", {crates});
		start(); enter(championship, 0, tracks[i]); finishRace(1, 100); check("everything", {win, crates, "perfect"});
	}

	start(); enter(championship, 0, coventry); finishRace(8, 100); enter(championship, 0, mayhem, 1); check("points left from the last race", {"crates-coventry"});
	finishRace(1, 20); check("not all of them", {"win-mayhem"});
	start(); enter(championship, 0, coventry); frames(50); menu(); check("ran out of time", {});
	start(); enter(twoPlayers, 0, coventry); put32(game + 0x24, 2); frames(3); finishRace(1); check("two players", {});
	start(); put32(game + 0x28, 0); enter(single, 0, coventry); finishRace(1); check("a time trial", {});
	start(); put32(game + 0x28, 1); enter(single, 0, coventry); put32(race + 0xF8, 0); finishRace(1); check("a Duel", {"duel"});
	start(); put32(game + 0x28, 1); enter(single, 0, coventry); finishRace(2); check("lost a Duel", {});

	start(); enter(championship, 0, coventry); check("no crates", {}); bonus(5); check("a crate", {"crate"});
	start(); enter(single, 0, coventry); bonus(5); check("a crate in a single race", {});
	start(); enter(single, 2, coventry); finishRace(1); check("on Hard", {"win-coventry", "hard"});
	start(); enter(single, 1, coventry); finishRace(1); check("on Medium", {"win-coventry"});
	start(); enter(championship, 2, coventry); finishRace(1); check("the Professional circuit isn't Hard", {"win-coventry"});
	start(); enter(single, 0, coventry, 0, true); finishRace(2); check("manual, second", {});
	enter(single, 0, coventry, 0, true); finishRace(1); check("manual", {"win-coventry", "manual"});

	// Circuits
	start(); circuit(0, 3); check("Novice", {"novice", "sweep"});
	start(); circuit(1, 4); check("Advanced", {"advanced", "sweep"});
	start(); circuit(2, 5); check("Professional", {"pro", "sweep", "no-continues"});
	start(); circuit(3, 6); check("Bonus", {"bonus", "sweep"});
	start(); circuit(0, 3, 1); check("lost one", {"novice"});
	start(); circuit(3, 6, 2); check("lost one of six", {"bonus"});
	start(); circuit(2, 5, 3); check("no continues", {"pro", "no-continues"});
	start(); circuit(2, 5, 3, true); check("used a continue", {"pro", "continue"});
	menu(); circuit(2, 5, 0); check("again without", {"no-continues"});
	start(); enter(championship, 2, coventry, 3); finishRace(2); won(); check("didn't see the start", {"pro"});
	start(); circuit(1, 1, 0); menu(); points = 0; enter(championship, 2, mayhem, 1); finishRace(2); won(); check("a start of another circuit", {"advanced", "pro"});
	start(); enter(championship, 0, coventry, 2); finishRace(1); menu(); check("not first overall", {"win-coventry"});

	start(); enter(championship, 0, coventry); continues(1); check("a continue", {"continue"});
	start(); continues(1); check("a continue in the menus", {});

	// Records
	start(); enter(single, 0, coventry); best(0, 388.7f); check("slower", {}); best(3, 485.0f); check("a record", {"record"});
	start(); best(0, 300); check("loading them", {}); enter(single, 0, coventry); check("after loading them", {});
	for (int i = 1; i < 5; i++) best(i, 299);
	check("five records", {"record"});
	best(5, 302.2f); check("all six", {"all-records"});

	start(); enter(championship, 0, coventry); put32(save + 0x264, 8); frames(3); check("eight arenas", {}); put32(save + 0x264, 9); frames(3); check("nine arenas", {"arenas"});
	start(); put32(save + 0x264, 9); frames(3); enter(single, 0, coventry); check("already had them", {});
	start(); put32(game + 0xA4, battle); put32(race + 0x164, 4); frames(5); finishRace(1); check("a battle", {});
	return finish();
}
