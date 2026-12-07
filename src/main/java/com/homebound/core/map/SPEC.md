# core/map — Spec

## `MapViewport`
State: the map's screen rectangle (`setArea(left, top, right, bottom)`), the world point at its center
(`centerOn(x, z)`), and `zoom` in screen pixels per block.

| Method | Behavior |
|---|---|
| `toScreenX(worldX)` / `toScreenY(worldZ)` | `areaCenter + (world − center) × zoom` |
| `toWorldX(screenX)` / `toWorldZ(screenY)` | Exact inverse of the above |
| `contains(sx, sy)` | Inside the map rectangle (right/bottom exclusive) |
| `panBy(dx, dy)` | Content follows the mouse: the center moves by `−d / zoom` |
| `zoomAt(factor, sx, sy)` | Multiplies zoom, clamped to [`MIN_ZOOM` 0.125, `MAX_ZOOM` 8]; the world point under (sx, sy) stays under it |
| `zoomCentered(factor)` | `zoomAt` around the middle of the area (+/- buttons) |

Default zoom: 1 pixel per block. At minimum zoom a chunk is 2 px; at maximum a block is 8 px.

## `MapTiles`
Block-level map data, kept like a vanilla map item: per explored chunk 256 packed map color bytes
(`color id * 4 + brightness`, 0 = nothing) and 256 ground heights. Grouped for drawing into 8 x 8 chunk regions
(128 x 128 pixels). `put` ignores a repaint that changed nothing and otherwise bumps the region's `stamp`;
`height(dim, x, z)` gives the saved ground height or `NO_HEIGHT`. Saved by `storage/MapTileStore` to `map.dat`.
