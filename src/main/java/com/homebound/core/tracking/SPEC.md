# core/tracking — Spec

## `BreadcrumbTracker` (FR-01)
`onPosition(dim, x, y, z)` → true if a checkpoint was added.
- The first call, a dimension change, `breakSegment()` (respawn), or a single-tick horizontal jump
  > `TELEPORT_DISTANCE` (64 blocks) makes the next checkpoint a segment start, logged immediately.
- Otherwise a checkpoint is added when the horizontal distance from the last checkpoint in that dimension
  is ≥ `spacing` (default 10, minimum 1).
- Checkpoints store block coordinates (`floor`).
- Each dimension keeps at most `cap` checkpoints (default 2000, minimum 1). When a new checkpoint goes over
  the cap, `TrailCompactor.compactOldestHalf` runs first; if the trail is still over the cap, the oldest are
  dropped and the new oldest point is marked as a segment start.

## `TrailCompactor`
`compactOldestHalf(trail)`: Ramer–Douglas–Peucker over the oldest half of the trail, one segment at a time.
A checkpoint is dropped only if it is within `TOLERANCE` (4 blocks) of the straight line between the
kept neighbours, sideways **and** up/down. Segment starts, segment ends and the last old checkpoint are always
kept. Does nothing for trails under 6 checkpoints. Straight walks shrink to their ends; zig-zags can't shrink.

## `ExplorationTracker` (FR-06)
`onPosition(dim, x, z)` → true if any chunk was newly marked explored.
- Does nothing unless the player's chunk, dimension, or the radius setting changed since the last call.
- Marks every chunk `(cx + dx, cz + dz)` with `dx² + dz² ≤ radius²` (a circle; radius default 4, minimum 0).
- Chunks are never un-explored. Dimensions are independent.
