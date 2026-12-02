# platform/

The only layer that talks to Minecraft and Forge. It turns game events into plain calls on `NavSession`
and its trackers. Client-only: nothing here may load on a dedicated server.

## Rules
- **Wrap every `@SubscribeEvent` body in `try/catch`** and log via `HomeBound.LOGGER`. A HomeBound bug must
  never crash the game or kick the player.
- Keep logic thin. If something can be decided with plain values, put it in `core/` and unit-test it there.
- Don't act until the player has been placed: right after login, respawn or a dimension change the client
  briefly holds the player at a placeholder position (often 0, 0, 0). Use `isSettled(...)`, which needs
  20 ticks since the reset, no "Loading terrain" screen, and a position that isn't exactly 0, 0, 0.
- The client can't see everything the server knows. There's no client event for "spawn point set" (hence
  `SpawnPointDetector`), and only the `MOTION_BLOCKING` and `WORLD_SURFACE` height maps exist client-side.
  Check with `javap` before relying on a server-side concept.
- Everything here runs on the render thread; Forge client events and screen callbacks are already there.
- None of this is covered by unit tests: after changes, tell the user exactly what to check in game.
- Multiplayer has no world folder on the client; data goes under `<gameDir>/homebound/servers/<address>/`.
