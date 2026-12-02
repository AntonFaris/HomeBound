# core/ui — Spec (NFR-07)

## `Contrast`
- `ratio(a, b)`: WCAG 2 contrast ratio of two colors (alpha ignored), 1–21.
- `over(top, bottom)`: the color seen when translucent `top` is drawn on opaque `bottom`.
- `luminance(argb)`: WCAG relative luminance. `MINIMUM = 4.5`.

## `Palette`
| Name | Value | Where |
|---|---|---|
| `UNEXPLORED` / `EXPLORED` | `#16181B` / `#B8B29A` | Map ground |
| `TRAIL` | `#163A6B` | Breadcrumb dots (darkened from `#1E4F8C` in Phase 4 to pass 4.5:1 on explored ground) |
| `ROUTE` | `#FF4FA8` | Route on the map (over a black edge), HUD arrow, in-world route line (brightened from `#E0218A`) |
| `OUTLINE` | black | Pin, arrow and route edges |
| `PORTAL` | `#B07CFF` | Portal marks on the map (black edge); bright enough for unexplored ground too |
| `LABEL_BG` | 75 % black | Box behind the selected pin's name on the map (new) |
| `TEXT` / `TEXT_DIM` / `STATUS` | white / `#9A9A9A` / `#FFD866` | Text |
| `PANEL_BG`, `CARD_BG`, `BORDER`, `DIALOG_BG`, `BACKDROP`, `ROW_SELECTED`, `ROW_HOVER` | | Map panel, route card, dialog, toasts |
| `FOOTER_BG` | 88 % black | Map footer (was 63 %; dim text failed over explored ground) |
| `HUD_BG` / `HUD_TEXT_DIM` | 85 % black / `#BBBBBB` | Route HUD (was 69 %; failed over a white sky) |

## What is checked (`PaletteContrastTest`)
- Text: pin list, route card, footer, selected-pin label, in-world marker labels, dialog/toasts, HUD, over every possible surface.
- Terrain-colored map ground is covered by `MapShadingTest` (every shaded color keeps 4.5:1 with pin edges and the trail).
- Markers: trail dots and pins on explored ground; portal marks on both grounds; player arrow and map route on both grounds; HUD arrow over any world.
- Not checked: the in-world route line, because terrain can be any color. It uses the same edge + body idea as the
  map route: a dark edge for light ground and the bright pink line for dark ground. Pin fill colors aren't
  checked either (the black edge carries them).
