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

**Route toasts (FR-08)** via `NoticeToast`: "Off route: rerouting / New route from where you are" (pink
stripe) when `updateRoute` returns `REROUTED`, at most once every 5 s (`REROUTE_TOAST_INTERVAL_MS`);
"Route resumed / <pin name>" after rejoining; "You have arrived / <pin name>" (pin-colored stripe) on `ARRIVED`.

**Guidance setting (FR-12):** `GuidancePolicy.isAllowed(guidance.enabled, guidance.disabledWorlds, worldKey)`.
When it is off, a "Directions are off here / Set in homebound-client.toml" toast shows once, 1 s after
joining, and again whenever the setting turns off while playing (any active route ends).

**World Origin:** taken from the client level's spawn point. While it still reads exactly 0, 0, 0 it is
treated as "not sent yet" and retried each tick; after 60 s (1200 ticks) it is accepted as is.

`registerConfigScreen(context)` (called from `HomeBound`) puts `SettingsScreen` behind the Mods-list Config
button. `ClientEvents.worldKey()` gives the settings screen the current world key ("" outside a world).
Each settled tick also runs `TerrainSampler` when `map.terrainColors` is on (marks tracking data dirty).

**Portal trips (fix #11):** every settled tick remembers the player's dimension and block position. When the next
settled position is in another dimension and the player didn't die in between, `session.recordPortal(old, new)`
runs (log: `HomeBound remembered a portal: ...`). `NEXT_LEG` from `updateRoute` shows the toast
"Through the portal: on to / <pin name>". A cross-dimension `/tp` also counts as a trip (known gap).
At login the session gets a `TerrainScanner` as its terrain source.

## `TerrainScanner` (fix #10)
`around(dim, center)`: null unless `dim` is the loaded level. Otherwise a 129 × 129 `TerrainGrid` around `center`;
for every column in a loaded chunk it scans down from the `MOTION_BLOCKING` height (at most 48 blocks):
lava, fire, campfires, cactus, magma, powder snow, sweet berry bushes, wither roses → BLOCKED; water → WATER;
leaves and blocks with no collision (grass, flowers, air) are looked through; the first solid block → GROUND,
standing height = its y + 1. Runs only when a route is planned (Route button, reroute, resume, next leg).

## `TerrainSampler`
Each tick, colors up to 4 explored chunks within the explore radius that are loaded and have no color yet.
A chunk's color = average `MapColor.col` of the top block (`MOTION_BLOCKING` height − 1) at 16 points
(offsets 2, 6, 10, 14 on each axis); blocks with `MapColor.NONE` are skipped. Colors are stored raw in
`NavData.chunkColors` and lightened only when drawn (`MapShading`). Chunks explored before this feature get a
color when the player is near them again.

## `PinMarkerRenderer`
On `AFTER_TRANSLUCENT_BLOCKS`, if `markers.enabled`, directions are allowed (FR-12) and F1 isn't hiding the GUI:
for every pin in the current dimension within `markers.range` blocks (horizontal):
- A 48-block vertical beam from the pin up, in the pin's color: faint with no depth test (shows through
  blocks), then solid and depth-tested. Uses `RouteLineRenderer.pass`.
- A label "Name · N blocks" 2.5 blocks above the pin, facing the camera, white on `Palette.LABEL_BG`, drawn
  see-through. It grows with distance (up to ×6) so far pins stay readable.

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

## `RouteLineRenderer` (FR-05 ground route line)
On `RenderLevelStageEvent` stage `AFTER_TRANSLUCENT_BLOCKS`, while a route is active in the current dimension:
- Draws the route as world lines split into ≤ 2-block pieces, in three passes (immediate mode with the
  vanilla lines shader, so width and depth test can be set):
  1. a faint pink copy (alpha `0x55`, width 2) with **no depth test**: the route shows through hills and walls;
  2. a dark edge (black, alpha `0xB0`, width 7), depth-tested, not writing depth;
  3. the bright pink line (`Palette.ROUTE`, `#FF4FA8`, width 3.5), depth-tested.
  Render state (depth, blend, cull, line width) is restored afterwards.
- Only pieces within 96 blocks (horizontal) of the player are drawn.
- Each piece end snaps to the `MOTION_BLOCKING` ground height when the chunk is loaded and that height is
  within 4 blocks of the route's own height (so it doesn't jump onto treetops or cave ceilings); then +0.15.
- Terrain in front hides the bright line and edge, but the faint copy stays visible.

## `KeyBindings`
`OPEN_MAP`: translation key `key.homebound.open_map`, default `M`, category `key.categories.homebound`,
conflict context IN_GAME. Rebindable in Controls.
