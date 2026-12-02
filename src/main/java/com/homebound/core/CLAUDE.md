# core/

Pure-Java heart of the mod. `NavSession` lives here; subfolders hold the data model, storage, trackers
and map math.

## Rules
- **No `net.minecraft.*` or `net.minecraftforge.*` imports anywhere under `core/`.** Allowed libraries:
  the JDK, Gson (`com.google.gson`) and SLF4J (`org.slf4j`), which Minecraft already ships.
  Check with: `grep -rn "import net\.minecraft\|import net\.minecraftforge" src/main/java/com/homebound/core`
  (must print nothing).
- **`NavSession` is the only way to change pins.** Each pin-changing method calls `onPinsChanged`, which
  saves immediately (FR-11). If you add a pin operation, add it here and call `onPinsChanged.run()` only
  when something actually changed.
- Locked pins (`PinType.isLocked()`: WORLD_ORIGIN, HOME_RESPAWN) can't be renamed or deleted; they can
  be recolored. Enforce this in `NavSession`, not just in the UI.
- Everything here runs on the game's main (render) thread. Don't add locking; don't touch data from
  other threads. Disk IO is the exception and lives only in `storage/NavDataStore`.
- Config values come in as `IntSupplier`s from the platform layer.
- Every behavior change needs a unit test in `src/test/java/com/homebound/core/`.
