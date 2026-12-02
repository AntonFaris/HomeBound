# Tests — Spec (58 tests, all must pass)

| Class | Tests | Covers |
|---|---|---|
| `NavSessionTest` | 14 | World Origin created once and never moved; Home created then moved, not duplicated; stale flag after respawn (distance and dimension); locked pins can't be renamed or deleted but can be recolored; "Saved Pin N" names, trimming, rename/delete of custom pins; search by dimension and case-insensitive name; suggested name/color advance; routes only to pins in the same dimension; start/cancel and deleting the destination ends the route; more than 10 blocks off route reroutes from the player (other dimensions ignored); within 3 blocks of the pin (and 4 up/down) arrives and ends the route; a started route is saved and resumes after rejoining from the player's position, only in the pin's dimension; a saved route to a deleted pin is forgotten; turning guidance off ends the route and blocks new ones |
| `GuidancePolicyTest` | 1 | Global switch; deny list matches whole names ignoring case and spaces |
| `ScaleTest` | 3 | 200 pins + 2000 breadcrumbs + 40,000 explored chunks: routing to 100 pins (each < 1 s); everything survives save + reload; 1000 searches < 1 s |
| `ui.PaletteContrastTest` | 3 | WCAG math; every text color ≥ 4.5:1 on every surface it is drawn on; markers (trail, pins, player arrow, map route, HUD arrow) ≥ 4.5:1 via edge or body |
| `route.TrailRouterTest` | 7 | No trail → straight line; follows an L-shaped trail and simplifies it; goes straight when the trail is a huge detour; crossing trails join; trails at different heights don't; 2000-breadcrumb trail plans in < 1 s; simplification keeps ends and corners |
| `route.RouteFollowerTest` | 7 | Remaining distance and upcoming right turn; off-route distance counted; no turn after the last corner; look-ahead wraps corners; progress never goes backwards; left/right/straight angles; HUD bearing matches Minecraft yaw |
| `BreadcrumbTrackerTest` | 5 | A checkpoint every 10 blocks; standing still or moving vertically adds nothing; cap drops the oldest and keeps the head as a segment start; dimension change and teleport start segments; `breakSegment()` |
| `ExplorationTrackerTest` | 4 | `ChunkKey` packing and negative block → chunk conversion; circle of explored chunks; only updates on entering a new chunk; dimensions are separate |
| `MapViewportTest` | 5 | Center mapping; east = right, south = down; zoom keeps the cursor point fixed; zoom clamped; panning follows the mouse |
| `NavDataStoreTest` | 9 | Full round trip of every pin field and the saved route destination; explored chunks round trip and one-line number lists (pin names untouched); missing file → empty; corrupt file → quarantined and `.bak` used; non-object file → fresh; broken/duplicate entries skipped with a `.corrupt` copy; `pins` not a list; clean load makes no copy; no `.tmp` left behind |

Not covered (needs the game): everything in `platform/` and `platform/ui/`, and the FPS part of NFR-01.
