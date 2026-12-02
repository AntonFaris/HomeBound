# Tests: com.homebound.core

JUnit 5 unit tests for everything under `src/main/java/com/homebound/core/`. Run with `./gradlew test`;
results are in `build/test-results/test/*.xml`.

## Rules
- Test only `core/` code. Tests must not need Minecraft running (no `net.minecraft` / `net.minecraftforge`).
- Test packages mirror the code: `core/route/*` is tested in `src/test/java/com/homebound/core/route/`.
- One test class per core class or area, named `<Thing>Test`. Test names describe the behavior
  (`oneBrokenPinIsSkippedAndTheRestAreKept`), not the method.
- Use `@TempDir` for any file IO; never write into `run/` or the project folder.
- Close `NavDataStore` in try-with-resources so the IO thread finishes before assertions on files.
- Prefer `getLast()`/`removeFirst()` over `peekLast()`/`pollFirst()` in assertions so the IDE doesn't flag
  possible nulls; avoid `throws Exception` on tests that don't throw.
- Keep the suite fast (no sleeps, no real-time waits). Timing checks (`ScaleTest`, the 2000-crumb router test)
  use generous limits so a slow machine doesn't fail them.
- A new behavior in `core/` gets a test here in the same change, and the count in `SPEC.md` is updated.
