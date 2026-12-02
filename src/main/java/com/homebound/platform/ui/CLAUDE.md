# platform/ui/

Minecraft `Screen`s: the map (`MapScreen`) and the pin dialog (`PinEditScreen`).

## Rules
- **All text through the lang file**: `Component.translatable("screen.homebound...")`, keys in
  `src/main/resources/assets/homebound/lang/en_us.json`. Add the key there in the same change.
- **Change pins only through `NavSession`** (`addCustomPin`, `renamePin`, `recolorPin`, `removePin`).
  Never call `Pin` setters from a screen.
- Coordinates on screen use `MapViewport` (`core/map`). Don't duplicate world↔screen math here.
- Use the 1.20.1 API: `render(GuiGraphics, int, int, float)`, `mouseScrolled(double, double, double)`,
  `mouseDragged(double, double, int, double, double)`, `Button.builder(...)`, `EditBox.setHint`.
  `GuiGraphics.fill` respects the pose matrix, which is how the player arrow is rotated.
- Draw map content inside `enableScissor`/`disableScissor` so it can't spill over the side panel.
- `isPauseScreen()` returns false: the game keeps running (and tracking) behind the map.
- `MapScreen.init()` runs again when returning from the dialog or resizing; keep view state (center,
  zoom, search text, selection) in fields so it survives. Widgets are rebuilt each time.
- `PinEditScreen` always returns to its parent `MapScreen` (Save, Cancel, Delete, Esc).
- Colors are ARGB; text and markers must keep ≥ 4.5:1 contrast with their background (NFR-07, checked in Phase 4).
- No unit tests here. Describe what the user should see when they test in game.
