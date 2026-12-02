# core — Spec

## `NavSession`
The navigation state for the world/server the player is currently in. Created on login, dropped on logout.

Constructor: `NavSession(NavData data, IntSupplier breadcrumbSpacing, IntSupplier breadcrumbCap,
IntSupplier exploreRadius, Runnable onPinsChanged)`. Owns a `BreadcrumbTracker` and an `ExplorationTracker`.

| Method | Behavior |
|---|---|
| `ensureWorldOrigin(x, y, z)` | Creates the WORLD_ORIGIN pin ("World Origin", overworld, cyan) at index 0 if none exists. Never moves it. Returns true if created |
| `upsertHome(dim, x, y, z)` | Creates HOME_RESPAWN ("Home / Respawn", orange) after the origin, or moves the existing one and clears `stale`. Never duplicates |
| `checkHomeAfterRespawn(dim, x, z)` | Marks Home `stale` if the player respawned > 16 blocks from it (horizontal) or in another dimension; clears it otherwise. Saves only if the flag changed |
| `addCustomPin(name, dim, x, y, z, color)` | Blank/whitespace name → `suggestedName()`; otherwise trimmed. Increments `nextPinNumber` |
| `renamePin(id, name)` | Custom pins only; blank names rejected. Returns false if not allowed |
| `recolorPin(id, color)` | Any pin, including locked ones |
| `removePin(id)` | Custom pins only. Returns false for locked or unknown pins |
| `pins()` | All pins, unmodifiable list |
| `pinsIn(dim)` | Pins in one dimension, saved order (Origin, Home first) |
| `searchPins(dim, query)` | `pinsIn` filtered by case-insensitive "name contains"; blank query matches all |
| `find(type)` / `findById(id)` | Lookups |
| `suggestedName()` | `"Saved Pin " + nextPinNumber` |
| `suggestedColor()` | Cycles through the 8 swatches by `nextPinNumber` |

Every successful pin change calls `onPinsChanged` exactly once. Breadcrumb/exploration changes do not
(the platform layer saves those on a 30 s debounce).

## Constants
`OVERWORLD = "minecraft:overworld"`, `WORLD_ORIGIN_NAME`, `HOME_RESPAWN_NAME`, `HOME_RESPAWN_RADIUS = 16`.

## Subfolders
`model/` data classes · `storage/` nav_data.json · `tracking/` breadcrumbs and exploration · `map/` viewport math.
