# Changelog

All notable changes to Terramax are documented here.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/). Versions have four parts, `MAJOR.MAJOR.MINOR.PATCH`, and everything below 1.0.0.0 is a pre-release.

## [Unreleased]

## [0.1.1.1] - 2027-01-01 21:45 IST

Far fewer cave openings at the surface.

### Fixed

- Caves broke through the ground nearly everywhere it was gentle and dry, often every 50 blocks. They now open only in scattered patches, and a roof of rock covers them elsewhere. Openings worth walking into are about 200 blocks apart. Caves deeper down are as they were.
- Ground that was already generated keeps its openings. In an existing world, only new chunks follow the new rule.

### Results

The project has no automated tests. The build passes on Linux with Java 25.

- In three places, 192 to 256 blocks across, in two worlds (seeds 1 and 3), openings of 20 blocks or more went from 19 to 4, and blocks open at the surface from 3,003 to 650.
- The share of open space deeper than 32 blocks is the same as before in all three.

## [0.1.1.0] - 2027-01-01 20:38 IST

Choose where you start in a new world.

### Added

- The Customize button of the Terramax world type asks where to start. It offers four climates (any, cold, moderate, warm) and eight kinds of land: mountain foothills, coast, volcanic islands, rift valley, high plateau, open plains, old worn hills, or a surprise picked by the seed. The choice moves the player and never the land, so the same seed is the same world.
- The start can lie hundreds of kilometres from 0, 0 when the climate there is another one. The loading screen says how far. If no such place lies within 200 km of where the climate begins, the game starts you beside mountains in that climate, or at the usual start, and says so.
- The choice is saved with the world. Worlds made without one keep the usual start, and a dedicated server always uses it.

### Changed

- Terramax is now licensed under the GNU Affero General Public License, version 3 only, with an exception that allows combining it with Minecraft. Version 0.1.0.0 stays available under the Apache License 2.0.

### Results

The project has no automated tests. The build passes on Linux with Java 25.

- The usual start is at the same place and height as in 0.1.0.0 in three worlds, seeds 1 to 3.
- Every pair of climate and land has a place in fifteen worlds, seeds 1 to 15, judged by the ground before erosion. The search took 7 seconds at most.

## [0.1.0.0] - 2026-12-30 07:37 IST

The first release. Terramax adds a world type for Minecraft 26.3 whose land comes from simulated plate tectonics, climate and erosion.

Status: early development, playable.

**Worlds made with a version below 1.0.0.0 are not carried forward.** Any 0.x update may change the terrain, so new chunks may not line up with the ones already there. Stay on the version a world was made with, or start a new world after updating.

Know before you start:

- Structures do not generate in the overworld of a Terramax world: no villages, no strongholds. Without a stronghold there is no way to the End in survival. The Nether is Minecraft's own.
- Making new land is heavy work. Creating a world takes about one to two minutes on a 12-core processor, and longer on a smaller one. Give Minecraft 8 GB of memory.
- Mods that improve performance without touching world generation generally work. Mods that change how chunks are generated may clash with Terramax, and mods that draw distant land from the seed may not show Terramax's land.

### Added

#### World type

- The Terramax world type (`terramax:tectonic`), chosen when creating a world. The overworld reaches from y=-256 to y=2032, with the sea at 63. The Nether and the End are Minecraft's own, and worlds of other types generate exactly as they do without the mod.
- The seed decides where the equator lies, so one world starts in the cold and another in the tropics. Pole and equator are 1,200,000 blocks apart, and past the pole it gets warmer again.
- New worlds start on dry land beside mountains, with ground at least 400 blocks above the sea within about 3,000 blocks.
- Each world stores the version of the terrain it was created with, so that from 1.0.0.0 on a release can change the terrain without cutting through existing worlds.

#### Mountains and landforms

- Tectonic plates of very different sizes, up to about 100,000 blocks across, each with its own direction of movement. A plate can carry both continent and ocean, so many coasts are quiet ones far from any plate edge.
- Ranges and valleys that follow from what plates do to each other:
  - Great ranges where continents collide, with a shallow basin and foothills in front of the main wall and a high plateau behind it where the collision is hard.
  - Volcanic ranges along coasts where ocean floor dives under a continent, with a trench offshore, and volcanic island chains where it dives under other ocean floor.
  - Rift valleys between raised shoulders, and basin and range country, where stretched land has broken into rows of tilted blocks.
  - Old worn ranges, the remains of collisions long over, winding through the middle of continents.
  - Ridges along faults where plates slide past each other, and ridges in the middle of oceans.
  - Volcanoes over hotspots, away from plate edges: chains of islands that get older and lower along the movement of the plate, and broad swells with a caldera on land.
- Plains, rolling hills, hills, plateaus, mesas and plains with rock domes in between. Dry climates keep the sharp shapes, and wet ones wear them into hills.
- Mountains shaped by simulated erosion. Rivers cut the ground while it rises, which leaves branching ridges and valleys that join. Each kind of range wears in its own way, and old ranges are lower and rounder than young ones. The highest peaks stand about 1,800 blocks above the sea.
- Loose ground: rock breaks up, slides downhill and settles. Rubble gathers under cliffs, soil fills hollows and gentle ground, and hard rock and the steepest faces stay bare.

#### Climate

- Temperature from latitude and height. Winds blow as they do on Earth, with trade winds, westerlies and polar easterlies, and bend around mountains. Air takes up water over the sea and rains it out where it climbs, so the side of a range that faces the wind is green and the side behind it is dry and warmer.
- Snow and ice that follow from temperature, snowfall, shelter and slope. Snow lasts where it is colder than about -4 C and thins out to single layers at its edge. Faces too steep for snow show bare rock, with ice in sheltered gullies. Deep, sheltered hollows hold powder snow, which gives way underfoot.
- Seas, lakes and rivers freeze by how cold their place is, small streams sooner than large rivers. Water in warm country stays open at any height.

#### Rivers and lakes

- Rivers fed by the rain that falls on their land. Small streams rise from springs one block wide, follow the valleys and grow as they gather water. The largest rivers are about 100 blocks wide.
- Rivers wind in wide loops on flat land and run straighter where it is steep. They stand in level pools that step down one or a few blocks at a time, with waterfalls where the ground drops, some of them very tall. Large rivers can saw canyons through ridges.
- Lakes at their own heights, which end at the natural rim of their basin and overflow at its lowest point.
- Basins with no way out to the sea. By climate they are dry, hold a lake that never overflows, or fill up and spill. Some lie below the level of the sea and are still dry land.

#### Biomes

- All of vanilla's surface biomes, chosen for each place by its landform, warmth and rain instead of by climate noise. About a fifth of the land has a rarer variant, such as a pale garden in a dark forest. Mushroom fields are much rarer.
- Shores, foothills, steep faces, river plains, lake shores, foggy coasts and dry lake floors can have biomes of their own. Swamps lie only on wet, level ground in warm and hot country.
- `terramax:steppe`, a new biome: cold, dry, open grassland without trees or flowers, with horses and rabbits.
- Ground cover that follows from what brought it there. Grass thins to coarse dirt in dry and cold country. Deserts have sand in hollows and behind hills, sandstone under it, and gravel where the wind sweeps the ground. Waves shape the coasts: wide sand on open shores, gravel on steep ones, bare rock at cliffs and mud in sheltered bays. The sea floor goes from sand to mud to clay with depth.

#### Rocks and ores

- Ten rocks, each with a block of its own: limestone, shale, lowland, mountain and rift sandstone, gneiss, schist, mountain granite, flow basalt and ash stone. There is also desert gravel, which falls as gravel does.
- Rock with a history. Beds of limestone, sandstone and shale lie on old gneiss and schist, are raised and folded where plates meet, and are pierced by granite from below. Volcanoes are built of lava and ash. Hard rock stands as cliffs, soft rock wears into gentle slopes, and what shows at the surface is what erosion has uncovered. Digging down passes through several rocks.
- Ores in the rocks they belong to, 40 blocks in all, with the drops and tools of vanilla's ores. Coal, for example, lies in limestone, sandstone and shale, and emerald in schist and granite. Coal, iron, copper, gold, lapis and emerald reach up into high mountains, while redstone and diamond stay deep.
- Quartz ore in the overworld, in gneiss, schist and granite above the level of the sea.
- Deepslate in the shale of great ranges, their foothills and old worn ranges, always under the surface.
- 192 building blocks made from the rocks. Every rock has stairs, a slab and a wall, smooth, polished and brick forms, and four chiseled blocks with carvings of its own, such as an ammonite in limestone or rope lava in basalt. Granite, gneiss and flow basalt also come cobbled. All of them can be made at the crafting table or the stonecutter, apart from smooth rock, which can be smelted or cut, and three of the four carvings, which need the stonecutter.
- Recipes that take these rocks where vanilla asks for its own stone, from stone tools and furnaces to pistons, repeaters, diorite and andesite. Vanilla's recipes stay as they are.
- A creative tab with every block of the mod.
- New pictures for vanilla's ores in stone and deepslate, to match the ones in Terramax's rocks. These show in every world, not only Terramax ones.

#### Caves

- Vanilla's caverns, tunnels and noodle caves under Terramax's ground. They are dry, also under the sea, with lava below y=-236. They open to the surface only on gentle ground away from water. Ravines and cave biomes such as lush caves are not in yet.

#### Making the land

- A loading screen that shows the land being made: a map from above on which mountains rise, rivers appear and biomes spread, with a line for each step and 70 tips.
- A safe pause. When a player flies, teleports, respawns or steps through a portal into land that is not made yet, the same screen comes up and says that they are safe. Nothing can hurt them until the land is there. A world played alone pauses as a whole. On a server the others play on, and the screen has no map.
- Land is made ahead of players where they are heading, and around where a player in the Nether would come out, so that most travel never meets the pause.
- Finished ground and rivers are kept in the world, in the `terramax` folder of its dimension, so a restart does not make them again. A square of 2,048 blocks takes about 3 MB, and the folder grows with the world. It can be deleted at any time while the world is closed. Damaged files, and files from a build with other terrain code, are made again.
- With less than about 6 GB of memory, land is made one square at a time, which is slower but does not run out of memory as easily.

#### Commands and debugging

- `/terramax locate <biome> [radius] [step]` looks for a biome much farther out than `/locate biome`, which stops at 6,400 blocks: 64,000 by default and up to 10,000,000. In a Terramax world it gives up after at most 45 seconds and says how far it got. The server waits for it meanwhile.
- `/terramax probe [column]` compares generated chunks with the terrain model, and `/terramax time <column>` times a square of new chunks. Both are for development. All three commands need the permission that `/locate` needs.
- A section for the F3 screen, `terramax:place`, with the climate, landform, rock, ground cover, water and nearest river at the player's place. It can be switched on in the debug options, in worlds the game runs itself.

#### Project

- Three modules: `core` holds all the terrain maths and does not depend on Minecraft, `mod` is the Fabric mod, and `sim` is a desktop simulator that draws the same terrain as maps, cross sections and measurements (`./gradlew :sim:viewer`).
- Builds against Fabric Loader 0.20.1 and Fabric API 0.170.0+26.3, on Java 25.
- A contributing guide, and issue forms for bugs and features.
- GitHub Actions workflows that build every push and publish a release for each version tag.

### Known issues

- In rare places the water of a river stands a few blocks above lower ground beside it, mostly at falls and where a side river joins.
- Two small streams can cross without joining. The checks below found this twice.
- Small lakes can have straight sides and square corners.
- Badlands lie on plain sand and rock, without their layers of terracotta.
- Snow can fall on cool meadows without settling.
- `/locate biome` and `/terramax locate` find beaches and other coasts only on land that has been made already.
- Minecraft warns that a new Terramax world uses experimental settings.

### Results

The project has no automated tests. The build passes on Linux with Java 25.

The terrain was checked in three worlds, seeds 1, 3 and 5:

- 160,000 columns came out the same whatever order they were asked for in.
- 12,032 rivers that two neighbouring areas both work out were identical in each pair.
- No river rises on its way down, and 2 pairs of rivers cross without joining, both in seed 5.
- No water stood above dry ground beside it at the three places looked at, one in each world, with about 109,000 columns of river between them.
- The first land at a new place took 42 seconds on a 12-core processor, and the next two squares 11 seconds.

[Unreleased]: https://github.com/verycareful/Terramax/compare/0.1.1.1...HEAD
[0.1.1.1]: https://github.com/verycareful/Terramax/releases/tag/0.1.1.1
[0.1.1.0]: https://github.com/verycareful/Terramax/releases/tag/0.1.1.0
[0.1.0.0]: https://github.com/verycareful/Terramax/releases/tag/0.1.0.0
