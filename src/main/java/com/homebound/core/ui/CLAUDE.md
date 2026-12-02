# core/ui/

Colors for every screen, the HUD and toasts (`Palette`), and the WCAG contrast math (`Contrast`). Pure Java,
so `PaletteContrastTest` can check the real colors without Minecraft (NFR-07).

## Rules
- Screens use `Palette` constants; don't hard-code ARGB colors in `platform/ui` (pin colors come from the pin).
- After changing or adding a color, add the pair it's drawn on to `PaletteContrastTest` and run `./gradlew test`.
  Text needs 4.5:1. A marker passes if its dark edge **or** its bright body reaches 4.5:1 on each background.
- Translucent backgrounds are checked with `Contrast.over(...)` on every surface they can sit on
  (map ground for map panels; pure white and pure black for anything drawn over the game world).
