# Regional weather for the Sundered Sea

The Paper plugins own in-game weather and events. The Fabric generator supplies the terrain. The [local Paper bundle](dist/UCUCraft-Regional-Weather-Paper.zip) contains both JARs, example configuration, tests to run in game and source patches. The dist directory is ignored by Git.

## Source and setup

- [Weather](../repos/ucucraft/ucucraft-weather/README.md) owns daily conditions, weather event schedules, seasonal effects, greenhouse growth, shore ice, disaster mechanics and the three Dynmap layers.
- [WorldEvents](../repos/ucucraft/ucucraft-worldevents/README.md) exposes the active Blight area for the map. A rectangle shows its outer bounds. Some chunks inside may be unaffected.
- [Workspace map](../repos/ucucraft/ucucraft-map/WORKSPACE_MAP.md) records the optional integrations. Natural Resources provides the authored climate raster. The map overlays require Dynmap on Paper.
- Build each plugin in its own checkout with JDK 25 and `sh gradlew build`. The JAR filenames retain the previous version numbers. Replace existing copies during a server stop. Keep existing YAML and merge selected settings from the bundle's defaults. An old global eruption entry is ignored.
- Run `/uw info` for the daily outlook, biome and sampled landmass ID. Use those IDs for named event schedules in events.yml. Unconfigured events keep their previous scheduler. Check the timers with `/uw event list`. Check an enclosed glass-roofed plot with `/uw temp`.

## Validation on 14 December 2026

Both plugins built locally. Weather passed 33 tests. WorldEvents has no automated test sources. A separate Paper 26.4 build 61 server loaded Weather with Natural Resources. Startup and reload worked without Dynmap. A test implementation of the Dynmap API received all three marker layers, movement updates, stale marker removals and shutdown cleanup. The probe recognized a greenhouse and rejected it when a wall was opened. In a controlled flat test area, temporary tsunami water drained and eruption runoff cooled while the original lava remained.

No production deployment was performed. The real Dynmap browser view, a running Blight, seasonal ice on the authored coast, multiplayer movement, damage balance and particle appearance still need in-game verification. See the [test protocol](../repos/ucucraft/ucucraft-weather/docs/TEST_PROTOCOL.md).
