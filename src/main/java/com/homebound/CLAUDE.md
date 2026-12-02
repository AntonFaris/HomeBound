# com.homebound (mod entry)

Only `HomeBound.java` lives here: the `@Mod` class Forge constructs at startup.

## Rules
- Keep this class tiny. It only registers things; no game logic.
- Client-only setup goes inside `if (FMLEnvironment.dist == Dist.CLIENT)`. Referencing client classes
  (anything under `platform/`) outside that branch can crash a dedicated server that has the mod installed.
- The constructor takes `FMLJavaModLoadingContext` (constructor injection, supported in 47.4.1).
  It extends `ModLoadingContext`, so use `context.registerConfig(...)` and `context.getModEventBus()`.
- `MODID` must match `mod_id` in `gradle.properties` and `META-INF/mods.toml`.
- Mod-bus events (registration, e.g. keybinds) go through `ClientEvents.init(modBus)`;
  game events go on `MinecraftForge.EVENT_BUS` inside `ClientEvents`.
