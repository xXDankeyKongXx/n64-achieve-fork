// Super Mario 64
#include "moments.h"

static uint32_t mario;
static const uint32_t idle = 0x0C400201, shot = 0x00880898, flying = 0x10880899, onHoot = 0x000004A8, onShell = 0x20810446,
	metalWalk = 0x000044F2, metalStand = 0x080042F0, asleep = 0x0C000203, dance = 0x1302, waterDance = 0x1303, fallDance = 0x1904,
	keepGoingDance = 0x1307, grandStar = 0x1909;
static const int bob = 0, wf = 1, jrb = 2, ccm = 3, lll = 6, thi = 12, ttc = 13, slide = 18, courses = 24;
static const int castleLevel = 6, bobLevel = 9, tickTockLevel = 14, groundsLevel = 16, vanishLevel = 18, lavaLevel = 22, slideLevel = 27, metalLevel = 28,
	wingLevel = 29, bowser1Level = 30, bowser2Level = 33, bowser3Level = 34;

static uint32_t save(int file) { return addresses["saves"] + 0x70 * file; }
static void stars(int course, int bits, int file = 1) { put8(save(file) + 0xC + course, bits); }
static void act(uint32_t action) { put32(mario + 0x10, ram[mario + 0xC] | ram[mario + 0xD] << 8 | ram[mario + 0xE] << 16 | (uint32_t) ram[mario + 0xF] << 24); put32(mario + 0xC, action); }
static void level(int number) { put16(addresses["level"], number); }
static void health(int value) { put16(mario + 0xAE, value); }
static void number(int count) { put16(mario + 0xAA, count); }
static void height(float y) { uint32_t bits; memcpy(&bits, &y, 4); put32(mario + 0x40, bits); }
static void grab(uint32_t how = dance) { act(how); frames(5); act(idle); frames(5); }

static void start(int where = castleLevel, int file = 1)
{
	memset(ram, 0, sizeof(ram));
	put16(addresses["file"], file); level(where); act(idle); act(idle); health(0x880); put8(mario + 0xAD, 4);
	startRules();
}
static void enter(int where) { level(where); frames(5); }
/** Moves for this many of the game's frames, which are half as many as the screen's */
static void move(int steps) { static uint32_t x = 1; while (steps-- > 0) { put32(mario + 0x3C, ++x); frames(2); } }

int main()
{
	read();
	mario = addresses["mario"];

	// Stars
	start(); frames(60); check("nothing at first", {});
	start(bobLevel); number(1); grab(fallDance); check("a first star", {"first-star"});
	start(); number(9); grab(); unlocked.erase("first-star"); check("9 stars", {});
	start(); number(10); frames(20); check("10 stars on the title screen's file list", {}); grab(waterDance); check("10 stars", {"first-star", "stars-10"});
	start(); number(120); grab(keepGoingDance); check("120 stars", {"first-star", "stars-10", "stars-30", "stars-50", "stars-70", "stars-100", "stars-120"});

	// Courses, in each of the four files
	const char* names[] = {"bob", "wf", "jrb", "ccm", "bbh", "hmc", "lll", "ssl", "ddd", "sl", "wdw", "ttm", "thi", "ttc", "rr"};
	for (int i = 0; i < 15; i++) {
		int file = i % 4 + 1;
		start(bobLevel, file); stars(i, 0x3F, file); grab(); unlocked.erase("penguins"); check("without the 100 coins", {});
		start(bobLevel, file); stars(i, 0xBF, file); grab(); unlocked.erase("penguins"); check("a cannon isn't a star", {});
		start(bobLevel, file); stars(i, 0x7F, file); grab(); unlocked.erase("penguins"); check(names[i], {std::string("all-") + names[i]});
		start(bobLevel, file); stars(i, 0x7F, file % 4 + 1); grab(); check("someone else's file", {});
	}

	// Bowser
	start(bowser1Level); grab(); check("first key", {"bowser-1"});
	start(bowser2Level); grab(); check("second key", {"bowser-2"});
	start(); enter(bowser3Level); act(grandStar); frames(5); check("Bowser, unhurt", {"bowser-3", "untouched"});
	start(); enter(bowser3Level); health(0x780); frames(5); act(grandStar); frames(5); check("Bowser, hurt", {"bowser-3"});
	start(); health(0x480); frames(3); enter(bowser3Level); health(0x880); frames(5); act(grandStar); frames(5); check("healing isn't hurting", {"bowser-3", "untouched"});
	start(); enter(bowser3Level); health(0x780); frames(5); enter(21); health(0x880); enter(bowser3Level); act(grandStar); frames(5);
	check("unhurt the second time", {"bowser-3", "untouched"});
	start(bowser3Level); act(grandStar); frames(5); check("began in the middle", {"bowser-3"});

	// Caps
	start(wingLevel); put8(save(1) + 0xB, 3); frames(3); check("red switch", {"wing-cap"});
	start(metalLevel); put8(save(1) + 0xB, 5); frames(3); check("green switch", {"metal-cap"});
	start(vanishLevel); put8(save(1) + 0xB, 9); frames(3); check("blue switch", {"vanish-cap"});
	start(); put8(save(1) + 0xB, 0xF); frames(3); check("switches of a saved game", {});

	// The castle
	start(); put8(save(1) + 8, 0x08); grab(); check("MIPS once", {}); put8(save(1) + 8, 0x18); grab(); check("MIPS twice", {"mips"});
	start(); put8(save(1) + 8, 0x03); grab(); check("two Toads", {}); put8(save(1) + 8, 0x07); grab(); check("three Toads", {"toads"});
	start(slideLevel); stars(slide, 1); grab(); check("slow slide", {}); stars(slide, 3); grab(); check("fast slide", {"slide"});
	start(); for (int i = 15; i < courses; i++) stars(i, 1);
	stars(slide, 3); put8(save(1) + 8, 0x0F); grab(); check("14 secrets", {"seeing-red", "toads"});
	put8(save(1) + 8, 0x1F); grab(); check("15 secrets", {"secrets", "mips"});
	start(); stars(bob, 1); stars(wf, 1); stars(4, 1); stars(lll, 1); stars(7, 8); stars(9, 2); grab(); check("no Wiggler", {});
	stars(thi, 0x20); grab(); check("bosses", {"bosses"});
	start(); stars(bob, 2); grab(); check("one race", {}); stars(thi, 4); grab(); check("two races", {"races"});
	start(); stars(ccm, 6); grab(); check("penguins", {"penguins"});

	// Feats
	start(); enter(lavaLevel); frames(50); grab(); check("cool in the lava", {"cool-head"});
	start(); enter(lavaLevel); health(0x840); frames(5); health(0x880); frames(5); grab(); check("burned", {});
	start(); enter(lavaLevel); health(0x840); frames(5); enter(castleLevel); enter(lavaLevel); grab(); check("came back", {"cool-head"});
	start(bobLevel); health(0x1FF); grab(); check("one piece left", {"thread"});
	start(bobLevel); health(0x200); grab(); check("two pieces left", {});
	start(bobLevel); act(shot); frames(30); act(fallDance); frames(5); check("from the cannon", {"delivery"});
	start(bobLevel); act(shot); frames(30); act(idle); frames(5); act(fallDance); frames(5); check("landed first", {});
	start(bobLevel); act(flying); act(flying); move(890); check("nearly 30 seconds", {}); move(15); check("flew 30 seconds", {"flyer"});
	start(bobLevel); act(flying); act(flying); move(600); act(idle); frames(5); act(flying); act(flying); move(600); check("two flights", {});
	start(wingLevel); act(flying); act(flying); frames(4000); check("a message while flying", {});
	start(bobLevel); act(onHoot); frames(3); check("Hoot", {"owl"});
	start(lavaLevel); act(onShell); act(onShell); move(310); check("surfed", {"lava-surf"});
	start(lavaLevel); act(onShell); act(onShell); move(200); act(idle); frames(5); act(onShell); act(onShell); move(200); check("fell off", {});
	start(12); act(onShell); act(onShell); move(400); check("surfed on water", {});
	start(12); act(metalWalk); act(metalWalk); move(80); act(metalStand); frames(500); act(metalWalk); move(60); check("not yet 5 seconds", {});
	move(20); check("walked underwater", {"sea-stroll"});
	start(bobLevel); for (int i = 0; i < 150; i++) { put16(mario + 0xA8, i); frames(3); } check("149 coins", {});
	put16(mario + 0xA8, 151); frames(3); check("150 coins", {"coins"});
	start(tickTockLevel); put16(addresses["clock"], 3); grab(); check("stopped clock", {"stopped-clock"});
	start(tickTockLevel); put16(addresses["clock"], 2); grab(); check("moving clock", {});
	start(); act(asleep); frames(3); check("asleep", {"nap"});
	for (int place : {1, 2, 4, 8}) {
		start(bobLevel); put8(save(1) + 9, place); frames(100); check("lost the cap", {}); put8(save(1) + 9, 0); frames(3); check("got it back", {"hat"});
	}
	start(bobLevel); put8(save(1) + 9, 1); frames(5); put16(addresses["file"], 2); frames(5); check("another file", {});
	start(1); put8(save(1) + 9, 1); frames(5); put8(save(1) + 9, 0); frames(5); check("erased the file", {});
	start(groundsLevel); height(3174); for (int i = 4; i <= 100; i++) { put8(mario + 0xAD, i); frames(2); } check("Yoshi", {"roof"});
	start(groundsLevel); height(260); for (int i = 4; i <= 100; i++) { put8(mario + 0xAD, i); frames(2); } check("100 lives on the ground", {});

	// The title screen plays by itself
	start(bobLevel); put32(addresses["demo"], 0x80060F54); frames(5); number(120); for (int i = 0; i < courses; i++) stars(i, 0x7F);
	health(0x100); grab(); act(onHoot); frames(5); act(asleep); frames(5); act(flying); act(flying); move(1000); check("demo", {});
	return finish();
}
