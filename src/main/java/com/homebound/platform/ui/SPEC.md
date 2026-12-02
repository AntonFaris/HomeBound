# platform/ui — Spec

## `MapScreen` (FR-06, WF-02)
Opened with the map key (default M). Closed by the map key again (unless typing in search) or Esc.
Doesn't pause the game. Shows only the **current dimension**.

**Layout**
- Left panel (150 px): "Pins (n)", search box, scrollable pin list (color square + name; stale names
  grey). The selected row is highlighted. "a-b / n" shows when the list overflows.
- Map area (rest of the screen):

| Element | Look |
|---|---|
| Unexplored | Near-black `#16181B` |
| Explored chunk | Light tan `#B8B29A` square |
| Breadcrumb | 2×2 blue `#1E4F8C` dot |
| Pin | Black-outlined square in the pin color; locked pins slightly larger; stale pins translucent; selected/hovered pins get a white border; the selected pin shows its name |
| Player | White arrow with black outline, rotated to the player's facing |

- Toolbar (top right): `Pin Here`, `Edit Pin` (enabled only with a selection), `Recenter`, `-`, `+`.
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
| `Edit Pin` | Open `PinEditScreen` for the selected pin |

Search: case-insensitive "name contains", current dimension only.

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
