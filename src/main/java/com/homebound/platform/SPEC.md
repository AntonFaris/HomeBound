# platform — Spec

## `ClientEvents`
Registered once by `init(modBus)`: itself, `RouteLineRenderer` and `PinMarkerRenderer` on the Forge game bus;
`KeyBindings::onRegister` and the `route_hud` overlay (`RouteHud::render`, above all others) on the mod bus.
`ClientEvents.session()` gives the HUD and route line the current session (null outside a world).

| Event | Behavior |
|---|---|
| `ClientPlayerNetworkEvent.LoggingIn` | Close any old session; resolve the data path; load; create `NavSession` whose save callback is `store.saveAsync`; work out the world key and apply the FR-12 guidance setting. Logs `HomeBound data: <path> (<n> pins), world key "<key>", guidance on/off`. On failure: log, navigation disabled for that world |
| `ClientPlayerNetworkEvent.LoggingOut` | Save synchronously, stop the IO thread, drop the session |
| `TickEvent.ClientTickEvent` (END) | 1) Each M press opens `MapScreen` if no screen is open. 2) Re-check the FR-12 guidance setting. 3) Once settled: create World Origin if needed, feed breadcrumb + exploration trackers, `session.updateRoute(...)` (toast on reroute / arrival), or `session.resumeRoute(...)` when no route is active (toast "Route resumed"), run a pending respawn check. 4) Save breadcrumbs/explored at most every 30 s if they changed |
| `ClientPlayerNetworkEvent.Clone` | Respawn or dimension change: break the trail segment, reset the settle timer; if the old player was dead, schedule the Home stale check |
| `PlayerInteractEvent.RightClickBlock` (client side, local player) | Pass bed / respawn-anchor clicks to `SpawnPointDetector` |
| `ClientChatReceivedEvent` (system messages) | If it confirms a respawn point, `upsertHome` at the remembered block |

**Route toasts (FR-08)** via `NoticeToast` (drawn like a vanilla advancement toast with an item icon):
"Off route: rerouting / New route from here" (compass) when `updateRoute` returns `REROUTED`, at most once every
5 s (`REROUTE_TOAST_INTERVAL_MS`); "Route resumed / <pin name>" after rejoining; "Destination Reached / <pin name>"
(the pin's item) on `ARRIVED`.

**Guidance setting (FR-12):** `GuidancePolicy.isAllowed(guidance.enabled, guidance.disabledWorlds, worldKey)`.
When it is off, a "Directions are off here / Turned off in settings" toast (barrier icon) shows once, 1 s after
joining, and again whenever the setting turns off while playing (any active route ends).

**World Origin:** taken from the client level's spawn point. While it still reads exactly 0, 0, 0 it is
treated as "not sent yet" and retried each tick; after 60 s (1200 ticks) it is accepted as is.

`registerConfigScreen(context)` (called from `HomeBound`) puts `SettingsScreen` behind the Mods-list Config
button. `ClientEvents.worldKey()` gives the settings screen the current world key ("" outside a world).
Each settled tick also runs `ChunkPainter` (see below). The painted map is saved to `map.dat` with the 30 s
tracking save and on logout (`MapTileStore`).

**Portal trips:** every settled tick remembers the player's dimension and block position. When the next
settled position is in another dimension and the player didn't die in between, `session.recordPortal(old, new)`
runs (log: `HomeBound remembered a portal: ...`). `NEXT_LEG` from `updateRoute` shows the toast
"Through the portal: on to / <pin name>". A cross-dimension `/tp` also counts as a trip (known gap).
At login the session gets a `TerrainScanner` as its terrain source.

## `TerrainScanner`
`around(dim, center)`: null unless `dim` is the loaded level. Otherwise a 129 × 129 `TerrainGrid` around `center`;
for every column in a loaded chunk it scans down from the `MOTION_BLOCKING` height (under a roof: from the
player's height + 3), at most 48 blocks:
lava, fire, campfires, cactus, magma, powder snow, sweet berry bushes, wither roses → BLOCKED; water → WATER;
leaves and blocks with no collision (grass, flowers, air) are looked through; the first solid block → GROUND,
standing height = its y + 1. Runs only when a route is planned (Route button, reroute, resume, next leg).

## `Ground`
Ground height for a block column. `surface(...)` scans down from `MOTION_BLOCKING` through leaves, logs and
blocks without collision (water counts as ground). `near(..., refY)` finds a floor near a height (caves, the
Nether). `at(...)` picks between them; `isUnderground(...)` is true under a roof or more than 4 blocks below
the surface. Used by the route line, pins dropped on the map and `ChunkPainter`.

## `map/ChunkPainter`, `map/MapTextures`, `map/PinLook`
`ChunkPainter.tick(...)` paints up to 2 never-painted explored chunks near the player per tick (closest first)
and repaints one more in a sweep around the player. Painting follows the vanilla map item: the top block with a
map color per column (`WORLD_SURFACE`), shaded by height against the column to the north, water shaded by depth;
under a roof it maps the floor at the player's height. Each column also keeps `Ground.surface` for pins.
`MapTextures` keeps one 128 x 128 `DynamicTexture` per 8 x 8 chunk region, re-uploaded when `MapTiles.stamp`
changes, at most 512 (least recently drawn freed). `PinLook`: World Origin = compass item / red pointer marker,
Home = bed (respawn anchor outside the overworld) / house marker, custom pins = banner item / banner marker in the
pin's dye color.

## `PinMarkerRenderer`
On `AFTER_TRANSLUCENT_BLOCKS`, if `markers.enabled`, directions are allowed (FR-12) and F1 isn't hiding the GUI:
for every pin in the current dimension within `markers.range` blocks (horizontal, more than 2 away):
- A vanilla beacon beam (`BeaconRenderer.renderBeaconBeam`), 256 blocks tall, in the pin's dye color. Stale pins
  get no beam.
- A name tag "Name · N blocks" 2.2 blocks above the pin, drawn with no depth test so it stays solid white even
  behind blocks (a depth-tested pass split the tag wherever a block edge crossed it). The dark box is drawn
  first and the text second, because `Font` puts its own box on top of the letters. It grows with distance (up to
  x6) so far pins stay readable.

## `RouteLineRenderer`
Rebuilt on the client tick (when the route changes, the player moves 2+ blocks, or every 10 ticks). The route's
corners are rounded first (`Smoothing.chaikin`, 3 passes), then points every half block within 80 blocks are
put on the ground with `Ground.at` (surface under the sky, a floor near the route's height otherwise). Heights
are averaged over 3 points each side so a one block step becomes a short ramp, but never drop below the ground
right next to a point (no clipping into block corners); +0.08 lift.
Drawn on `AFTER_TRANSLUCENT_BLOCKS` as one ribbon like a navigation app line: a navy edge (`ROUTE_CASING`,
half width 0.42) under a blue body (`ROUTE`, half width 0.29). Each point's sideways direction is taken from both
neighbours, so neighbouring pieces share edges and the line has no gaps or overlaps at bends. A see-through copy
of the body (no depth test) shows where terrain hides the line; it fades in from 4 to 12 blocks from the camera
(up to alpha `0x58`) so it never covers the screen near the player's feet.

## `StorageLocator`
- Singleplayer / LAN host: `<world folder>/homebound/nav_data.json`.
- Multiplayer: `<gameDir>/homebound/servers/<address>/nav_data.json`. The address is lowercased, anything
  outside `a–z 0–9 . _ -` becomes `_`, and leading dots become `_`. No address → `unknown`.

`worldKey(mc)` (FR-12): the singleplayer world's folder name (e.g. `New World`), or the server address
exactly as typed in the server list (trimmed). Empty if unknown.

## `SpawnPointDetector`
Remembers the last bed (normalized to the **head** block) or respawn anchor the player right-clicked.
A system message with translation key `block.minecraft.set_spawn` within 100 game ticks of that click
confirms it as the new respawn point. The memory is cleared after a match, on expiry, and on login.
Known gap: `/spawnpoint` and other command-set spawns are not detected.

## `KeyBindings`
`OPEN_MAP`: translation key `key.homebound.open_map`, default `M`, category `key.categories.homebound`,
conflict context IN_GAME. Rebindable in Controls.
