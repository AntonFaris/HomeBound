# platform/ui — Spec

## `MapScreen` (FR-06, WF-02)
Opened with the map key (default M). Closed by the map key again (unless typing in search) or Esc.
Doesn't pause the game. Shows only the **current dimension**.

**Layout** (built from vanilla textures: `Vanilla` draws the grey `demo_background` panel, item slots, the
`map_background` parchment and `map_icons` markers)
- Left panel (grey vanilla panel, 150 px): "Pins (n)", search box, pin rows with the pin's item (compass, bed,
  banner) and name; stale names and pins in other dimensions ("Name · The Nether") in the dim label color.
  The hint, or a status message in dark red, sits at the bottom of the panel.
- Map area: a sheet of map parchment with the torn vanilla edge; the dimension name above it.

| Element | Look |
|---|---|
| Unexplored | Bare parchment |
| Explored | Block by block in vanilla map colors (`MapTextures`), one texture per 8 x 8 chunks; explored chunks not painted yet (older saves) get a light brown wash |
| Breadcrumb | 2x2 white dot with a black edge |
| Pin | Its vanilla map marker (`PinLook.mapIcon`), 12 px, 16 px when selected or hovered; stale pins translucent. Names on a dark strip below; the selected/hovered name always, others when zoomed in (or 12 pins or fewer) and only where they don't overlap another name |
| Player | Vanilla white player marker, rotated to the facing; the off-map marker on the edge when outside the view |
| Portal | Small purple mark with a black edge at each end of a recorded portal trip |
| Cursor | Block coordinates in a dark label, top left |

- Toolbar (top right): `Settings`, `Pin Here`, `Recenter`, `-`, `+`.
- Route on the map: the previewed route, or else the active route (if in this dimension), as a red line on a
  black edge; a route that ends at a portal ends in the vanilla red X. Zoom is remembered between openings.
- All colors come from `core/ui/Palette` (contrast-checked, NFR-07).
- Route card (a grey panel along the bottom of the map, with the pin's item), WF-04:

| State | Card text | Buttons |
|---|---|---|
| Previewing a route to the selected pin | "Name · N blocks · along your trail" or "… · straight line (no trail)" | `Start`, `Cancel` |
| A pin is selected (not the destination) | "Name · N blocks away" | `Set Route`, `Edit Pin` |
| A pin in another dimension is selected | "Name · in The Nether" | `Set Route`, `Edit Pin` |
| Previewing a route through a portal | "Name · N blocks to your portal, then on from there" | `Start`, `Cancel` |
| A pin is selected, guidance is off (FR-12) | "Name · N blocks away · directions are off in this world" | `Set Route` (greyed out), `Edit Pin` |
| The selected pin is the active destination | "Routing to Name · N blocks left" | `Cancel Route`, `Edit Pin` |
| Nothing selected, a route is active | "Routing to Name · N blocks left", "Routing to Name · N blocks to the portal", or "(another dimension)" | `Cancel Route` |
| Nothing selected, no route | hidden | — |

  `Set Route` plans from the player's current position. For a pin in another dimension with no known portal the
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
| Right-click explored ground | Open `PinEditScreen` (new pin) there; y = `Ground.at` if the chunk is loaded, else the ground height saved with the map, else the player's y |
| Right-click unexplored ground | Status: "You can only drop pins on explored ground" |
| `Pin Here` | New pin at the player's block position |
| `Recenter` | Center on the player (also done when the map first opens) |
| `Edit Pin` (card) | Open `PinEditScreen` for the selected pin |

Search: case-insensitive "name contains", current dimension only.

## `RouteHud` (FR-05, WF-05)
A Forge GUI overlay (`route_hud`), drawn when a route is active in the current dimension, guidance is
allowed (FR-12), the HUD isn't hidden (F1), the map or pin dialog isn't open, and the destination pin still
exists. Top centre, 196 x 26, in a vanilla tooltip box:
- **Arrow**: the vanilla green map marker, rotated to point at the guidance target relative to where the player looks.
- **The pin's item**, the **destination name** (white) and **"N blocks"** left (gold).
- **Next step** (grey): "Turn left/right in N blocks", "Turn left/right now" (< 3 blocks), "Continue straight",
  or "Straight line (no trail)" for fallback routes with no turns. Within 16 blocks (route distance) of a pin
  more than 4 blocks above or below: "Pin is N blocks below/above you".
On a route to a portal the top line reads "Name (via portal)" and the second line "Head for the portal", then
"Walk into the portal" within 4 blocks. Guidance is recomputed every client tick (20x/s). Rerouting and
arrival (FR-08) happen in `NavSession.updateRoute`.

## `NoticeToast`
A 160 x 32 toast for 4 s drawn like a vanilla advancement toast: dark toast background, an item icon, yellow
title, white second line. `NoticeToast.show(title, detail, icon)`. Used for reroute, arrival, resume and
"Directions are off here".

## `PinEditScreen` (FR-03, FR-09, WF-03)
A grey vanilla panel over the dimmed map. Title "New Pin" or "Edit Pin" with the pin's item, and the dimension.
- Name box (max 32 chars). New pins show the hint "Saved Pin N"; blank saves as that name.
- 8 colors as banner items in inventory slots (selected one outlined white). New pins start on `NavSession.suggestedColor()`.
- Buttons: new pin -> Save, Cancel. Custom pin -> Save, Cancel, Delete (red).
- Locked pins (World Origin, Home / Respawn): name not editable (tooltip says why) and no Delete button at all
  (FR-09 "show no delete option"); color can still change.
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
| Explored area around you | 2 / 3 / 4 / 6 / 8 chunks | `map.exploreRadius` |
| Breadcrumb spacing | 5 / 10 / 15 / 20 / 30 blocks | `breadcrumbs.spacing` |

A number set by hand in the file that isn't a preset is added to that button's choices. Each click sets the
value and saves the file (`HomeBoundConfig.SPEC.save()`); everything reads its config live.
