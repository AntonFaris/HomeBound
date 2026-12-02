# platform — Spec

## `ClientEvents`
Registered once by `init(modBus)`: itself and `RouteLineRenderer` on the Forge game bus;
`KeyBindings::onRegister` and the `route_hud` overlay (`RouteHud::render`, above all others) on the mod bus.
`ClientEvents.session()` gives the HUD and route line the current session (null outside a world).

| Event | Behavior |
|---|---|
| `ClientPlayerNetworkEvent.LoggingIn` | Close any old session; resolve the data path; load; create `NavSession` whose save callback is `store.saveAsync`. Logs `HomeBound data: <path> (<n> pins)`. On failure: log, navigation disabled for that world |
| `ClientPlayerNetworkEvent.LoggingOut` | Save synchronously, stop the IO thread, drop the session |
| `TickEvent.ClientTickEvent` (END) | 1) Each M press opens `MapScreen` if no screen is open. 2) Once settled: create World Origin if needed, feed breadcrumb + exploration trackers, update the active route's guidance (only in the route's dimension), run a pending respawn check. 3) Save breadcrumbs/explored at most every 30 s if they changed |
| `ClientPlayerNetworkEvent.Clone` | Respawn or dimension change: break the trail segment, reset the settle timer; if the old player was dead, schedule the Home stale check |
| `PlayerInteractEvent.RightClickBlock` (client side, local player) | Pass bed / respawn-anchor clicks to `SpawnPointDetector` |
| `ClientChatReceivedEvent` (system messages) | If it confirms a respawn point, `upsertHome` at the remembered block |

**World Origin:** taken from the client level's spawn point. While it still reads exactly 0, 0, 0 it is
treated as "not sent yet" and retried each tick; after 60 s (1200 ticks) it is accepted as is.

## `StorageLocator`
- Singleplayer / LAN host: `<world folder>/homebound/nav_data.json`.
- Multiplayer: `<gameDir>/homebound/servers/<address>/nav_data.json`. The address is lowercased, anything
  outside `a–z 0–9 . _ -` becomes `_`, and leading dots become `_`. No address → `unknown`.

## `SpawnPointDetector`
Remembers the last bed (normalized to the **head** block) or respawn anchor the player right-clicked.
A system message with translation key `block.minecraft.set_spawn` within 100 game ticks of that click
confirms it as the new respawn point. The memory is cleared after a match, on expiry, and on login.
Known gap: `/spawnpoint` and other command-set spawns are not detected.

## `RouteLineRenderer` (FR-05 ground route line)
On `RenderLevelStageEvent` stage `AFTER_TRANSLUCENT_BLOCKS`, while a route is active in the current dimension:
- Draws the route as magenta (`#E0218A`) world lines, split into ≤ 2-block pieces.
- Only pieces within 96 blocks (horizontal) of the player are drawn.
- Each piece end snaps to the `MOTION_BLOCKING` ground height when the chunk is loaded and that height is
  within 4 blocks of the route's own height (so it doesn't jump onto treetops or cave ceilings); then +0.15.
- Depth-tested: terrain in front hides the line.

## `KeyBindings`
`OPEN_MAP`: translation key `key.homebound.open_map`, default `M`, category `key.categories.homebound`,
conflict context IN_GAME. Rebindable in Controls.
