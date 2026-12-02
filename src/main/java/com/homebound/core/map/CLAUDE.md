# core/map/

Map math that doesn't need Minecraft, so it can be unit-tested. Drawing happens in `platform/ui/MapScreen`.

## Rules
- Keep it pure math: no rendering, no Minecraft types, no state beyond the viewport itself.
- Orientation is fixed: world +X → screen right, world +Z (south) → screen down. Don't add rotation
  without updating the player-arrow math in `MapScreen.drawPlayer`.
- Screen coordinates are Minecraft GUI-scaled pixels (what `Screen.width/height` and mouse events use).
- Phase 3 route drawing should reuse `toScreenX/Y` rather than duplicating the conversion.
- Change behavior → update `MapViewportTest` / `MapShadingTest`.
- `MapShading` is slowish (a loop with `Math.pow`); the map caches its results per color, so don't call it per frame
  without a cache.
