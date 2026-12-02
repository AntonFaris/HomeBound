# core/route — Spec

## `Point`, `Route`, `Guidance`
- `Point(x, y, z)`: block coordinates; `distanceTo` is horizontal.
- `Route(pinId, dimension, points, length, usesTrail)`: at least 2 points (start = player position when
  planned, end = centre of the pin's block). `length` = horizontal length of the polyline.
  `usesTrail = false` means the straight-line fallback.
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
