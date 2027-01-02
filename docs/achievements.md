# Achievements

Each game has one file in `app/src/main/assets/achievements`. The app finds it by the game's exact
version, so any version not listed gets no achievements.

- `versions`: the MD5 of each version, and the addresses the rules use, such as its `save` data. MD5s are in
  `mupen64plus.ini`.
- `achievements`: `id` (never change it: unlocks are saved under it), `title`, `text`, `points`, and `rule`.
- `rule` uses [rcheevos](https://github.com/RetroAchievements/rcheevos)' format. The app only uses that
  library to check rules; it never contacts RetroAchievements. `{save+A4}` is an address in the save
  data. Names in `shared` stand for parts that many rules use. `{playing}` is the condition for "a saved game is
  being played", which keeps the title screen and opening a file from counting.
- The rule `all` means every other achievement in the game. Achievements added later count too, but
  players who already have this one keep it. Each game should end with one.
- Memory is stored as 32-bit words in reverse byte order. The byte at `X` in a Nintendo 64 address is at `X ^ 3`,
  a 16-bit value at `X ^ 2`; 32-bit values stay where they are.

## Romhacks

A patched ROM has its own MD5, so a romhack gets its own file here, like any other game. Each release of a hack has
a different MD5 and needs its own entry in `versions`. Don't add a hack's MD5 to the original game's file: hacks
often move the game's memory and change its goals, so rules could unlock at the wrong time. Check every address
again with the patched ROM. The original's `reader` works only if the hack still stores its art the same way.

## Icons

Every achievement has an icon made from the game's own art, and it shows what the achievement is about:
usually the reward, with a smaller clue such as the item used to get it. Locked ones are grey.

The app and this repository contain no artwork from games. The first time a game or its list is opened,
`achievement/AchievementIcons` makes the icons from the player's own copy and keeps them on the device.
If that fails, trophies show instead.

- `reader`: which class gets the art out of the ROM. Games store it differently, so a new game often needs a new one
  (`achievement/GameArt`).
- `files` (in each version): where the ROM's list of files starts.
- `art`: what the reader needs to find each picture. The reader's own comment explains it.
- `icon`: `back` has the top and bottom background colours, or `picture` names art to use instead. `layers` are drawn in order: art name, left, top,
  width and height on a 64 × 64 square, then an optional colour for white art.
- `frame` (in `icon`): a special frame for the achievement for getting all the others. Each game needs one that fits it.
  It is made of a `picture` from `art` that repeats every `repeat` units, or two `colours`, and has `edges` and its
  own `layers`, which may stick out.

`ZeldaRom` reads Ocarina of Time and Majora's Mask. Positions come from each decompilation's `assets/xml` and
`baseroms/*/segments.csv` (a file's number is its line there, counting `makerom` as 0).

`DiddyKongRacingRom` also draws 3D models, such as the bosses. It finds art by its SHA-1, listed in the
[decompilation](https://github.com/DavidSM64/Diddy-Kong-Racing)'s `tools/dkr_assets_tool_extract.json`, so all
versions share the same art.

`Bomberman64Rom` reads pictures by the number of their file in the list at 0x300000 of the ROM, and their part of that file. Portraits
and items are cut out of the pictures with the game's messages.

`SmashBrosRom` reads the numbered files that `tools/relocFileDescriptions.us.txt` in the [decompilation](https://github.com/VetriTheRetri/ssb-decomp-re)
describes, with the places of their sprites. The end pictures are two files, the lower half first.

`BanjoKazooieRom` reads the numbered files whose names are in `enum asset_e` (`include/enums.h`) of the
[decompilation](https://gitlab.com/banjo.decomp/banjo-kazooie). The worlds are the paintings in Gruntilda's Lair, each 16 textures that zigzag.

`GloverRom` reads pictures and models by the CRC-32 (polynomial 0x04C11DB7, starting from 0) of their file's name, such as `gball.ndo`. The game's
[decompilation](https://github.com/0perand9/glover-decomp) knows many names. `time` is a moment in all of a model's animations in a row. Look at
the hand's poses before using one: some look rude when still.

`BeetleRom` reads the numbered pictures (`UVBT`), textures (`UVTX`) and models (`UVMD`) of Beetle Adventure Racing!. Cars have no colour of their
own, so they need `paint`; `light` brightens models that are dark in the game.

`MagicalTetrisRom` reads Magical Tetris Challenge's paintings, poses, machines, signs and blocks. Characters 0-4 of a `pose` are Mickey in his five
costumes, 5-9 Minnie, 10-14 Donald, 15-19 Goofy, 20 the weasel, 21 the wolf and 22 Pete. Only machines 0, 2 and 3 have the right colours. The
painting of the scarecrow (16) is best left out.

`NewTetrisRom` reads The New Tetris' numbered pictures, textures and 3D scenes. The scenes 186, 314, 374, 470, 557, 755 and 888 are the finished
wonders, with much more around them, so choose `parts`. 1006 and 1046 have loose pieces, 1378, 1385 and 1392 the medals and 1425 the cup.

`MarioKart64Rom` reads Mario Kart 64's pictures by where they are in the ROM. Some are packed (MIO0, unpacked by `GameArt.unzip`) and some of
those hold many pictures. A racer's kart is a 64 x 64 picture with its own 192 colours and 64 more for the wheels. "cut" clears the black
around the items and the neon signs, and halves like the piranha plant are drawn twice, once with "mirror".

`SuperMario64Rom` draws any of Super Mario 64's models by its layout's address, with the ROM addresses of the numbered files it needs (they differ
for each level's group of characters, so the same number can be another character). A `pose` is an animation's address, or the number of one of
Mario's 209. `show` picks a part by the address of the game's function that chooses it, such as Metal Mario or closed eyes. The halves of the
fire painting are stored in the wrong order, so it's two layers. Models are square pictures: keep their layers square.

`RocketRom` draws any object of Rocket: Robot on Wheels with all its parts, by where its record is in the ROM. `hide` leaves parts out by their id and
`move` puts one somewhere else, such as Rocket's head, which is only held up in the game. A `picture` is a number in the game's list of 1,944.
Grey ones, such as tokens, take a `colour`. Some pictures are photos of the developers: don't use those.

`IggyRom` numbers all packed files of Iggy's Reckin' Balls in the order they're in. A `ball` is a racer's face around a ball, with a `mood`. A `texture`
can have frames, such as a world's poster, which is three files. Some things have no name in the ROM, so look at what you get.

`SnowboardKidsRom` starts at the game's list of 3D models. Everything packed is pairs of bytes: a byte by itself, or a repeat of earlier ones. A
`sheet` has pictures and `tiles` a background, both with where they start and their unpacked `size`. A `model` is a number in the list: 0 to 8 are the
riders and 9 to 11 the bosses, with an `outfit`, and 50 to 58 the riders as they stand in the menus. With a `rider` they use the movements of a race, like
`move` 18 for a grab, and a `board` with a `paint` goes below them or stands by itself. An `item` is something
to hold, like 18 for the brush of the Paint Shop. Where things are comes from the
[decompilation](https://github.com/cdlewis/snowboardkids2-decomp); none of its code is used.

`TonicTroubleRom` starts at the list of places of the game's pictures, which are packed (`Yay0`) or not. The game puts its 3D models together while it
runs, so they aren't in the ROM as one thing: each of a model's `parts` has the places of its corners and triangles in the ROM, what covers it, how it's
turned and where it goes. Those were found in the memory of the running game next to each character, by looking for the same bytes in the ROM. In the game's numbers a
texture with 16 colours has its own number in the list, one with 256 comes 698 later and one in full colour 6D5 later (hexadecimal). A `picture` with a `mask` is
a drawing, like the antidotes.

`ChameleonTwistRom` starts at the game's list of files. Addresses in the game start with the number of a file (8 is Davy, 9 Jack and so on, 1 has the
chameleons' movements), and file 3 is another one for each land, so `land` says where that starts. A model is a list with one part after another, and a
movement has a ready matrix for each part at each moment, so a `pose` and a `time` are enough to put a model together. Right before a movement are the numbers
of its moments and parts. The game puts other pictures in the place of the chameleons' eyes, which `swap` does too: 119 and 114 are Davy's open eyes, and the
next four of each are closed, sad, happy and hurt ones. A `sprite` is a drawn picture from the game's list of 230, with all its frames in one sheet.

To see the icons, put your own games in a folder and run `TEST_ROMS=<folder> ./gradlew :app:testDebugUnitTest
--tests '*RealRomsTest*'`. They are saved in `app/build/real-icons`; don't commit them.

Write original titles, descriptions and rules. Don't copy RetroAchievements' sets.

Run `ae-bridge/test/run.sh` after any change. It plays made-up moments through the real rules. Each game
has its own file there; add new achievements to it. It can't prove the addresses are right: only playing the game can.

Ocarina of Time's layout comes from the [decompilation](https://github.com/zeldaret/oot) (`include/save.h`,
`play_state.h`) and the [CloudModding wiki](https://wiki.cloudmodding.com/oot/Save_Format).

Majora's Mask's comes from its [decompilation](https://github.com/zeldaret/mm) too (`include/z64save.h`). Only the USA version is
covered: the decompilation has no addresses for Europe. What the game takes back every three days (temples, spiders,
fairies) still counts once it was reached. The Fierce Deity's Mask and the three transformation masks aren't needed for the 20
masks. `majora` is going straight from Majora's room to Termina Field, which only the ending does.

Diddy Kong Racing's comes from its decompilation too (`include/structs.h`, `Settings`; addresses in `ver/symbols`).
The game gives trophies in a menu, so those rules use `{ranking}`. Its own "free balloon" cheat code counts towards
the 47 balloons.

Bomberman 64's was found by running the USA version and reading its code, as its decompilation has almost no names yet:

- The save data starts with 44 bits for the Custom parts (11 for each of head, body, arms and legs, the first unused), then 120 for
  the Gold Cards, 5 for each stage. The fifth is for the target time. Bits are counted from the lowest.
- `save+24` is 1 in Hard mode. From `save+6C` on there are 24 best times, which are 0 until a stage is cleared.
- `game+4` is the scene (from 40 on it is a stage), `game+40` has bit 3 set while a won stage is being saved, `game+54` has
  the lives and `game+78` the seconds played.
- Leaving a stage early takes back what was found there, so those rules use `{won}`. They also need to have seen fewer
  before since a file was opened (`{opening}`), so a finished file unlocks nothing.
- The game's own rewards: a set of Custom parts for all 120 cards, one for beating Sirius within 3 hours of play, and a gold one for all
  120 cards within 3 hours in Hard mode. The last has no achievement.

Super Smash Bros.' comes from its decompilation (`src/sc/sctypes.h`, `src/lb/lbtypes.h`; addresses in `symbols/symbols_us.txt`):

- `scene+0` is the scene, `scene+17` the stage of 1P Game, counted from 0 with the bonus stages. A 1P Game fight has the title's number, 1. Winning
  one goes to 51 (`{won}`), and beating Master Hand then goes to 48 (`{finished}`), after the record is saved.
- `scene+2C` has a bit for each of the game's own bonuses for the fight just won. The names are in `SC1PGAME_BONUS_MASK` there. The game's
  Yoshi Rainbow bonus looks broken, so nothing uses it.
- There are no files to choose: the save is loaded when the game starts. Rules for records therefore also look at the scene, so a finished save
  unlocks nothing.
- `targets` and `platforms` count down from 10. `tasks` is the battle of a bonus stage and `vs` that of a VS battle.
- `race` also needs time and stocks to be left, as running out of either goes to the results as well.
- The Sound Test has no achievement of its own.

Banjo-Kazooie's comes from its decompilation too (`src/core2`: `jiggyscore.c`, `honeycombscore.c`, `code_98CB0.c`, `abilityprogress.c`):

- `jiggies` and `honeycombs` have a bit for each, counted from 1: number n is bit n & 7 of byte (n - 1) / 8. `flags` are `enum file_progress_e`,
  `items` are 32-bit counts by `enum item_e`, and `notes` (best counts) and `times` (seconds, as floats) go by `enum level_e`.
- `{play}` keeps out what isn't playing: the demos (another `mode`), the menu (map 145), which loads each save it shows, and the credits and
  picture puzzles, which empty everything and load the save again. During those, `moves` is 0 or has bits that aren't moves.
- Furnace Fun also takes the moves away, so its rules can't use `{play}`.
- Click Clock Wood is level 8 and Rusty Bucket Bay 9, though the game shows them the other way round.
- The Stop 'n' Swop eggs and key have no achievement, as they need long codes.

Glover's comes from its [decompilation](https://github.com/0perand9/glover-decomp) (`src/game/game.c`):

- `state` has the mode (4 is playing), the level, the one before and the world. Stages are 10 + 5 x world + 0 to 2, then its boss and bonus level.
  Space has 38 to 40 as its boss and 41 as its bonus level.
- At +0x11 is why a level is being left (1 stage done, 3 boss beaten, 5 bonus level) and at +0x54 whether it counts (3 if it does). Running out of
  time in a bonus level leaves it too, without counting.
- `saves` are 28 bytes each. `slot` 6 isn't a save but the practice, time trial and demos.
- `stats` are 32-bit numbers: score, Garibs, lives, hearts, the level's time and then timers of potions. Falling costs a life and no hearts.
- `cheats` has bit 0 set on Easy by itself, as it shows where Garibs are. Any other cheat turns the achievements off.
- `times` start with the developers' best times, which `all-times` compares with.

Beetle Adventure Racing!'s was found by comparing memory, with names from its [decompilation](https://github.com/bryankruman/BeetleDecomp):

- `game`+A4 is what's running (5 race, 6 battle, 7 the winner's stage, 14 menus), +44 the track (5 Coventry, 6 Wicked Woods, 7 Mayhem, 8 Sunset,
  9 Inferno, 10 Metro, 11 Stunt O'Rama), +24 people, +28 other cars (1 is a Duel) and +180 the circuit, or the difficulty of a single race.
- `race`+164 is the mode (1 single, 2 championship), +186 becomes 1 when a race is really finished and not when time runs out, +F0 has everyone's
  times with the player's first, +15C the bonus points and +154 the Continues.
- The winner's stage only follows a circuit for whoever is first overall. Second place goes back to the menu.
- `save` has 5 names and best times for each track (Coventry and Mayhem first; the order of the others isn't known), then what's open.
- `player` points to code that moves for each track, which has where the car is at +6B58.

Magical Tetris Challenge's was found by comparing memory and reading the game's code:

- `main` is what's running (1 a cutscene, 2 a battle, 3 after one, 7 "Continue?", 9 the ending, 10 choosing a character, 11 menus, 17 results) and
  +1 its part. +11 and +12 are a battle's seconds and minutes, +15 the battle of a story (4 the weasel, 5 the wolf, 6 Pete), +1B the first
  player's character times 16 (Mickey, Minnie, Donald, Goofy), +28 is 1 in both Endless modes and +44 points to whoever won the battle.
- `p1` and `p2` are the players: +0 is 1 for a person who joined, +5 has bit 7 for the computer (both have it in demos), +56 is 3 for Practice, 0
  for Normal and -3 for Expert, +5A 0 for Magical, 1 for Updown and 2 for Endless Tetris, and +74 the difficulty with the option in it (lower is harder).
- One battle's sent-back attacks, all clears and combo are at +70, +71 and +72. +96 to +9E count how often 1 to 5 lines were cleared at once, +A0
  is opponents beaten in Endless Magical Tetris, +A4 lines and +104 points. These keep counting through a story.

The New Tetris' was found by comparing memory while a script played:

- `players` points to each player, and is 0 outside a game: +0 is 1 while playing, +1 is 1 once filled up, +4 is 1 in the title screen's demo, +8 the
  state (2 a piece falls, 8 finished; quitting never gets to 8), +440 the rows cleared and +444 those of the last piece, +44F how many squares are on
  the board and +450 their kinds (1 silver, 2 gold), 18 bytes apart.
- Lines, with the bonus for squares, are the sum of +6820 and +6824, as the game splits them. From +3BDC on there are pointers to the board's 200
  cells, top row first; their second byte is 7 when empty.
- `game` counts frames, 60 a second. +4 is the mode (0 Marathon, 1 Sprint, 2 Ultra), +38 the number of players and +39 how many of those are the
  computer. The last one blinks while the screen is drawn, so its rules also look at the frame before. `level` is the computer's (1 Easy to 4 Very Hard).
- `results`+3C points to the player's name, or is 0 for a guest: +C8 are its rows and +CC its bonus lines from all games, saved when a game ends. The game
  builds wonders from all names together, and the achievements look at one name.

Mario Kart 64's came from the public decompilation and were checked in the running game, with its rules running along:
`state` is 4 in a race, 5 at the trophy ceremony and 255 in between, and `mode` is 0 for Grand Prix and 1 for Time Trials. `race` is 2 while
Lakitu holds the lights, 3 during the race and 5 at the end. `demo` is set for the title screen's races and `replay` for replays.
Each racer has 0xDD8 bytes from `players`: the place (from 0) at +4, laps done at +8 (-1 before the line), triggers at +C, the item at +10,
the position at +14, effects (spins, boosts, star, Boo) at +BC and Lakitu's help at +CA. In a Time Trial the staff ghost is the third racer, there if `ghost` is 0.
`points` has a byte for each character and `order` the characters by points, which only changes on the results screen, so during a race it is the order before it.
`records` is the save: 0x18 bytes for each course, with 10 minutes (C0 27 09) for no record, then at +180 a byte for each class with 2 bits for each cup, 3 for gold.
`chosen` is the first player's character, `menu` +1 the cup and +3 the race in it (0 to 3). `hud` has the time in hundredths at +8 and +70 turns 1 at the finish.

Super Mario 64's came from its [decompilation](https://github.com/n64decomp/sm64) and were checked in the running game, with its rules running along:
`mario` is his state: the action at +C and the one before at +10, the position from +3C, coins at +A8, stars at +AA, lives at +AD, and power at +AE,
whose first byte is the number of pieces. `demo` isn't 0 while the title screen plays by itself. `clock` is Tick Tock Clock's speed, 3 for stopped.
There are 4 files of 0x70 bytes from `saves`+70, so rules start with `I:0x {file+2}*112_`. In each, +8 has flags (Toads' and MIPS' stars, where the
cap was lost, switches and keys) and from +C a byte for each course: 7 bits for its stars, the last for the 100 coins, and one for the *previous* course's cannon.
The game writes a star there at the moment it's taken, so most rules use `{grab}`, Mario's star dance. That also lets an older save earn them with its next star.
Timed feats only count while Mario moves. Otherwise they'd go on while a message or the pause menu is open.

Rocket: Robot on Wheels' came from watching the running game, with the file formats from its [decompilation](https://github.com/RocketRet/Rocket-Robot-On-Wheels).
At `worlds` there are 0x10 bytes for each of Whoopie World, Clowney Island, Paint Misbehavin', Mine Blowing, Arabian Flights, Pyramid Scheme and Food Fright.
The 16 bits at +C have tickets A to L from the lowest bit, then the last 4 of the world's 100 token bits. +70 has a byte of machine parts for each
world in the same order, and +77 the moves (80 Slam, 40 Double Jump, 20 Freeze Ray, 10 Grapple). +AC counts all tokens and +B0 all tickets.
`health`+4 is the longest the energy meter can be. `area` is 5 and up in the park: 5 is the middle of Whoopie World, and 44 and 45 are JojoWorld.
Ticket K of Whoopie World is for catching Jojo. Vehicles aren't saved: an object's +10 points to what it's attached to, which has its id at +4.
Rocket is at `player`. Every rule needs `cheats` to be 0, which has a bit for each cheat that's on.

Iggy's Reckin' Balls' came from watching the running game. `mode` is 0 for a race, 1 a battle, 3 Time Trial and 4 Mix Up, and `humans` is 0 in
the title screen's demo. `tower` is the world * 10 + the tower, 100 in training and 101 in menus. `racer` points to player 1: +4EA is the lap, +4E2
has flags (2000 the race is over, 4000 finished, 1000 knocked out), +4E6 the racer, +CA0 the power-up (FF is none) and +D54 the balls left in a battle.
After the finish the lap counts up with the scores, so rules about laps need those flags to be off. `gold` counts player 1's gold medals in this world.
`save` has 16 bits for each difficulty (1 to 3): a bit for each world won with ten gold medals, at +18 how many worlds are open, and at +28 a bit for each
world won. The trophies are at +38, with 11 worlds for each difficulty: 0 is gold and 4 is none. World 10 is Iggy's Challenge. `chars` has a bit for
each racer: on medium and hard, ten gold medals in a world unlock a random secret one, and in Iggy's Challenge they unlock Lizzy. `records` has each
tower's best lap. Every rule needs both parts of `cheats` to be 0: the ones the player has, and the ones that are on.

Snowboard Kids 2's addresses come from its decompilation and were checked in the running game. `result` is how a race ended: 2 is not yet, 3 won, 4 lost,
5 a skill game that was won, and 7, 8 and 9 the best results of Shoot Cross, the Trick Game and Speed Cross. `session` points to what's played now: the gold
comes first, the mode is at +4 (0 story, 1 battle, 2 the game showing itself), the course at +7, battles won at +1A and Expert mode at +24. `save` points to
the loaded file: courses at +10 (1 is won), the 18 boards at +30 and the special ones on sale at +42. A code that unlocks everything also marks course 15 as won, which
never happens otherwise, so the rules ask for that to be 0. `race` points to the race, which has its kind at +7A and the pointer to the riders at +10; the player is the
first. `screen` and `shop` are what the game is doing. Gold for a trick is added when it's landed, so the rules compare how much it went up with what the trick
was worth. In the Paint Shop a board changes one frame before it's paid. Hidden riders can only be picked for battles.

Tonic Trouble's addresses were found by watching the running game. `save` has 16-bit counts: dominoes at +2, propellers +4, stones +6, piggy banks +8,
feathers +A, springs +C, then antidotes and thermometers of each of the nine levels from +E, and the castle's thermometers at +34. `pak` points to it. Loading a file changes them
all at once, so the rules ask for the count just before too; a record on the Ski Slope or in the Canyon gives five antidotes at once. `level` is the level's name
as text and changes when the game starts to leave, and `section` is FFFF while it loads. `mode` is 9 while playing, goes from 5 to 9 after loading a level, and from 7 to 9
after losing a life. `demo` is 1 while the game shows itself, when it does pick things up. `boss` is how many hits Mr. Robosuitcase has left, with the most after it, and
`ed` leads to Ed's health. A code for all items and one that goes to the last battle exist, so parts must go from five to six, and the last battle needs the 160 antidotes the
Magic Mushroom asks for.

Chameleon Twist's addresses were found by watching the running game, with the names from the public decompilation of the Japanese version. `mode` is 0 while playing,
1 on the map, 3 while loading a save, 9 after a game over, 11 on the screen after a boss is beaten and 13 before a land. `stage` is 0 to 5 in the lands,
9 to 14 with their bosses and 15 in the Boss Battle, and `zone` is the room: 0 with a boss at the end of a land, 1 with one in the Boss Battle. `flow` is 1
while the player can move and 3 once a boss is beaten. `crowns` are the ones found in this visit, `mouth` is how many things are in the mouth, `who` is
the chameleon, and `time` counts 30 a second without pauses. A save only keeps it in seconds, so the rules for a time need the land's start and end with a load.
`save` has a bit for each land cleared with 20 crowns at +28 and the most crowns of each land from +2A.

How it runs: `jni/AchievementTracker` starts with a game, `ae-bridge/src/achievements.cpp` checks the rules for
each picture shown, and `achievement/UnlockStore` saves unlocks on the device. Achievements are off with cheats or
netplay. Loading a save state unlocks nothing by itself.
