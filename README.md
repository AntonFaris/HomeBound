# HomeBound

![Minecraft](https://img.shields.io/badge/Minecraft-1.20.1-62B47A)
![Forge](https://img.shields.io/badge/Forge-47.4.1-E04E14)
![Java](https://img.shields.io/badge/Java-17-007396)

A navigation mod for Minecraft Java Edition, made for CSCI 380 (Group 12). It remembers where you've been,
lets you pin the places that matter, and walks you back to them with an arrow on screen and a path on the ground.

It only runs on your game. Servers don't need it, it doesn't teleport you, and it doesn't change how the game plays.

## What it does

- **A real map.** Press <kbd>M</kbd> and you get a vanilla-style map of everything you've explored, drawn block by
  block with the same colors a map item uses, on map parchment. Your breadcrumb trail and the direction you're
  facing are on it. Drag to pan, scroll to zoom.
- **Pins you don't have to set.** World Origin is saved the first time you join a world. Home / Respawn follows the
  last bed or respawn anchor you used.
- **Your own pins.** Right-click the map or press **Pin Here**, give it a name and a banner color. Pins can be
  searched, renamed, recolored and deleted (World Origin and Home can't be deleted).
- **Directions.** Pick a pin, press **Set Route**, then **Start**. A box at the top of the screen shows an arrow,
  the blocks left and the next turn ("Turn right in 24 blocks"), and a red path with moving arrows is drawn on the
  ground. Routes follow ground you've already walked and go around lava, cliffs and water near you.
- **Rerouting.** Wander more than 10 blocks off the path and a new one is planned from where you are. Within
  3 blocks of the pin you get a "Destination Reached" toast and the route clears.
- **Beacons.** Pins near you get a beacon beam in their color and a name tag with the distance.
- **Portals.** Pins in another dimension are reached through a portal you've used before.

## Controls

| Action | How |
|---|---|
| Open / close the map | <kbd>M</kbd> (change it under Controls → HomeBound) |
| New pin | Right-click explored ground on the map, or **Pin Here** |
| Route to a pin | Click the pin → **Set Route** → **Start** |
| Stop directions | Open the map → **Cancel Route** |
| Settings | **Settings** on the map, or Mods → HomeBound → Config |

## Installing

1. Install Forge 47.x for Minecraft 1.20.1.
2. Put the HomeBound jar in `.minecraft/mods`.
3. Join a world and press <kbd>M</kbd>.

## Settings

All of these are in the in-game Settings screen and in `config/homebound-client.toml`.

| Setting | Default | |
|---|---|---|
| Directions | On | Routes, the HUD, the ground path and pin beacons |
| Directions in this world | On | Turns directions off for just this world or server |
| Pin markers / range | On / 128 blocks | Beacons and name tags over nearby pins |
| Explored area | 4 chunks | How far around you counts as explored |
| Breadcrumb spacing | 10 blocks | Distance between trail checkpoints |

## Where your data goes

Everything stays on your computer, next to the world:

- Singleplayer: `saves/<world>/homebound/nav_data.json` (pins, trail, explored chunks) and `map.dat` (the map picture)
- Multiplayer: `homebound/servers/<server address>/`

Each save goes to a temp file first and is then swapped in, and the previous version is kept as `.bak`, so a crash
can't wipe your pins.

## Building

You need JDK 17. IntelliJ opens the folder as a Gradle project.

```
./gradlew runClient   # play with the mod in a dev client
./gradlew test        # unit tests
./gradlew build       # the jar ends up in build/libs/
```

The code is split in two. `core/` has the logic (pins, trail, routing, saving, map data) with no Minecraft code in
it, which is what the unit tests cover. `platform/` is everything that talks to the game: events, screens, the HUD
and drawing in the world.

Made by Anton Faris and Mohamed Youssef.

<sub>Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.</sub>
