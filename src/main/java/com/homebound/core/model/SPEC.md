# core/model — Spec

| Class | Contract |
|---|---|
| `PinType` | `WORLD_ORIGIN`, `HOME_RESPAWN`, `CUSTOM`. `isLocked()` is true for the first two |
| `Pin` | `id` (UUID string), `type`, `createdAt` are final. `name`, `dimension`, `x/y/z`, `color`, `stale` change via setters / `moveTo`. `Pin.create(...)` makes a new id and timestamp. All string fields are non-null |
| `PinColors` | 8 swatches: red `#E6194B`, green `#3CB44B`, yellow `#FFE119`, blue `#4363D8`, orange `#F58231`, purple `#911EB4`, cyan `#42D4F4`, magenta `#F032E6`. Defaults: World Origin = cyan, Home = orange |
| `Breadcrumb` | Record `(x, y, z, segmentStart)`. `segmentStart` = first point after a gap (login, dimension change, respawn, teleport); the trail is not drawn across it. `asSegmentStart()` returns a copy with the flag set |
| `ChunkKey` | `pack(cx, cz)` → long; `x(key)`, `z(key)` unpack; `ofBlock(coord)` = `floorDiv(floor(coord), 16)` |
| `NavData` | Everything saved for one world: `pins` (list, saved order), `breadcrumbs` (dimension → deque, oldest first), `explored` (dimension → set of chunk keys), `chunkColors` (dimension → chunk key → terrain RGB, optional per chunk), `portals` (list of `PortalLink`, newest last), `nextPinNumber` (≥ 1), `activeRoutePinId` (destination of the active route, or null). `SCHEMA_VERSION = 1` |

## NavData accessors
| Method | Creates entry? |
|---|---|
| `breadcrumbs(dim)`, `explored(dim)` | Yes (for writing) |
| `breadcrumbsOrEmpty(dim)`, `exploredOrEmpty(dim)`, `isExplored(dim, cx, cz)` | No (for reading) |

## `PortalLink` (fix #11)
`PortalLink(fromDimension, fromX, fromY, fromZ, toDimension, toX, toY, toZ)`: one portal trip, block positions.
`reversed()` swaps the ends (portals work both ways). `samePortalsAs(other)`: same two dimensions and both ends
within `SAME_PORTAL_DISTANCE` (16 blocks, horizontal), in either direction.
