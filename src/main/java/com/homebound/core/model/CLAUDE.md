# core/model/

Plain data classes. No logic beyond small helpers.

## Rules
- No Minecraft/Forge imports (same as all of `core/`).
- `Pin` is mutable on purpose (rename/recolor/move in place), but only `NavSession` may call its setters.
- Adding or renaming a field means updating `storage/NavDataCodec` (write **and** read, tolerant of the
  field being missing in old files), the format in the root `SPEC.md`, and the round-trip test.
  Don't rename JSON keys of existing fields: old save files must keep loading.
- Colors are opaque ARGB ints (`0xFFRRGGBB`). Keep exactly 8 swatches in `PinColors.SWATCHES` (FR-03).
- Chunk coordinates are stored as `long` via `ChunkKey.pack`; always use `ChunkKey.ofBlock` to convert
  block → chunk (it handles negatives correctly; plain `/ 16` does not).
- The `*OrEmpty` accessors on `NavData` never create entries; use them for reading (UI, rendering).
  `breadcrumbs(dim)` / `explored(dim)` create the entry and are for writing.
