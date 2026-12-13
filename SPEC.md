# HomeBound — Product Spec

Source: System Requirements Specification V2 (Group 12).
This file records the requirements, the decisions made where the SRS was unclear, and what is built.

## Purpose
A client-side Minecraft Java Edition add-on that helps players find their way back: an explored-terrain map,
automatic World Origin and Home / Respawn pins, custom pins, and (Phase 3) live on-screen directions.
For survival, hardcore and peaceful players, and safe for multiplayer hosts (no cheats, nothing server-side).

## Decisions (resolved with the user)
| Question | Decision |
|---|---|
| Stack | Forge 47.4.1, Minecraft 1.20.1, Java 17, official mappings |
| v1 scope | Built phase by phase; each phase is reviewed before the next |
| Dimensions | Every pin, breadcrumb and explored chunk is tagged with its dimension. The map shows the current dimension; the pin list also lists other dimensions' pins (greyed, below). Cross-dimension routes go through **portals the player has used** (recorded automatically, both directions, one hop: Overworld ↔ Nether / End). No 8:1 coordinate math: the real portal positions are used |
| Pathfinding (Phase 3) | **Follow the player's breadcrumbs.** The client only has terrain for nearby chunks, so a block-level terrain route can't reach far pins. A* over the breadcrumb trail (ground the player has walked is walkable), with straight off-trail legs where the trail doesn't help; straight line if there's no trail. (Replaces the earlier "surface grid" plan). **Near the player** (129 × 129 blocks of loaded terrain) legs that can't be walked straight are bent around lava, fire, cactus, cliffs (> 1 up / > 3 down) and water (swim only if going around costs 3× more) with a grid A* |
| Route persistence | The destination pin of the active route is saved (`activeRoute`). After rejoining, a new route is planned from where the player is once they are in the pin's dimension ("Route resumed" toast). Cancelling, arriving or deleting the pin forgets it |
| Reroute / arrival (Phase 4) | Off route = more than 10 blocks (horizontal) from the route; a new route is planned from the player on that tick with a toast. Arrival = within 3 blocks (horizontal) **and** 4 blocks up/down of the pin; route ends with a toast. The "Off route" toast shows at most every 5 s (rerouting itself is never delayed). Within 16 blocks of a pin more than 4 blocks above/below, the HUD says "Pin is N blocks below/above you" |
| Contrast (Phase 4) | WCAG 4.5:1 for text; a marker passes if its edge or body reaches 4.5:1 on each background. Checked by a unit test over the real `Palette` |
| Host toggle FR-12 (Phase 4) | Client config file (`guidance.enabled` + `guidance.disabledWorlds`: world folder names / server addresses), no server mod. When off: Route greyed out with a note on the map card, no HUD, a toast after joining |
| Map look | Vanilla map style: explored ground is painted block by block with the map item's own colors and shading on map parchment; vanilla map markers for the player and pins (banner in the pin's dye color, red pointer for World Origin, house for Home). Pin list, dialog and route card use the grey vanilla panel and item icons; toasts look like advancement toasts. The route is a navigation app style blue line with a navy edge (map and world), and the HUD is a green directions banner |
| Unscoped WF-02 controls | Included: zoom +/-, drag to pan, recenter, pin list with search |
| Breadcrumb cap | 2000 per dimension (configurable). When full, the oldest half is simplified to its corners first (4-block tolerance); only if that isn't enough is the oldest dropped |
| In-world pin markers | Beam in the pin's color + facing label "Name · N blocks" for pins within 128 blocks (configurable); both show through blocks. Hidden while directions are off |
| Respawn points set by command | Not detected, on purpose: `/spawnpoint` is an admin/cheat tool and HomeBound only tracks what the player does in normal play |
| Settings | In-game Settings screen (map toolbar, or Mods → HomeBound → Config) edits `homebound-client.toml` live |
| Explored area | Chunks within 4 chunks (circle) of the player (configurable) |
| Corrupt save file | Skip broken entries and keep a `.corrupt-<time>` copy; if unreadable, quarantine it and load `.bak` |
| Broken bed / anchor | Home pin kept but marked `stale` when the player respawns > 16 blocks from it or in another dimension |
| Keybind | `M`, rebindable under Controls → HomeBound |

## Requirements status
| ID | Priority | Requirement | Status |
|---|---|---|---|
| FR-01 | Must | Track position; breadcrumb every 10 blocks | Done (Phase 1) |
| FR-02 | Must | Auto World Origin pin; Home / Respawn pin on bed/anchor | Done (Phase 1) |
| FR-03 | Must | Custom pins: drop on explored ground or current position, name (default "Saved Pin N"), 8 dye colors (banners), select as destination | Done (Phase 2 + 3) |
| FR-04 | Must | Walkable route with total distance; straight-line fallback | Done (Phase 3), along breadcrumbs; terrain-aware near the player and through used portals (later fixes) |
| FR-05 | Must | Live HUD: arrow, distance, next turn, ground route line | Done (Phase 3) |
| FR-06 | Must | Map overlay (M): explored terrain block by block, parchment where unexplored, trail, player + heading, pins | Done (Phase 2) |
| FR-07 | Must | Same behavior in survival, hardcore, peaceful | Done (nothing depends on game mode) |
| FR-08 | Should | Reroute when > 10 blocks off path (< 1 s, toast); arrival within 3 blocks ("Destination Reached") | Done (Phase 4): rerouted on the same tick (≤ 50 ms) |
| FR-09 | Should | Rename / recolor / delete custom pins; Origin and Home can't be deleted (no Delete button) | Done (Phase 2) |
| FR-10 | Must | Cancel route in one click, HUD clears within 1 s | Done (Phase 3): "Cancel Route" on the map card, clears on the next frame |
| FR-11 | Must | Save every pin change immediately to nav_data.json; reload on join | Done (Phase 1) |
| FR-12 | Could | Host config disables guidance, shows notice | Done (Phase 4), see Decisions |
| NFR-01 | Must | Route/HUD updates < 1 s; ≤ 5 FPS impact | Route planning ~30 ms for 2000 breadcrumbs; HUD updates 20×/s. In game (software rendering, F3): 8.7 fps with no route, 8.0 with a route, under 1 fps apart |
| NFR-02 | Must | Local data only; no game/server changes; no cheats | Done |
| NFR-03 | Must | 100% of pins reload after restart or crash | Done (atomic writes + `.bak`) |
| NFR-04 | Should | Map opens on demand 100% of the time | Done |
| NFR-05 | Must | Open map → pick pin → start route in ≤ 3 clicks / 10 s | Done: M, then click pin (1) → Route (2) → Start (3) |
| NFR-06 | Could | ≤ 2 files to change per Minecraft version update | Partly: Minecraft code isolated in `platform/` |
| NFR-07 | Could | Text and markers ≥ 4.5:1 contrast | Done (Phase 4): `PaletteContrastTest`; trail, route, footer, HUD and dialog colors adjusted to pass. The in-world route line is checked over pure white and black (navy edge + blue body) and has a faint see-through copy |
| NFR-08 | Should | ≥ 100 pins, large maps, routing < 1 s | Done (Phase 4): `ScaleTest` with 200 pins, 2000 breadcrumbs, 40,000 explored chunks; slowest route well under 1 s; the map only draws visible chunks |

## Phases
1. **Core, storage, tracking** — done.
2. **Map overlay and pin management** — done.
3. **Pathfinding and live HUD** — done: breadcrumb routes, route
   card with Route / Start / Cancel Route (WF-04), HUD (WF-05), in-world route line.
4. **Rerouting, arrival, host config, contrast and scale checks** — done.
5. **Vanilla look and in-game fixes** — done and tested in game (survival, peaceful, hardcore): map rebuilt on
   vanilla map colors, parchment and markers; panels, toasts and HUD from vanilla textures; route line put on
   the real ground (it used to float or sink); pins dropped on the map get the ground height instead of the
   treetops; beacon beams over pins; locked pins show no Delete button.
6. **Route line and directions banner** — done and tested in game: the route is one smooth blue line with
   rounded corners and ramps instead of stair steps, on the map and in the world; the HUD is a green
   directions banner with a big turn arrow.

## Data file: `nav_data.json` (schema version 1)
Location: `saves/<world>/homebound/nav_data.json` (singleplayer / LAN host) or
`<game dir>/homebound/servers/<address>/nav_data.json` (multiplayer). Siblings: `.bak` (previous save),
`.tmp` (during a write), `.corrupt-<time>` (recovery copies).
```json
{
  "version": 1,
  "nextPinNumber": 2,
  "activeRoute": "uuid of the destination pin (only while routing)",
  "pins": [
    { "id": "uuid", "type": "WORLD_ORIGIN | HOME_RESPAWN | CUSTOM", "name": "World Origin",
      "dimension": "minecraft:overworld", "x": -48, "y": 79, "z": 64,
      "color": "#FF42D4F4", "createdAt": 1796175152692, "stale": false }
  ],
  "breadcrumbs": { "minecraft:overworld": [ [-58, 76, 71, 1], [-59, 68, 81, 0] ] },
  "explored":    { "minecraft:overworld": [ [-4, 4], [-3, 4] ] },
  "portals": [ { "from": "minecraft:overworld", "fx": 100, "fy": 64, "fz": -5,
                 "to": "minecraft:the_nether", "tx": 12, "ty": 70, "tz": -1 } ]
}
```
Breadcrumb = `[x, y, z, segmentStart]`; explored = `[chunkX, chunkZ]` (older files may add a color, which is ignored). A newer `version` is refused, not overwritten.

The map picture is in `map.dat` next to it (gzipped binary, see `core/storage/SPEC.md`).

## Out of scope
Bedrock / console / mobile editions; teleporting; any change to game mechanics; anything server-side.

## Still undefined (decide before the phase that needs it)
- Creative / adventure / spectator behavior (currently works the same as survival).
- Turn-by-turn thresholds: chosen as 35° (see `core/route/SPEC.md`); confirm in play-testing.
- Performance baseline hardware and maximum explored area for NFR-01 / NFR-08.
