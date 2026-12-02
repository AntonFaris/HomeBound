# config — Spec

File: `config/homebound-client.toml` (client only).

| Section | Key | Default | Range | Used by | Meaning |
|---|---|---|---|---|---|
| `breadcrumbs` | `spacing` | 10 | 1–256 | `BreadcrumbTracker` | Horizontal blocks between breadcrumb checkpoints (FR-01) |
| `breadcrumbs` | `maxPerDimension` | 2000 | 50–100000 | `BreadcrumbTracker` | Checkpoints kept per dimension; oldest dropped first |
| `map` | `exploreRadius` | 4 | 1–16 | `ExplorationTracker` | Radius, in chunks, around the player that counts as explored (FR-06) |

Changes apply live: trackers read the value each time through a supplier.

## Planned
- Phase 4 (FR-12): `guidance.enabled` (global) and a deny list of world names / server addresses.
  When guidance is disabled, the HUD shows a "guidance disabled" notice instead of directions.
