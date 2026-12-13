# core/route — Spec

## `Point`, `Route`, `Guidance`
- `Point(x, y, z)`: block coordinates; `distanceTo` is horizontal.
- `Route(pinId, dimension, points, length, usesTrail)`: at least 2 points (start = player position when
  planned, end = centre of the pin's block). `length` = horizontal length of the polyline.
  `usesTrail = false` means the straight-line fallback. `viaPortal = true` (fix #11): the route ends at a portal
  because the pin is in another dimension (`toPortal()`; the 5-argument constructor means false).
- `Guidance(remaining, target, turn, turnDistance, offRoute)`: what the HUD shows. `turn` is `LEFT`, `RIGHT`
  or null. `offRoute` = horizontal distance from the player to the route (used for rerouting, FR-08).

## `TrailRouter.plan(pinId, dim, trail, start, goal)` (FR-04)
A* over a graph of the dimension's breadcrumbs (block centres):
| Edge | Cost |
|---|---|
| Consecutive breadcrumbs in the same segment | distance |
| Breadcrumbs within `LINK_RADIUS` 12 blocks and `LINK_MAX_DY` 3 blocks of height (crossing trails) | distance |
| Start → any breadcrumb, start → goal, any breadcrumb → goal (off-trail straight legs) | distance × `OFF_TRAIL_PENALTY` 2 |

- The cheapest route wins: the trail when it's not much of a detour, straight legs otherwise.
- No breadcrumbs → straight line, `usesTrail = false`.
- The result is simplified (Ramer–Douglas–Peucker, `SIMPLIFY_TOLERANCE` 3 blocks); start and goal kept.
- Off-trail legs ignore terrain (they are the straight-line fallback the SRS allows).
- Performance: a 2000-breadcrumb trail plans in ~30 ms (NFR-01 budget is 1 s).

## `RouteFollower` (FR-05)
`update(playerX, playerZ)` → `Guidance`, also kept as `latest()`.
- Finds the closest point on the route, searching up to 12 segments ahead of the current one.
  Progress never moves backwards.
- `remaining` = distance from the player to that point + the rest of the route.
- `target` = the point `LOOK_AHEAD` (8) blocks further along the route, or the end.
- Next turn = the first waypoint ahead whose change of direction is ≥ `TURN_THRESHOLD_DEGREES` (35°);
  `turnDistance` is measured along the route.
- `relativeBearing(yaw, from, to)`: degrees to rotate a "straight ahead" arrow to point at `to`;
  positive = clockwise (target on the player's right). Range (−180, 180].

## `TerrainGrid`, `TerrainSource` (fix #10)
`TerrainGrid(minX, minZ, size)`: one cell per block column with a standing height and a kind: `UNKNOWN`
(not read; treated as flat and walkable), `GROUND`, `WATER` (swimmable, costs ×3), `BLOCKED` (never entered).
`TerrainSource.around(dim, center)` returns one (or null); the platform implements it.

## `TerrainRefiner.refine(route, grid)` (fix #10)
For every leg, the part inside the grid (2-cell margin, Liang–Barsky clipping) is checked for a straight walk:
no BLOCKED or WATER column, no step more than `MAX_UP` 1 up or `MAX_DOWN` 3 down. If it can't be walked:
- 8-way A* over the grid (no corner cutting past obstacles; diagonal √2; water ×3; +0.5 per step up;
  octile heuristic; at most 40,000 expansions). The leg's end cells may be blocked (pin on magma, etc.).
- The path is smoothed: from each kept cell, jump to the furthest cell still walkable in a straight line
  (water allowed only where the A* path itself swims).
- Legs that already walk straight, have no known terrain, or have no way around stay unchanged; if nothing
  changed the same `Route` object is returned. Heights come from the grid (unknown → the leg's average).

## `Smoothing`
`chaikin(points, passes)`: Chaikin corner cutting for drawing only (the in-world line). Each pass swaps every
inner corner for points at 1/4 and 3/4 of its two segments; the first and last points never move; routes with
two points or fewer come back unchanged. Guidance and rerouting keep using the route's own points.
