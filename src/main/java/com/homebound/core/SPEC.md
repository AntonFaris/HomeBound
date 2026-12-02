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

### Routes (FR-04, FR-05, FR-10). Kept in memory only, never saved.
| Method | Behavior |
|---|---|
| `planRoute(pinId, dim, start)` | `TrailRouter` route over this dimension's breadcrumbs to the pin's block centre. Empty if the pin is missing, in another dimension, or guidance is off. Does not start it |
| `startRoute(route)` | Makes it the active route (replacing any other) and saves its destination (`activeRoutePinId`, saved immediately); returns its `RouteFollower`, or null (nothing started) while guidance is off |
| `resumeRoute(dim, player)` | After rejoining: if a destination is saved and no route is active, plans a new route from the player and starts it; returns the pin. Empty while in another dimension than the pin or guidance is off. Forgets a saved destination whose pin is gone |
| `updateRoute(dim, player)` | Called every tick (FR-05, FR-08). Outside the route's dimension → `NONE`. Destination pin gone → route cleared, `NONE`. Within `ARRIVAL_RADIUS` 3 blocks (horizontal) and `ARRIVAL_HEIGHT` 4 blocks (vertical) of the pin → route and saved destination cleared, `ARRIVED`. Rerouting keeps the saved destination. Otherwise refreshes the guidance; if the player is more than `OFF_ROUTE_DISTANCE` 10 blocks from the route, plans a new route from the player's position → `REROUTED` |
| `guidanceAllowed()` / `setGuidanceAllowed(b)` | FR-12 switch (default on). Turning it off cancels the active route (returns true if one was ended) |
| `cancelRoute()` | Clears the active route and the saved destination; true if one was active |
| `activeRoute()` | The active `RouteFollower`, or null |

Deleting the destination pin also clears the active route and the saved destination. Logging out keeps the
saved destination; `resumeRoute` brings the route back.

## Constants
`OVERWORLD = "minecraft:overworld"`, `WORLD_ORIGIN_NAME`, `HOME_RESPAWN_NAME`, `HOME_RESPAWN_RADIUS = 16`,
`ARRIVAL_RADIUS = 3`, `ARRIVAL_HEIGHT = 4`, `OFF_ROUTE_DISTANCE = 10`.

## `GuidancePolicy.isAllowed(enabled, disabledIn, worldKey)` (FR-12)
False if `enabled` is false, or if `worldKey` equals an entry of `disabledIn` ignoring case and surrounding
spaces (whole name only). The platform layer passes the config values and the world key in.

## Subfolders
`model/` data classes · `storage/` nav_data.json · `tracking/` breadcrumbs and exploration · `map/` viewport math ·
`route/` route planning and HUD guidance · `ui/` colors and the contrast check.
