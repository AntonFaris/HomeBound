# core/route/

Route planning along the player's breadcrumbs (FR-04) and turning a route into HUD guidance (FR-05).

## Rules
- Pure Java like the rest of `core/`: plain numbers in, records out. No Minecraft types.
- All distances are **horizontal** (x/z) via `Point.distanceTo` / `Point.distance`. `y` is carried only so
  the in-world line can be drawn at the right height.
- Directions use Minecraft's axes: x = east, z = south, yaw 0 faces south. Right turns and "target on your
  right" are **positive** angles. `RouteFollowerTest.relativeBearingMatchesMinecraftYaw` pins this down;
  keep it passing if you touch the math.
- `TrailRouter` must stay under the NFR-01 budget (< 1 s). The test with a 2000-breadcrumb trail takes
  ~30 ms; anything that adds per-node work over all nodes (beyond the start node's links) needs a re-check.
  Use the spatial grid for neighbour lookups, never an all-pairs loop.
- The A* heuristic must never overestimate (straight-line distance). Every edge costs at least its
  distance, so the off-trail penalty must stay ≥ 1.
- `TerrainRefiner` only ever bends legs inside the grid; it must never drop the start or the end point, and
  `TerrainRefinerTest.assertWalkable` is the check that every refined piece can really be walked.
- Route objects aren't saved, only the destination pin id (`NavData.activeRoutePinId`); after rejoining
  `NavSession.resumeRoute` plans a fresh route. Rerouting and arrival (FR-08) live in `NavSession.updateRoute`, using `Guidance.offRoute`.
