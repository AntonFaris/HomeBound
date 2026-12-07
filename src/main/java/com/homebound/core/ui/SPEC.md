# core/ui — Spec (NFR-07)

## `Contrast`
- `ratio(a, b)`: WCAG 2 contrast ratio of two colors (alpha ignored), 1–21.
- `over(top, bottom)`: the color seen when translucent `top` is drawn on opaque `bottom`.
- `luminance(argb)`: WCAG relative luminance. `MINIMUM = 4.5`.

## `Palette`
Mostly Minecraft's own colors.
| Name | Value | Where |
|---|---|---|
| `PARCHMENT` | `#D6BE96` | Unexplored map (the vanilla map paper) |
| `MAP_DARKEST` / `MAP_BRIGHTEST` | `#0D0D0D` / white | The extremes a vanilla map pixel can be (for the test) |
| `TRAIL` / `OUTLINE` | white / black | Breadcrumb dots (white with a black edge) |
| `ROUTE` | `#E8473C` | Route on the map (black edge) and the band in the world |
| `PORTAL` | `#B46CFF` | Portal marks on the map (black edge) |
| `UNPAINTED` | 25 % brown | Explored chunks not painted yet |
| `LABEL_BG` | 63 % black | Pin names on the map and name tags in the world |
| `PANEL`, `PANEL_TEXT`, `PANEL_TEXT_DIM`, `STATUS` | `#C6C6C6`, `#404040`, `#5E4A2E`, `#8B1A10` | Grey vanilla panel and its label colors |
| `ROW_SELECTED`, `ROW_HOVER`, `SLOT*` | | List rows, item slots |
| `TEXT`, `TEXT_GRAY`, `TEXT_GOLD` | white, `#AAAAAA`, `#FFD34D` | HUD text (with shadow) |
| `TOOLTIP_BG` | vanilla tooltip | Route HUD box |
| `TOAST_BG`, `TOAST_TITLE` | `#212121`, yellow | Advancement-style toasts |

## What is checked (`PaletteContrastTest`)
- Text: pin list, route card, footer, selected-pin label, in-world marker labels, dialog/toasts, HUD, over every possible surface.
- Map ground is checked as parchment plus the darkest and brightest vanilla map colors.
- Markers: trail dots, map route and portal marks on all map grounds; the world route band over any world.
- Not checked: the in-world route line, because terrain can be any color. It uses the same edge + body idea as the
  map route: a dark edge for light ground and the bright red band for dark ground. Pin fill colors aren't
  checked either (the black edge carries them).
