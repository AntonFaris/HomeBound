# com.homebound — Spec

## `HomeBound.java`
- Declares the mod: id `homebound`, shared `LOGGER`.
- On a **client**: registers the client config (`HomeBoundConfig.SPEC`, type CLIENT →
  `config/homebound-client.toml`) and calls `ClientEvents.init(modEventBus)`.
- On a **dedicated server**: loads, logs `HomeBound loaded`, and does nothing else. The server doesn't need
  the mod (`displayTest="IGNORE_ALL_VERSION"` in `mods.toml`).
- Always logs `HomeBound loaded` once at startup.

## Subfolders
| Folder | Role |
|---|---|
| `config/` | Client settings |
| `core/` | Pure-Java logic and data (no Minecraft imports) |
| `platform/` | Forge event wiring, keybinds, storage location, spawn detection |
| `platform/ui/` | Map screen and pin dialog |
