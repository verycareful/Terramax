# Terramax
[![Java](https://img.shields.io/badge/Java-25+-ED8B00?style=flat-square&logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Minecraft](https://img.shields.io/badge/Minecraft-26.3-62B47A?style=flat-square&logo=minecraft&logoColor=white)](https://www.minecraft.net/)
[![Fabric Loader](https://img.shields.io/badge/Fabric%20Loader-0.20.1-DBD0B4?style=flat-square)](https://fabricmc.net/)
[![Fabric API](https://img.shields.io/badge/Fabric%20API-0.170.0%2B26.3-DBD0B4?style=flat-square)](https://github.com/FabricMC/fabric)
[![Fabric Loom](https://img.shields.io/badge/Fabric%20Loom-1.20.2-DBD0B4?style=flat-square)](https://github.com/FabricMC/fabric-loom)
[![Gradle](https://img.shields.io/badge/Gradle-9.9.4-02303A?style=flat-square&logo=gradle&logoColor=white)](https://gradle.org/)
[![Version](https://img.shields.io/badge/version-0.1.0.0.4-blue?style=flat-square)](gradle.properties)
[![License: AGPL-3.0](https://img.shields.io/badge/License-AGPL--3.0--only-blue?style=flat-square)](LICENSE.txt)
[![Status: Early Development](https://img.shields.io/badge/Status-Early%20Development-orange?style=flat-square)](.)

<!-- Plain badges, no shields.io logo yet: Fabric Loader, Fabric API, Fabric Loom. Swap each for a logo badge if one appears. -->

A Fabric mod for Minecraft **26.3** that generates worlds from a simulated tectonic plate model, then places grounded, earthlike biomes on the terrain it produces.

Terramax does not use Minecraft's default world generator. It ships its own world type, selectable at world creation. Vanilla worlds are untouched.

> **Status: early development, playable.** Terrain, rivers and lakes, biomes, rocks and ores are in. Structures such as villages and strongholds do not generate in Terramax worlds yet, so the End cannot be reached in survival.

> **Worlds made with a version below 1.0.0.0 are not carried forward.** Any 0.x update may change the terrain, so new chunks may not line up with the ones you already have. Stay on the version a world was made with, or start a new world after updating.

## What it does

Terrain begins with tectonic plates: centres scattered by Poisson disk sampling, cells resolved as a Voronoi diagram, and relief driven by what happens at the boundaries between them. Convergent boundaries raise mountains, divergent boundaries open rifts, transform boundaries shear flat. Domain warping is applied before every plate lookup so the result reads as coastline rather than as polygons.

Plate centres sit roughly 40,000 blocks apart, the largest plates are about 100,000 blocks across, and the dimension runs from y=-256 to y=2032. Together those give continental proportions and real alpine relief, at the cost of a chunk generator that has to be careful about what it evaluates.

Biomes are then placed by landform, warmth and rain on the finished ground rather than from vanilla's climate noise. This matters because a biome cannot control its own terrain shape in Minecraft: landforms like fjords, highlands and foothills are terrain features, not climate niches, and no amount of temperature and humidity tuning will produce them.

## Installing

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) 0.20.1 or newer for Minecraft 26.3.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) for 26.3 and the Terramax jar from the [releases page](https://github.com/verycareful/Terramax/releases) into the `mods` folder.
3. Give Minecraft 8 GB of memory in the launcher (`-Xmx8G`). With less than about 6 GB, new ground takes longer to make.
4. Create a new world and pick the Terramax world type.

Creating a world can take more than a minute, because the ground around the start is eroded first.

## Compatibility

- Mods that improve performance without touching world generation generally work.
- Mods that change how chunks are generated may clash with Terramax.
- Mods that draw distant land from the seed may not show Terramax's land.

## Building

Requires **JDK 25 or newer**. Minecraft 26.3 runs on Java 25, and the build targets `release 25`.
The mod for Minecraft 1.12.2, which is not in a release yet, also needs a **JDK 8**. Gradle finds it by itself once it is installed.

```
./gradlew build                  # produce the jars
./gradlew :mod-26.3:runDatagen   # regenerate data under src/main/generated
./gradlew :mod-26.3:runClient    # launch the game with the mod
./gradlew :mod-1.12.2:runClient  # the same for Minecraft 1.12.2
```

If `JAVA_HOME` points at an older JDK, override it for the invocation rather than changing it globally:

```
JAVA_HOME=/path/to/jdk-25 ./gradlew build
```

## Development notes

`/terramax locate <biome> [radius] [step]` searches far beyond vanilla's `/locate biome`, which hardcodes a 6400-block limit. That limit is unusable at Terramax's scales.

Minecraft 26.x uses calendar versioning (1.21.11 was the last release of the old scheme) and Mojang-derived mappings. **Yarn no longer exists past 1.21.11**, so code written against 1.21 needs every Minecraft symbol re-resolved, not merely recompiled.

## Lineage

Terramax succeeds [`realworld`](https://github.com/verycareful/realworld), which enlarged vanilla's Large Biomes preset to 16x by overriding its noise parameters. That approach is not carried forward: overriding vanilla's generator can only rescale what vanilla already produces, and Terramax replaces it outright.

## License

Copyright © 2026 Sricharan Suresh (github.com/verycareful)

Terramax is licensed under the **[GNU Affero General Public License v3.0](https://www.gnu.org/licenses/agpl-3.0.html)**, version 3 only.
You may use, study, modify and redistribute it, including commercially. If you
distribute it or a modified version, you must do so under the same licence,
provide the source, keep the copyright and licence notices and state your
changes. If you run a modified version and let others use it over a network, for
example on a Minecraft server, you must offer them its source too. There is no
warranty.

An [additional permission](LICENSE_EXCEPTION.txt) allows you to share Terramax
combined with Minecraft.

Version 0.1.0.0 was released under the Apache License 2.0 and stays available
under it.

See the [LICENSE.txt](LICENSE.txt) file for the full license text.
