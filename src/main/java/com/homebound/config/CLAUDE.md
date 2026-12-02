# config/

`HomeBoundConfig` is the Forge client config, written to `run/config/homebound-client.toml` in dev.

## Rules
- This is the only non-`platform` folder allowed to import Forge (`ForgeConfigSpec`).
- `core/` must never read config values directly. Pass them in as `IntSupplier` (see `NavSession`'s
  constructor) or plain values, so tests can use fixed values and a changed config takes effect without a restart.
- Values are only readable after Forge loads the config (from mod construction onward on the client).
  Reading `.get()` earlier throws `IllegalStateException`.
- Every new option needs `.comment(...)` and a sensible `defineInRange` range; add it to `SPEC.md`.
- Group options with `push("section")` / `pop()`. The toml warning "is not correct. Correcting" on first launch is normal.
- The FR-12 guidance switch is read by `ClientEvents` and decided by `core/GuidancePolicy`, so the matching
  logic stays testable.
