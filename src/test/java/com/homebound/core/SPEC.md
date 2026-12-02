# Tests — Spec (46 tests, all must pass)

| Class | Tests | Covers |
|---|---|---|
| `NavSessionTest` | 9 | World Origin created once and never moved; Home created then moved, not duplicated; stale flag after respawn (distance and dimension); locked pins can't be renamed or deleted but can be recolored; "Saved Pin N" names, trimming, rename/delete of custom pins; search by dimension and case-insensitive name; suggested name/color advance; routes only to pins in the same dimension; start/cancel and deleting the destination ends the route |
| `route.TrailRouterTest` | 7 | No trail → straight line; follows an L-shaped trail and simplifies it; goes straight when the trail is a huge detour; crossing trails join; trails at different heights don't; 2000-breadcrumb trail plans in < 1 s; simplification keeps ends and corners |
| `route.RouteFollowerTest` | 7 | Remaining distance and upcoming right turn; off-route distance counted; no turn after the last corner; look-ahead wraps corners; progress never goes backwards; left/right/straight angles; HUD bearing matches Minecraft yaw |
| `BreadcrumbTrackerTest` | 5 | A checkpoint every 10 blocks; standing still or moving vertically adds nothing; cap drops the oldest and keeps the head as a segment start; dimension change and teleport start segments; `breakSegment()` |
| `ExplorationTrackerTest` | 4 | `ChunkKey` packing and negative block → chunk conversion; circle of explored chunks; only updates on entering a new chunk; dimensions are separate |
| `MapViewportTest` | 5 | Center mapping; east = right, south = down; zoom keeps the cursor point fixed; zoom clamped; panning follows the mouse |
| `NavDataStoreTest` | 9 | Full round trip of every pin field; explored chunks round trip and one-line number lists (pin names untouched); missing file → empty; corrupt file → quarantined and `.bak` used; non-object file → fresh; broken/duplicate entries skipped with a `.corrupt` copy; `pins` not a list; clean load makes no copy; no `.tmp` left behind |

Not covered (needs the game): everything in `platform/` and `platform/ui/`.
