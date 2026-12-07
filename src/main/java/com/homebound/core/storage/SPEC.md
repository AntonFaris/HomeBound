# core/storage — Spec

## `NavDataCodec`
- `toJson(NavData)` → pretty-printed JSON (format in the root `SPEC.md`), with integer lists such as
  `[x, y, z, 1]` and `[cx, cz]` on one line. Colors are written as `"#AARRGGBB"`.
- `fromJson(String json, Consumer<String> onSkipped)` → `NavData`.
  - Throws `JsonParseException` only if the text isn't JSON, the root isn't an object, `version` is
    invalid, or `version` is newer than `SCHEMA_VERSION`.
  - Otherwise loads entry by entry. Skips and reports: pins with missing/invalid fields or unknown type;
    duplicate pin ids; a second WORLD_ORIGIN or HOME_RESPAWN; malformed breadcrumbs or explored chunks;
    sections of the wrong type; an invalid `nextPinNumber` or `activeRoute`.
  - Explored chunks are `[cx, cz]`. Older files may have a third number (a chunk color); it's ignored.
  - `portals` is an optional list of `{from, fx, fy, fz, to, tx, ty, tz}` objects; broken entries are skipped
    like pins.
  - `activeRoute` (pin id string) is optional and only written while a route is active; files without it
    load fine, so the schema version stays 1.
  - Missing optional fields: `createdAt` → 0, `stale` → false, breadcrumb flag → 0.

## `NavDataStore` (one per world session)
Files next to `nav_data.json`: `.tmp`, `.bak`, `.corrupt-<epoch ms>`.

| Method | Behavior |
|---|---|
| `load()` | Never throws. Main file unreadable → renamed to `.corrupt-*`, then `.bak` is tried, then empty data. If entries were skipped, the file still loads and an untouched copy is kept as `.corrupt-*` |
| `saveAsync(data)` | Serializes now, writes on the IO thread. If the executor is shut down, writes inline |
| `saveSync(data)` | Waits (up to 10 s) for this and all earlier saves to reach disk |
| `close()` | Stops the IO thread after queued saves finish (up to 10 s) |

Write sequence: create folders → write `.tmp` → copy current file to `.bak` → atomic move `.tmp` → file.
A write failure is logged once (until the next success); data stays in memory and the next save retries.

## `MapTileStore`
`map.dat` next to nav_data.json: gzipped binary (magic, version 1, then per dimension the painted chunks with 256
color bytes and 256 heights). Same atomic write + `.bak` as nav_data.json; the tiles are copied on the game thread
and compressed/written on the `HomeBound-MapIO` thread. A broken file falls back to `.bak`, then to a blank map
(only the map picture is lost; pins and the trail are in nav_data.json).
