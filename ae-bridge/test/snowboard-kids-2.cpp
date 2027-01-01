// Snowboard Kids 2
#include "moments.h"

static const uint32_t save = 0x1A0000, session = 0x1B0000, race = 0x1C0000, riders = 0x1D0000;
static const uint32_t level = 7, mode = 4, expert = 0x24, wins = 0x1A; // In the session
static const uint32_t racing = 0x8003F368, painting = 0x8001A478, elsewhere = 0x8001716C; // Screens
static const uint32_t kind = 0x7A, time_ = 0x50, racers = 0x5E; // Of the race
static const uint32_t gold = 0xB6C, state = 0xB84, points = 0xBAC, grabs = 0xBAE, spins = 0xBB6, who = 0xBB9, board = 0xBBB,
		place = 0xBC4, lap = 0xBC5, shot = 0xBD2, item = 0xBD4; // Of the player's rider
static const uint32_t boards = 0x30, onSale = 0x42, levels = 0x10; // In the save

static int get32(uint32_t at) { return ram[at ^ 3] << 24 | ram[(at + 1) ^ 3] << 16 | ram[(at + 2) ^ 3] << 8 | ram[(at + 3) ^ 3]; }
static void result(int value) { put8(addresses["result"] ^ 3, value); frames(3); }
static void screen(uint32_t what) { put32(addresses["screen"], what); frames(3); }
static void rider(uint32_t what, int value) { put8(riders + what, value); frames(3); }
static void riderState(uint32_t value) { put32(riders + state, value); frames(3); }
static void wallet(int value) { put32(session, value); frames(3); }

static void start()
{
	memset(ram, 0, sizeof(ram));
	put32(addresses["save"], 0x80000000 | save); put32(addresses["session"], 0x80000000 | session);
	put32(addresses["race"], 0x80000000 | race); put32(race + 0x10, 0x80000000 | riders);
	put32(addresses["screen"], elsewhere); put32(addresses["shop"], elsewhere);
	put8(save + levels, 5); put8(save + boards, 1); put8(save + boards + 3, 2); put8(save + boards + 6, 3);
	put8(race + kind, 0); put8(race + racers, 4); put8(addresses["result"] ^ 3, 2);
	startRules(); frames(3);
}

/** As the game does it: the result of the one before stays until then */
static void begin(int course, int type = 0)
{
	put8(session + level, course); put8(race + kind, type);
	for (uint32_t i = 0xB00; i < 0xBE8; i++) put8(riders + i, 0);
	put32(race + time_, 0); screen(racing); result(2);
	for (int i = 1; i <= 80; i++) { put32(race + time_, i); frames(1); }
}
static void end(int value) { rider(lap, 2); rider(place, value == 3 ? 0 : 1); riderState(0x80000); screen(0x80040304); result(value); screen(elsewhere); }

static std::set<std::string> with(std::set<std::string> some, std::set<std::string> more) { some.insert(more.begin(), more.end()); return some; }
static const std::set<std::string> careful = {"no-falls", "no-items"};

static void jump(int worth, int which, int turns, bool crash = false)
{
	riderState(1);
	put16(riders + points, worth); put16(riders + grabs, which); rider(spins, turns);
	if (crash) { riderState(0x1000); riderState(0); return; }
	put32(riders + gold, get32(riders + gold) + worth);
	riderState(0);
}

static void battle(int id, int& won)
{
	begin(0, 8); rider(who, id); rider(place, 0); riderState(0x80000); put8(session + wins, ++won); frames(3); screen(elsewhere);
}

static void buy(int id, int price)
{
	put8(save + boards + id, id < 9 ? id / 3 + 1 : id + 7);
	wallet(get32(session) - price);
}

int main()
{
	read();
	start(); frames(60); check("a new game", {});

	// Courses
	const std::pair<int, const char*> courses[] = {{0, "sunny-mountain"}, {1, "turtle-island"}, {2, "jingle-town"}, {4, "wendys-house"},
			{5, "lindas-castle"}, {6, "crazy-jungle"}, {8, "starlight-highway"}, {9, "haunted-house"}, {10, "ice-land"}};
	for (auto course : courses) {
		start(); begin(course.first); check("riding", {});
		end(4); check("lost a race", {});
		begin(course.first); end(3); check(course.second, with(careful, {course.second}));
	}
	start(); begin(0); result(1); check("gave up", {});
	start(); put8(session + mode, 2); begin(0, 10); end(3); check("the game shows itself", {});
	start(); for (int i = 0; i < 16; i++) put8(save + levels + i, 1);
	frames(3); begin(0); end(3); check("everything unlocked by a code", {});
	start(); put16(addresses["cheat"] ^ 2, 1); frames(3); begin(0); end(3); check("with the makers' menu", {});

	// Bosses
	start(); begin(3, 2); end(3); check("the snowman", {"snowman-boss"});
	start(); begin(7, 1); end(3); check("the dinosaur", {"dinosaur-boss"});
	start(); begin(11, 3); end(3); check("the robot", {"robot-boss"});
	start(); put8(session + expert, 1); begin(11, 3); end(3); check("the robot on expert", {"robot-boss", "expert-boss"});

	// Skill games have their race somewhere else
	const int best[] = {9, 7, 8};
	const char* games[][2] = {{"speed-cross", "speed-best"}, {"shoot-cross", "shoot-best"}, {"trick-game", "trick-best"}};
	for (int i = 0; i < 3; i++) {
		for (int value : {6, 5, best[i]}) {
			start(); put8(session + level, 12 + i); result(2); result(value);
			check(games[i][0], value == 6 ? std::set<std::string>() : value == 5 ? std::set<std::string>{games[i][0]}
					: std::set<std::string>{games[i][0], games[i][1]});
		}
	}

	// Expert
	start(); put8(session + expert, 1); begin(0); end(3); check("expert", with(careful, {"sunny-mountain", "expert-win"}));
	start(); for (int i = 0; i < 8; i++) put8(save + onSale + i, i + 9);
	frames(3); check("eight on sale", {});
	put8(save + onSale + 8, 17); frames(3); check("nine on sale", {"special-stock"});

	// How a race is won
	start(); begin(0); riderState(0x1000); riderState(0); end(3); check("fell", {"no-items", "sunny-mountain"});
	start(); begin(0); rider(shot, 3); rider(shot, 0); end(3); check("had something to throw", {"no-falls", "sunny-mountain"});
	start(); begin(0); rider(item, 5); rider(item, 0); end(3); check("had a rocket", {"no-falls", "sunny-mountain"});
	start(); begin(0); rider(item, 5); end(3); begin(1); end(3);
	check("then did without", {"no-falls", "no-items", "sunny-mountain", "turtle-island"});
	start(); begin(0); rider(place, 3); rider(lap, 1); rider(place, 2); end(3); check("fourth too early", with(careful, {"sunny-mountain"}));
	start(); begin(0); rider(lap, 2); rider(place, 3); end(3); check("fourth on the last lap", with(careful, {"sunny-mountain", "comeback"}));
	start(); begin(0); rider(lap, 2); rider(place, 3); end(4); begin(0); end(3); check("fourth in the race before", with(careful, {"sunny-mountain"}));
	start(); begin(0); rider(board, 13); end(3); check("poverty board", with(careful, {"sunny-mountain", "poverty"}));
	start(); begin(0); put32(riders + gold, 2999); end(3); check("almost 3000", with(careful, {"sunny-mountain"}));
	start(); begin(0); put32(riders + gold, 3000); end(3); check("3000", with(careful, {"sunny-mountain", "gold-rush"}));
	start();
	for (int kid = 0; kid < 6; kid++) {
		begin(0); rider(who, kid); end(3);
		check("kids", kid == 0 ? with(careful, {"sunny-mountain"}) : kid == 5 ? std::set<std::string>{"win-kids"} : std::set<std::string>());
	}

	// Tricks
	start(); begin(0); jump(499, 7, 0); check("499", {});
	jump(500, 7, 0, true); put32(riders + gold, 700); frames(3); check("crashed, then got gold", {});
	jump(500, 7, 0); check("500", {"trick-500"});
	jump(130, 0, 0x0F); check("not all spins yet", {});
	jump(150, 0, 0x1F); check("all spins", {"trick-spins"});
	jump(300, 0x70, 0); check("seven kinds", {});
	jump(100, 0x88, 0); check("all kinds in a race", {"trick-eight"});
	start(); begin(0); jump(400, 0x0F, 0); begin(0); jump(400, 0xF0, 0); check("in two races", {});
	start(); begin(0); jump(3000, 0x1FF, 0); check("all in a jump", {"trick-500", "trick-eight", "trick-3000"});
	start(); begin(15, 9); jump(3000, 0x1FF, 0); check("tricks while training", {});

	// Shops
	start(); wallet(99999); check("99999", {});
	wallet(100000); check("100000", {"gold-100k"});
	wallet(400000); check("400000", {"gold-400k"});
	buy(1, 50000); check("a board", {"first-board"});
	buy(2, 100000); check("a better board", {"big-board"});
	wallet(900000);
	for (int i : {4, 5, 7}) buy(i, 1000);
	check("eight boards", {});
	buy(8, 1000); check("nine boards", {"nine-boards"});
	buy(13, 100); check("a special one", {"special-board"});
	for (int i : {9, 10, 11, 12, 14, 15, 16}) buy(i, 1000);
	check("all but one", {});
	buy(17, 1000); check("all boards", {"all-boards"});

	start(); wallet(90000); put32(addresses["shop"], painting); frames(3);
	wallet(89900); check("the same paint", {});
	put8(save + boards, 5); frames(2); check("not paid yet", {});
	wallet(89800); check("new paint", {"paint-job"});
	start(); wallet(90000); put8(save + boards, 5); frames(3); wallet(40000); check("another file", {});
	start(); wallet(90000); put8(save + boards, 5); wallet(0); check("quit", {});

	// Battles and training
	int won = 0;
	start(); put8(session + mode, 1); battle(0, won); check("first battle", {"battle"});
	battle(6, won); check("as Damien", {"win-damien"});
	battle(7, won); check("as Mr. Penguin for the third one", {"win-penguin", "battle-three"});
	battle(8, won); check("as Mr. Dog", {"win-dog"});
	start(); put8(session + mode, 1); won = 0; put8(race + racers, 2); battle(6, won); check("a battle of two", {});
	start(); begin(15, 9); check("training", {});
	end(4); check("trained", {"training"});
	start(); begin(15, 9); end(3); check("trained and won", {"training"});
	return finish();
}
