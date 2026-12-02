# HomeBound — working notes for Claude

Client-side navigation mod for **Minecraft Java 1.20.1, Forge 47.4.1** (official Mojang mappings, Java 17).
CSCI 380, Group 12. Product requirements live in [SPEC.md](SPEC.md); every source folder has its own
`CLAUDE.md` (how to work there) and `SPEC.md` (what the code there must do).

## Commands (run from the project root; Windows, Git Bash or PowerShell)
| Task | Command |
|---|---|
| Build jar + run tests | `./gradlew build` (jar in `build/libs/`) |
| Unit tests only | `./gradlew test` (results in `build/test-results/test/*.xml`) |
| Dev client | `./gradlew runClient` (game folder is `run/`) |
| Dev server (multiplayer testing) | `./gradlew runServer` (set `online-mode=false` in `run/server.properties`) |

Strict compiler warnings without editing `build.gradle`: write an init script that adds
`options.compilerArgs += ['-Xlint:all', '-Xlint:-processing', '-Xlint:-serial']` to every `JavaCompile`
task, then run `./gradlew --init-script <script> build --rerun-tasks`. The target is **zero warnings**.

## Architecture (keep these boundaries)
```
com.homebound
├─ HomeBound            mod entry; client-only setup
├─ config/              Forge client config (homebound-client.toml)
├─ core/                PURE JAVA: no net.minecraft / net.minecraftforge imports, fully unit-tested
│  ├─ NavSession        the one place pins are changed (+ active route, reroute/arrival)
│  ├─ GuidancePolicy    FR-12: is guidance allowed in this world
│  ├─ model/            data classes
│  ├─ storage/          nav_data.json read/write
│  ├─ tracking/         breadcrumbs + explored chunks (+ trail compaction)
│  ├─ map/              map viewport math + terrain color shading
│  ├─ route/            breadcrumb route planning, terrain fitting near the player, HUD guidance
│  └─ ui/               Palette (all UI colors) + Contrast (NFR-07)
└─ platform/            everything that touches Minecraft/Forge (+ in-world route line, pin markers, terrain sampling/scanning)
   └─ ui/               screens (map, pin dialog, settings), the route HUD and toasts
```
- **`core` must never import Minecraft or Forge.** If logic needs game data, the platform layer passes
  plain values (dimension id strings, doubles, ints) in. This is what keeps it testable (NFR-06).
- **All pin changes go through `NavSession`.** It calls the save callback, so every pin change is saved
  immediately (FR-11). Never mutate a `Pin` from UI code directly.
- Breadcrumbs and explored chunks are saved on a 30 s debounce and on logout, not per change.
- Dimensions are plain id strings (`minecraft:overworld`, `minecraft:the_nether`, ...). The only cross-dimension
  logic is portal routing in `NavSession` (recorded `PortalLink`s); never convert coordinates 8:1.

## Rules
- Every Forge event handler wraps its body in `try/catch` and logs: a HomeBound bug must never crash the game.
- User-facing text goes in `src/main/resources/assets/homebound/lang/en_us.json` and is used via
  `Component.translatable(...)`. Don't hard-code English in screens (symbols like `+`/`-` are fine).
- The mod is client-only (`displayTest="IGNORE_ALL_VERSION"`). It sends no packets, has no commands, never
  teleports or changes game rules (NFR-02). Don't add anything server-side without asking.
- Verify Minecraft/Forge APIs before using them: `javap` against the mapped jar in
  `~/.gradle/caches/forge_gradle/minecraft_user_repo/net/minecraftforge/forge/1.20.1-47.4.1_mapped_official_1.20.1/`
  (convert paths with `cygpath -w` on Windows). 1.20.1 signatures differ from newer versions
  (e.g. `mouseScrolled(double, double, double)` has 3 args).
- Client-side data is limited: only `MOTION_BLOCKING` and `WORLD_SURFACE` height maps exist on the client;
  there is no client "spawn point set" event; the player sits at a placeholder position right after login/respawn.

## Verifying changes
1. `./gradlew build` passes with zero compiler warnings and all tests green.
2. Logic in `core/` gets a unit test in `src/test/java/com/homebound/core/`.
3. Anything in `platform/` can only be checked in game: tell the user exactly what to look for
   (log lines, `run/saves/<world>/homebound/nav_data.json`, what appears on screen). Say plainly that it is untested in game.
4. The IDE diagnostics tool only reports the file currently open in IntelliJ.

## Git
- **Never commit unless asked.** The user usually commits themselves; when asked for messages, give them, don't commit.
- `logs/` (Minecraft logs at the repo root), `build/`, `run/`, `.gradle/`, `.idea/` are git-ignored.
  Still prefer staging by path over `git add .`.
- The 11 Mend/CVE warnings on `build.gradle` line 131 (Netty, Guava, Log4j, ...) come from Minecraft/Forge
  itself, are not shipped in the mod jar, and must not be "fixed" by overriding versions.

## Keep docs current
When behavior changes, update the `SPEC.md` (and `CLAUDE.md` if a rule changes) in the affected folder and
the requirement status table in the root `SPEC.md`.
