# Tests — Spec (30 tests, all must pass)

| Class | Tests | Covers |
|---|---|---|
| `NavSessionTest` | 7 | World Origin created once and never moved; Home created then moved, not duplicated; stale flag after respawn (distance and dimension); locked pins can't be renamed or deleted but can be recolored; "Saved Pin N" names, trimming, rename/delete of custom pins; search by dimension and case-insensitive name; suggested name/color advance |
| `BreadcrumbTrackerTest` | 5 | A checkpoint every 10 blocks; standing still or moving vertically adds nothing; cap drops the oldest and keeps the head as a segment start; dimension change and teleport start segments; `breakSegment()` |
| `ExplorationTrackerTest` | 4 | `ChunkKey` packing and negative block → chunk conversion; circle of explored chunks; only updates on entering a new chunk; dimensions are separate |
| `MapViewportTest` | 5 | Center mapping; east = right, south = down; zoom keeps the cursor point fixed; zoom clamped; panning follows the mouse |
| `NavDataStoreTest` | 9 | Full round trip of every pin field; explored chunks round trip and one-line number lists (pin names untouched); missing file → empty; corrupt file → quarantined and `.bak` used; non-object file → fresh; broken/duplicate entries skipped with a `.corrupt` copy; `pins` not a list; clean load makes no copy; no `.tmp` left behind |

Not covered (needs the game): everything in `platform/` and `platform/ui/`.
