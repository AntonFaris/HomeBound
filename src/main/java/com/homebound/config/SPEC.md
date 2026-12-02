# config — Spec

File: `config/homebound-client.toml` (client only).

| Section | Key | Default | Range | Used by | Meaning |
|---|---|---|---|---|---|
| `breadcrumbs` | `spacing` | 10 | 1–256 | `BreadcrumbTracker` | Horizontal blocks between breadcrumb checkpoints (FR-01) |
| `breadcrumbs` | `maxPerDimension` | 2000 | 50–100000 | `BreadcrumbTracker` | Checkpoints kept per dimension; oldest dropped first |
| `map` | `exploreRadius` | 4 | 1–16 | `ExplorationTracker` | Radius, in chunks, around the player that counts as explored (FR-06) |
| `map` | `terrainColors` | true | | `ClientEvents` (sampling), `MapScreen` | Color explored chunks by their terrain |
| `markers` | `enabled` | true | | `PinMarkerRenderer` | In-world beam + label over nearby pins |
| `markers` | `range` | 128 | 16–512 | `PinMarkerRenderer` | Pins closer than this (horizontal) get a marker |
| `guidance` | `enabled` | true | | `ClientEvents` → `GuidancePolicy` | FR-12: false turns routes, the HUD and the route line off everywhere. The map and pins still work |
| `guidance` | `disabledWorlds` | `[]` | strings | `ClientEvents` → `GuidancePolicy` | FR-12: worlds / servers where guidance is off: singleplayer world **folder name** or the server address as typed in the server list. Case doesn't matter |

All options except the deny list's text can also be changed in game: **Settings** on the map, or
Mods → HomeBound → Config (`platform/ui/SettingsScreen`). Changes apply live: trackers read the value each time through a supplier, and the guidance setting is
re-checked every tick (editing the file while playing takes effect when Forge reloads it).

Example:
```toml
[guidance]
    enabled = true
    disabledWorlds = ["Hardcore Run", "play.example.com"]
```
