# Changelog

All notable changes to Terramax are documented here.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project uses plain [semantic versioning](https://semver.org/spec/v2.0.0.html). Fabric resolves mod dependencies with semver, so version strings stay in `MAJOR.MINOR.PATCH` form.

## [Unreleased]

Version `0.1.0` is in development. Nothing has been released yet, and the mod is not playable.

### Added

- Fabric mod scaffold targeting Minecraft 26.3, Fabric Loader 0.20.1, Fabric API 0.170.0+26.3, on Java 25.
- `terramax:steppe` biome: cold, dry, open grassland. Tall grass only, with no trees, flowers, or extra vegetation. Precipitation disabled so it reads as arid rather than merely cold. Horses and rabbits are the only passive spawns.
- Datagen pipeline emitting biome definitions to `src/main/generated`.
- `/terramax locate <biome> [radius] [step]`, a biome search that reaches far beyond vanilla's `/locate biome`. Vanilla hardcodes `MAX_BIOME_SEARCH_RADIUS = 6400` with no way to raise it, which is unusable at the scales Terramax targets. Defaults to 64000 blocks at step 64, and takes a radius up to 10,000,000.
- `terramax:tectonic` world type: tectonic plates, mountain ranges, collision plateaus, volcanic hotspots and rivers, from y=-256 to y=2032 with the sea at 63. The ground is rock under soil, sand and gravel, over a bedrock floor, with the steppe as its only biome.
- Mountains shaped by simulated erosion: rivers cut the ground while it rises, which leaves branching ridges and valleys that join. Each kind of range wears in its own way, and old ranges are lower and rounder than young ones. The ranges where continents collide are the steepest and the highest, up to about 1,800 blocks above the sea. High lakes sit in basins with raised rims.
- Rock with a history: beds of limestone, sandstone and shale lie on old gneiss and schist, are raised and folded where plates meet, and are pierced by granite from below. Volcanoes are built of lava and ash. Each rock has its own strength, so hard ones stand as cliffs and soft ones wear into gentle slopes, and what shows at the surface is what the erosion has uncovered. Mountains rise only as far as the crust under them can carry. The blocks show the rock from the surface down to the bedrock. Until the rocks have blocks of their own, coloured concrete stands in for them: light gray for limestone, gray for shale, yellow for sandstone, cyan for gneiss, green for schist, pink for granite, brown for lava and black for ash. The sandstone of rifts is Minecraft's own. Vanilla's scattered blobs of stone, dirt and gravel are left out, and ores stay, except inside sandstone.
- Loose ground: rock breaks up, slides downhill and settles. Rubble gathers under cliffs, soil fills hollows and gentle ground, and hard rock and the steepest faces stay bare. How much stays follows from slope, temperature and rain, so wet hillsides hold soil where desert ones are stripped. It shapes the ground, and soil and rubble lie on it as blocks.
- Ground cover that follows from what brought it there. Grass closes over soil where there is rain, and thins to coarse dirt in dry and cold country. About a fifth of the land or less is true desert, with sand in hollows and behind hills, sandstone under it, and a pale desert gravel, white terracotta for now, in clumps and streaks where the wind sweeps the ground. Waves shape the coasts: wide sand on open shores, gravel on steep ones, bare rock where cliffs meet the water, and mud in sheltered bays. The sea floor goes from sand to mud to clay with depth. Rivers that have cut into the ground show gravel beds. Worlds created before this keep their bare rock.
- Snow and ice that follow from temperature, snowfall, shelter and slope. High peaks are white, with bare rock on the faces too steep to hold snow and ice in the gullies between them. Snow lasts where it is colder than about -4 C, lower down where much falls, and thins out to single layers at its edge. Deep, sheltered hollows hold powder snow, which gives way underfoot. The polar sea is frozen, and water in warm country stays open at any height, where the game would freeze it from about y=160 up.
- Rivers and lakes that hold water at their own height above the sea. Rivers wind in wide loops on flat land and run straight where it is steep, from about 6 blocks wide to about 100 as they gather water, over gravel, sand or mud. They stand in level pools that step down one or a few blocks at a time, with waterfalls where the ground drops: the tallest found is about 110 blocks. Lakes and rivers freeze where it is cold enough.
- New worlds start on dry land beside mountains, with ground at least 400 blocks above the sea within 3,000 blocks. Creating a world takes well under a minute on a 12-core processor, most of it eroding the ground around the start. Loading one takes seconds.
- Ground is eroded in squares of 2,048 blocks the first time it is needed. The squares a player is heading for are eroded ahead of time, on a quarter of the processor, or half of it when they are needed soon, and then the ground around players. On a 12-core processor, flying at 33 blocks a second meets finished ground all the way. Much faster flight, or a teleport, can still arrive first and wait for several seconds to about a minute, depending on the processor. A player who flies into chunks that do not exist yet holds up the whole server until they do.
- Eroded ground is kept in the world, in `terramax/windows` inside the folder of its dimension, so a restart does not erode it again: new chunks on ground eroded before a restart took 4 seconds for 289 of them in place of 18. A square takes about 3 MB, some 3% of the chunks that fill it, and the folder grows with the world. It can be deleted at any time. Files that are damaged, or written by a build with other terrain code, are ignored and their ground is eroded again.
- Chunk generation skips the empty air above the ground, which makes a chunk about a tenth faster. The blocks are identical with and without it.
- Each world stores the version of the terrain it was created with, so that from 1.0.0.0 on a release can change the terrain without cutting through existing worlds.
- `/terramax probe [column]`, which compares the generated ground, its cover, its snow and ice and its rocks with the terrain model while the server keeps running, and `/terramax time <column>`, which times a square of new chunks in any world.
- GitHub Actions workflow building on Ubuntu with JDK 25.

### Notes

**Worlds made with a version below 1.0.0.0 are not carried forward.** Any 0.x update may change the terrain, so new chunks may not line up with the ones already there. Stay on the version a world was made with, or start a new world after updating.

Terramax does not use Minecraft's default world settings: it is a world type of its own, with terrain built and tuned in a standalone simulator. Vanilla worlds generate exactly as they do without the mod.

An earlier approach that layered custom biomes onto vanilla's generator was abandoned before release. It could not deliver most of the intended biome set: a biome cannot control its own terrain shape in Minecraft, so landforms such as fjords, highlands and foothills are not expressible as climate niches. None of that work reached a released version.
