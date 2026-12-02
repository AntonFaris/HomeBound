<div align="center">

# 🧭 HomeBound

**Map, pins and live directions, so you can always find your way home.**

![Minecraft](https://img.shields.io/badge/Minecraft-1.20.1-62B47A?style=for-the-badge)
![Forge](https://img.shields.io/badge/Forge-47.4.1-E04E14?style=for-the-badge)
![Java](https://img.shields.io/badge/Java-17-007396?style=for-the-badge)
![Side](https://img.shields.io/badge/Side-Client_only-8A2BE2?style=for-the-badge)

A client-side navigation mod for Minecraft Java Edition. HomeBound remembers where you've been, lets you
pin the places that matter, and guides you back to them with an on-screen arrow and a line on the ground.

No server mod, no cheats, no teleporting. It works in singleplayer and on any server.

</div>

---

## ✨ Features

| | Feature | What it does |
|---|---|---|
| 🗺️ | **Explored map** | Press <kbd>M</kbd> for a full-screen map of everywhere you've been, colored by terrain, with your breadcrumb trail and facing arrow. Drag to pan, scroll to zoom. |
| 📍 | **Automatic pins** | **World Origin** is saved when you first join. **Home / Respawn** follows the last bed or respawn anchor you set, and is flagged if it stops working. |
| 🏷️ | **Your own pins** | Right-click explored ground or press **Pin Here**. Name them, choose one of 8 colors, search them, edit or delete them. |
| 🧭 | **Live directions** | Pick a pin and press **Route**, then **Start**. A HUD arrow, the distance left and the next turn ("Turn right in 24 blocks") appear at the top of the screen. |
| 〰️ | **Route on the ground** | A bright line with a dark edge shows the way in the world, and a faint copy stays visible through hills. |
| 👣 | **Follows your trail** | Routes prefer ground you've already walked, and bend around lava, cactus, cliffs and lakes near you. |
| 🌀 | **Through portals** | Pins in the Nether or the End are reached through portals you've used before. |
| 🔁 | **Rerouting and arrival** | Wander off and a new route is planned. Reach the pin and you get an "arrived" toast. Routes come back when you rejoin. |
| 💡 | **Pin beacons** | A light beam and a name label float over nearby pins. |
| ⚙️ | **Settings** | Change everything in game (map → **Settings**, or **Mods → HomeBound → Config**), including turning directions off for a world. |

## 🎮 Controls

| Action | How |
|---|---|
| Open / close the map | <kbd>M</kbd> (rebindable under *Controls → HomeBound*) |
| Pan / zoom | Drag / scroll, or the <kbd>-</kbd> <kbd>+</kbd> buttons |
| New pin | Right-click explored ground, or **Pin Here** |
| Route to a pin | Click the pin → **Route** → **Start** (3 clicks) |
| Stop directions | Open the map → **Cancel Route** |
| Hide the HUD and markers | <kbd>F1</kbd> |

## 📦 Installing

1. Install **Minecraft Forge 47.x** for **Minecraft 1.20.1**.
2. Put the HomeBound `.jar` in your `.minecraft/mods` folder.
3. Start the game and press <kbd>M</kbd> in a world.

Only you need the mod. Servers don't, and it never sends anything to them.

## 🔧 Settings

Everything is in **Settings** in game, or in `config/homebound-client.toml`:

| Setting | Default | |
|---|---|---|
| Directions | On | Routes, HUD, ground line and pin markers |
| Directions in this world | On | Turns directions off for one world or server only |
| Pin markers / range | On / 128 blocks | Beams and labels over nearby pins |
| Terrain colors | On | Color the map by terrain, or plain tan |
| Explored area | 4 chunks | How much around you counts as explored |
| Breadcrumb spacing | 10 blocks | Distance between trail checkpoints |

## 💾 Your data

Everything stays on your computer, in one file per world:

- **Singleplayer:** `saves/<world>/homebound/nav_data.json`
- **Multiplayer:** `homebound/servers/<server address>/nav_data.json`

Saves are crash-safe: the file is written to a temp file and then swapped in, and a `.bak` copy of the previous save
is kept. If the file gets damaged, the readable parts are loaded and a copy of the damaged file is kept.

## 🛠️ Building from source

Needs **JDK 17**. Open the folder in IntelliJ IDEA and it imports as a Gradle project.

```bash
./gradlew runClient   # play with the mod in a dev client
./gradlew test        # run the unit tests
./gradlew build       # jar in build/libs/
```

### How it's organised

```mermaid
flowchart LR
    Forge[Minecraft / Forge events] --> P[platform<br/>events, rendering, screens]
    P --> C[core<br/>pure Java, unit-tested]
    C --> S[(nav_data.json)]
    C --> R[route planning<br/>trail A* · terrain · portals]
```

- **`core/`** has all the logic: pins, trail, map math, route planning and storage. It has no Minecraft code,
  so it's covered by fast unit tests.
- **`platform/`** connects it to the game: events, the map and settings screens, the HUD, and drawing in the world.
- Each folder has a `SPEC.md` (what it must do) and a `CLAUDE.md` (how to work there). Requirements and
  design decisions are in [`SPEC.md`](SPEC.md).

## 👥 Team

Made by **Anton Faris** and **Mohamed Youssef** for CSCI 380, Group 12.

<sub>Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.</sub>
