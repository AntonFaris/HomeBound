# core/storage/

Reading and writing `nav_data.json`. Reliability here is a Must requirement (NFR-03): never lose pins.

## Rules
- **Never make loading stricter.** A bad entry is skipped and reported through `onSkipped`; only a file that
  isn't JSON, isn't an object, or has a newer `version` is rejected as a whole. New sections must follow
  the same pattern (check type, try/catch per entry, report what was skipped).
- Writes must stay atomic: write `.tmp`, copy the old file to `.bak`, then `ATOMIC_MOVE` into place
  (with a fallback when atomic move isn't supported). Don't write the real file directly.
- JSON is built on the calling (game) thread; only file IO runs on the single `HomeBound-IO` thread, so
  saves happen in order. Don't serialize on the IO thread (the data isn't thread-safe).
- `compactNumberLists` puts pretty-printed integer lists on one line. It only matches lists that start
  with a line break, so it can never change text inside a pin name. Keep that guarantee if you touch it.
- Changing the format: bump `NavData.SCHEMA_VERSION` only for incompatible changes, keep reading old
  files, update the format in the root `SPEC.md`, and add a test in `NavDataStoreTest`.
