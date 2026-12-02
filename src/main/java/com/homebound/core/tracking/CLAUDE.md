# core/tracking/

Turns the player's per-tick position into saved data: breadcrumbs (FR-01) and explored chunks (FR-06).

## Rules
- Called every client tick (20/s), so keep the common path cheap: return early when nothing changed
  (same spot / same chunk). No allocation on the no-change path.
- Return `true` only when the data actually changed; the platform layer uses it to schedule the 30 s save.
- Trackers receive plain values (dimension id, doubles). The platform layer is responsible for only
  calling them once the player has really been placed by the server (see `ClientEvents.isSettled`).
- Settings come in as `IntSupplier`s and are read on each call, so config changes apply live.
- Distances are horizontal only (x/z). Moving up or down never creates a breadcrumb.
