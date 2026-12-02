# platform/ui — Spec

## `MapScreen` (FR-06, WF-02)
Opened with the map key (default M). Closed by the map key again (unless typing in search) or Esc.
Doesn't pause the game. Shows only the **current dimension**.

**Layout**
- Left panel (150 px): "Pins (n)", search box, scrollable pin list (color square + name; stale names
  grey). Pins in other dimensions follow, greyed, as "Name · The Nether"; clicking one selects it without
  moving the map. The selected row is highlighted. "a-b / n" shows when the list overflows.
- Map area (rest of the screen):

| Element | Look |
|---|---|
| Unexplored | Near-black `#16181B` |
| Explored chunk | Its terrain color, lightened by `MapShading` (cached per color); plain tan `#B8B29A` if it has no color yet or `map.terrainColors` is off. Runs of the same color in a row are one rectangle. Big maps (NFR-08): when fewer chunks fit on screen than are explored, only the visible grid is walked and each row's run of explored chunks is one rectangle |
| Breadcrumb | 2×2 dark blue `#163A6B` dot |
| Pin | Black-outlined square in the pin color; locked pins slightly larger; stale pins translucent; selected/hovered pins get a white border; the selected pin shows its name on a dark box |
| Player | White arrow with black outline, rotated to the player's facing |
| Portal (fix #11) | 7×7 purple `#B07CFF` square with a black edge at each end of a recorded portal trip in this dimension |

- Toolbar (top right): `Settings`, `Pin Here`, `Recenter`, `-`, `+`.
- Route on the map: the previewed route, or else the active route (if in this dimension), as a 2-px pink
  (`#FF4FA8`) line on a 4-px black edge.
- All colors come from `core/ui/Palette` (contrast-checked, NFR-07).
- Route card (bottom of the map, above the footer), WF-04:

| State | Card text | Buttons |
|---|---|---|
| Previewing a route to the selected pin | "Name · N blocks · along your trail" or "… · straight line (no trail)" | `Start`, `Cancel` |
| A pin is selected (not the destination) | "Name · N blocks away" | `Route`, `Edit Pin` |
| A pin in another dimension is selected | "Name · in The Nether" | `Route`, `Edit Pin` |
| Previewing a route through a portal | "Name · N blocks to your portal, then on from there" | `Start`, `Cancel` |
| A pin is selected, guidance is off (FR-12) | "Name · N blocks away · directions are off in this world" | `Route` (greyed out), `Edit Pin` |
| The selected pin is the active destination | "Routing to Name · N blocks left" | `Cancel Route`, `Edit Pin` |
| Nothing selected, a route is active | "Routing to Name · N blocks left", "Routing to Name · N blocks to the portal", or "(another dimension)" | `Cancel Route` |
| Nothing selected, no route | hidden | — |

  `Route` plans from the player's current position. For a pin in another dimension with no known portal the
  status says "No known portal to <dimension> yet: go through one once and it will be remembered". `Start` activates the route and closes the map.
  `Cancel Route` stops guidance immediately (FR-10) and shows "Route cancelled". Selecting another pin
  drops the preview. Clicks on the card background don't pan or select.
- Click count (NFR-05): open with M, click a pin (1), `Route` (2), `Start` (3).
- Footer: hint text (or a yellow status message for 2.5 s) and the X, Z under the mouse.
- Hovering a pin shows a tooltip: name, "N blocks away" (horizontal, from the player), and
  "Bed / anchor missing" if stale.

**Input**
| Action | Result |
|---|---|
| Drag (left button) on empty map | Pan |
| Scroll on map / `+` `-` | Zoom ×1.25 around the cursor / the center |
| Scroll on panel | Scroll the list by 3 rows |
| Click a pin on the map | Select it |
| Click a list row | Select it and center the map on it |
| Right-click explored ground | Open `PinEditScreen` (new pin) there; y = `MOTION_BLOCKING` height if the chunk is loaded, else the player's y |
| Right-click unexplored ground | Status: "You can only drop pins on explored ground" |
| `Pin Here` | New pin at the player's block position |
| `Recenter` | Center on the player (also done when the map first opens) |
| `Edit Pin` (card) | Open `PinEditScreen` for the selected pin |

Search: case-insensitive "name contains", current dimension only.

## `RouteHud` (FR-05, WF-05)
A Forge GUI overlay (`route_hud`), drawn when a route is active in the current dimension, guidance is
allowed (FR-12), the HUD isn't hidden (F1), and the destination pin still exists. Top centre, 190 × 34 px, 85 % black, with a
stripe in the destination pin's color:
- **Arrow** (pink, black outline) rotated to point at the guidance target relative to where the player looks.
- **Destination name** and **"N blocks"** remaining (top line).
- **Next step** (second line): "Turn left/right in N blocks", "Turn left/right now" (< 3 blocks),
  "Continue straight" (no more turns), or "Straight line (no trail)" for fallback routes. Within 16 blocks
  (route distance) of a pin more than 4 blocks above or below: "Pin is N blocks below/above you".
On a route to a portal the top line reads "Name (via portal)", and within 4 blocks of the portal the second line
says "Walk into the portal" (no height hint on these routes).
Guidance is recomputed every client tick (20×/s). Rerouting and arrival (FR-08) happen in `NavSession.updateRoute`;
the HUD just shows the new route on the next frame and disappears on arrival.

## `NoticeToast`
A 160 × 32 toast (top right, vanilla toast slot) for 4 s: dark box, colored stripe on the left, white title,
grey second line. `NoticeToast.show(title, detail, accent)`. Used for reroute, arrival and "Directions are off here".

## `PinEditScreen` (FR-03, FR-09, WF-03)
A dialog over the dimmed map. Title "New Pin" or "Edit Pin".
- Name box (max 32 chars). New pins show the hint "Saved Pin N"; blank saves as that name.
- 8 color swatches (selected one outlined white). New pins start on `NavSession.suggestedColor()`.
- Info line: `x, y, z · Dimension Name` (e.g. "The Nether").
- Buttons: new pin → Save, Cancel. Existing pin → Save, Cancel, Delete (red).
- Locked pins (World Origin, Home / Respawn): name not editable with a note, Delete disabled with a
  tooltip; color can still change.
- Enter = Save. Esc / Cancel = back to the map, nothing changed. After Save the pin is selected on the
  map; after Delete the selection is cleared.

## `SettingsScreen`
Title "Settings", a column of buttons (240 px), then Done (back to the screen that opened it). Doesn't pause.
| Button | Values | Config |
|---|---|---|
| Directions | ON / OFF | `guidance.enabled` |
| Directions in this world (only inside a world) | ON / OFF | adds / removes the world key in `guidance.disabledWorlds` |
| Pin markers in the world | ON / OFF | `markers.enabled` |
| Marker range | 32 / 64 / 128 / 256 / 512 blocks | `markers.range` |
| Terrain colors on the map | ON / OFF | `map.terrainColors` |
| Explored area around you | 2 / 3 / 4 / 6 / 8 chunks | `map.exploreRadius` |
| Breadcrumb spacing | 5 / 10 / 15 / 20 / 30 blocks | `breadcrumbs.spacing` |

A number set by hand in the file that isn't a preset is added to that button's choices. Each click sets the
value and saves the file (`HomeBoundConfig.SPEC.save()`); everything reads its config live.
