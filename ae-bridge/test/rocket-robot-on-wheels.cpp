// Rocket: Robot on Wheels
#include "moments.h"

static uint32_t worlds;
static const int hub = 5, clowney = 14, jojoWorld = 44, jojoWorldEnd = 45, title = 2, story = 4;
static const int tickets = 0xB0, tokens = 0xAC, parts = 0x70, moves = 0x77, maxHealth = 4;
static const uint32_t rocket = 0x22C1F8, ridden = 0x24BEC0;

static void area(int number) { put32(addresses["area"], number); frames(5); }
static void has(int world, int letters) { put16(worlds + 0x10 * world + 0xC, letters); frames(5); }
static void health(int now) { put32(addresses["health"], now); frames(5); }

static void start(int where = hub)
{
	memset(ram, 0, sizeof(ram));
	put32(addresses["area"], where); put32(addresses["health"], 3); put32(addresses["health"] + maxHealth, 3);
	put32(addresses["player"], 0x80000000 | rocket);
	startRules();
}

static void ride(int id, int have = 1400)
{
	start(clowney); put32(worlds + tokens, have); frames(5); unlocked.clear();
	put32(rocket + 0x10, 0x80000000 | ridden); put32(ridden + 4, id); frames(5);
}

int main()
{
	read();
	worlds = addresses["worlds"];
	start(); frames(60); check("a new game", {});

	// Tickets
	put32(worlds + tickets, 1); frames(5); check("first ticket", {"first-ticket"});
	start(); put32(worlds + tickets, 41); frames(5); check("41 tickets", {"first-ticket"});
	put32(worlds + tickets, 42); frames(5); check("42 tickets", {"half-tickets"});
	put32(worlds + tickets, 83); frames(5); check("83 tickets", {}); put32(worlds + tickets, 84); frames(5); check("84 tickets", {"all-tickets"});
	const char* names[] = {"whoopie", "clowney", "paint", "mine", "arabian", "pyramid", "food"};
	const std::map<std::string, std::string> special[] = {{{"K", "jojo"}}, {{"C", "midway"}, {"E", "race"}, {"H", "coaster"}},
		{{"C", "lightning"}, {"E", "medallions"}, {"I", "finbot-rings"}}, {{"C", "gems"}, {"E", "behind-whoopie"}, {"F", "mine-carts"}},
		{{"D", "secret-tower"}, {"G", "roc"}, {"J", "secret-spots"}}, {{"B", "tiles"}, {"E", "rising-lava"}, {"K", "high-flyer"}},
		{{"A", "marshmallows"}, {"F", "troll"}, {"J", "eye"}}};
	for (int world = 0; world < 7; world++) {
		std::set<std::string> all;
		for (int letter = 0; letter < 12; letter++) {
			std::set<std::string> expected;
			auto found = special[world].find(std::string(1, 'A' + letter));
			if (found != special[world].end()) { expected.insert(found->second); all.insert(found->second); }
			start(); has(world, 1 << letter); check("one ticket", expected);
		}
		start(); has(world, 0xF7FF); unlocked.erase("first-ticket"); check("11 tickets and the last tokens", all);
		has(world, 0x0FFF); check(names[world], {std::string("all-") + names[world]});

		// Its machine, which Whoopie World doesn't have
		start(); put8(worlds + parts + world, 0x7E); frames(5); check("6 parts", {});
		put8(worlds + parts + world, 0x7F); frames(5);
		check("7 parts", world ? std::set<std::string> {std::string("parts-") + names[world]} : std::set<std::string> {});
	}

	// Moves, tokens and booster packs
	start(); put8(worlds + moves, 0x80); frames(5); check("first move", {"slam"});
	put8(worlds + moves, 0xC0); frames(5); check("second move", {"double-jump"});
	put8(worlds + moves, 0xE0); frames(5); check("third move", {"freeze"});
	put8(worlds + moves, 0xF0); frames(5); check("fourth move", {"grapple"});
	start(); put32(worlds + tokens, 699); frames(5); check("699 tokens", {}); put32(worlds + tokens, 700); frames(5); check("700 tokens", {"half-tokens"});
	put32(worlds + tokens, 1399); frames(5); check("1,399 tokens", {}); put32(worlds + tokens, 1400); frames(5); check("1,400 tokens", {"all-tokens"});
	start(); put32(addresses["health"] + maxHealth, 4); frames(5); check("a booster pack", {"booster"});
	put32(addresses["health"] + maxHealth, 11); frames(5); check("8 booster packs", {});
	put32(addresses["health"] + maxHealth, 12); frames(5); check("9 booster packs", {"all-boosters"});

	// Vehicles
	ride(-1811); check("DuneDog", {"ride-dunedog"});
	ride(-1811, 49); check("not enough tokens", {});
	ride(57); check("the other racer's car", {});
	ride(-2277); check("HoverSplat", {"ride-hoversplat"});
	ride(210); check("FinBot", {"ride-finbot"});
	ride(-2807); check("BeamLift", {"ride-beamlift"});
	ride(-4116); check("ShagFlyer", {"ride-shagflyer"});
	ride(-4653); check("GliderBike", {"ride-gliderbike"});
	ride(-3788); check("SpiderRider", {"ride-spiderrider"});

	// Jojo, who's caught in the middle of Whoopie World
	start(); area(jojoWorld); area(jojoWorldEnd); health(1); area(hub); frames(50); has(0, 1 << 10); check("Jojo", {"jojo", "in-one-piece"});
	start(); area(jojoWorld); area(jojoWorldEnd); health(0); health(3); area(hub); has(0, 1 << 10); check("ran out of energy", {"jojo"});
	start(); area(jojoWorld); health(0); health(3); area(hub); area(jojoWorld); area(jojoWorldEnd); area(hub); has(0, 1 << 10);
	check("better the second time", {"jojo", "in-one-piece"});
	start(); area(jojoWorld); area(hub); area(clowney); area(hub); has(0, 1 << 10); check("went somewhere else first", {"jojo"});
	start(); has(0, 1 << 10); unlocked.clear(); area(jojoWorld); area(jojoWorldEnd); area(hub); check("already had him", {});

	// Cheats, the title screen and the story don't count
	for (int where : {title, story, hub}) {
		start(where); if (where == hub) put16(0x0A63C6, 0x10);
		for (int i = 0; i < 0x78; i++) put8(worlds + i, 0xFF);
		put32(worlds + tickets, 84); put32(worlds + tokens, 1400); put32(addresses["health"] + maxHealth, 12); frames(20);
		check("doesn't count", {});
	}
	return finish();
}
