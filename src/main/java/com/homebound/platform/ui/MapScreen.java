package com.homebound.platform.ui;

import com.homebound.config.HomeBoundConfig;
import com.homebound.core.NavSession;
import com.homebound.core.map.MapShading;
import com.homebound.core.map.MapViewport;
import com.homebound.core.model.Breadcrumb;
import com.homebound.core.model.ChunkKey;
import com.homebound.core.model.Pin;
import com.homebound.core.route.Guidance;
import com.homebound.core.route.Point;
import com.homebound.core.route.Route;
import com.homebound.core.route.RouteFollower;
import com.homebound.core.ui.Palette;
import com.homebound.platform.KeyBindings;
import com.mojang.math.Axis;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The full-screen map (FR-06, WF-02). A simple grid: explored chunks are light, unexplored stay dark.
 * Shows the breadcrumb trail, the player's position and heading, and the pins in the current dimension.
 * A side panel lists the pins with a search box.
 */
public final class MapScreen extends Screen {
    private static final int PANEL_W = 150;
    private static final int LIST_TOP = 44;
    private static final int ROW_H = 12;

    // Colors live in Palette so the NFR-07 contrast test checks the real values.
    private static final int UNEXPLORED = Palette.UNEXPLORED;
    private static final int EXPLORED = Palette.EXPLORED;
    private static final int TRAIL = Palette.TRAIL;
    private static final int TEXT = Palette.TEXT;
    private static final int TEXT_DIM = Palette.TEXT_DIM;
    private static final int OUTLINE = Palette.OUTLINE;
    private static final int ROUTE = Palette.ROUTE;
    private static final int CARD_H = 26;
    private static final int CARD_BUTTON_W = 70;

    private static final double ZOOM_STEP = 1.25;
    private static final double PIN_HIT_RADIUS = 6;
    private static final long STATUS_MS = 2500;

    private final NavSession session;
    private final MapViewport view = new MapViewport();
    /** Sampled terrain color -> lightened map color (MapShading is too slow to run per chunk per frame). */
    private final Map<Integer, Integer> shadeCache = new HashMap<>();
    private boolean centered;
    private EditBox search;
    private String searchText = "";
    private Button editButton;
    private Button routeButton;
    private Button startButton;
    private Button cancelRouteButton;
    private Button closePreviewButton;
    /** A planned route shown on the map with a Start button (WF-04), not yet active. */
    private Route preview;
    private String selectedPinId;
    private List<Pin> listed = List.of();
    private int listScroll;
    private boolean dragging;
    private Component status;
    private long statusUntil;

    public MapScreen(NavSession session) {
        super(Component.translatable("screen.homebound.map"));
        this.session = session;
    }

    // ---- setup -------------------------------------------------------------------------------

    @Override
    protected void init() {
        view.setArea(PANEL_W, 0, width, height);
        if (!centered) {
            centerOnPlayer();
            centered = true;
        }

        search = new EditBox(font, 6, 20, PANEL_W - 12, 16, Component.translatable("screen.homebound.search"));
        search.setHint(Component.translatable("screen.homebound.search").withStyle(ChatFormatting.DARK_GRAY));
        search.setMaxLength(32);
        search.setValue(searchText);
        search.setResponder(text -> {
            searchText = text;
            listScroll = 0;
        });
        addRenderableWidget(search);

        // Toolbar, right-aligned along the top of the map.
        int y = 4;
        int x = width - 4;
        x -= 20;
        addRenderableWidget(Button.builder(Component.literal("+"), b -> view.zoomCentered(ZOOM_STEP))
                .bounds(x, y, 20, 20).tooltip(Tooltip.create(Component.translatable("screen.homebound.zoom_in"))).build());
        x -= 22;
        addRenderableWidget(Button.builder(Component.literal("-"), b -> view.zoomCentered(1 / ZOOM_STEP))
                .bounds(x, y, 20, 20).tooltip(Tooltip.create(Component.translatable("screen.homebound.zoom_out"))).build());
        x -= 66;
        addRenderableWidget(Button.builder(Component.translatable("screen.homebound.recenter"), b -> centerOnPlayer())
                .bounds(x, y, 64, 20).build());
        x -= 66;
        addRenderableWidget(Button.builder(Component.translatable("screen.homebound.pin_here"), b -> pinHere())
                .bounds(x, y, 64, 20)
                .tooltip(Tooltip.create(Component.translatable("screen.homebound.pin_here.tooltip"))).build());
        x -= 58;
        addRenderableWidget(Button.builder(Component.translatable("screen.homebound.settings"), b -> {
            if (minecraft != null) {
                minecraft.setScreen(new SettingsScreen(this));
            }
        }).bounds(x, y, 56, 20).build());

        // Route card buttons (bottom of the map). Which ones show depends on the state; see updateCard.
        int slotB = cardRight() - 4 - CARD_BUTTON_W;
        int slotA = slotB - 4 - CARD_BUTTON_W;
        int by = cardTop() + 3;
        routeButton = addRenderableWidget(Button.builder(Component.translatable("screen.homebound.route"), b -> routeSelected())
                .bounds(slotA, by, CARD_BUTTON_W, 20).build());
        startButton = addRenderableWidget(Button.builder(Component.translatable("screen.homebound.start"), b -> startPreview())
                .bounds(slotA, by, CARD_BUTTON_W, 20).build());
        cancelRouteButton = addRenderableWidget(Button.builder(Component.translatable("screen.homebound.cancel_route"), b -> cancelRoute())
                .bounds(slotA, by, CARD_BUTTON_W, 20).build());
        editButton = addRenderableWidget(Button.builder(Component.translatable("screen.homebound.edit_pin"), b -> editSelected())
                .bounds(slotB, by, CARD_BUTTON_W, 20).build());
        closePreviewButton = addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> preview = null)
                .bounds(slotB, by, CARD_BUTTON_W, 20).build());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Called by {@link PinEditScreen} after saving a pin. */
    void select(String pinId) {
        selectedPinId = pinId;
    }

    // ---- drawing -----------------------------------------------------------------------------

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        String dim = currentDimension();
        listed = new ArrayList<>(session.searchPins(dim, searchText));
        listed.addAll(session.searchPinsElsewhere(dim, searchText)); // fix #11: other dimensions, below
        Pin selected = selectedPin();
        if (preview != null && (selected == null || !preview.pinId().equals(selected.id()))) {
            preview = null; // a different pin was selected
        }
        Component cardText = updateCard(dim, selected);

        g.fill(0, 0, width, height, UNEXPLORED);
        g.enableScissor(view.left(), view.top(), view.right(), view.bottom());
        drawExplored(g, dim);
        drawTrail(g, dim);
        drawRoute(g, dim);
        drawPortals(g, dim);
        Pin hovered = view.contains(mouseX, mouseY) ? pinAt(dim, mouseX, mouseY) : null;
        drawPins(g, dim, selected, hovered);
        drawPlayer(g);
        g.disableScissor();

        drawPanel(g, mouseX, mouseY, selected);
        drawFooter(g, mouseX, mouseY);
        if (cardText != null) {
            drawCard(g, cardText);
        }
        super.render(g, mouseX, mouseY, partialTick);

        if (hovered != null) {
            g.renderComponentTooltip(font, pinTooltip(hovered), mouseX, mouseY);
        }
    }

    /**
     * NFR-08: big maps. When fewer chunks fit on screen than are explored, walk the visible grid and draw
     * each row's explored run as one rectangle; otherwise walk the explored set and skip what's off screen.
     */
    private void drawExplored(GuiGraphics g, String dim) {
        Set<Long> explored = session.data().exploredOrEmpty(dim);
        Map<Long, Integer> colors = HomeBoundConfig.TERRAIN_COLORS.get() ? session.data().chunkColorsOrEmpty(dim) : Map.of();
        int cx0 = Math.floorDiv((int) Math.floor(view.toWorldX(view.left())), 16);
        int cx1 = Math.floorDiv((int) Math.floor(view.toWorldX(view.right())), 16);
        int cz0 = Math.floorDiv((int) Math.floor(view.toWorldZ(view.top())), 16);
        int cz1 = Math.floorDiv((int) Math.floor(view.toWorldZ(view.bottom())), 16);
        long visible = (long) (cx1 - cx0 + 1) * (cz1 - cz0 + 1);
        if (visible <= explored.size()) {
            for (int cz = cz0; cz <= cz1; cz++) {
                int runStart = Integer.MIN_VALUE;
                int runColor = 0;
                for (int cx = cx0; cx <= cx1 + 1; cx++) {
                    long key = ChunkKey.pack(cx, cz);
                    boolean on = cx <= cx1 && explored.contains(key);
                    int color = on ? chunkColor(colors, key) : 0;
                    if (runStart != Integer.MIN_VALUE && (!on || color != runColor)) {
                        fillChunks(g, runStart, cx, cz, runColor);
                        runStart = Integer.MIN_VALUE;
                    }
                    if (on && runStart == Integer.MIN_VALUE) {
                        runStart = cx;
                        runColor = color;
                    }
                }
            }
            return;
        }
        for (long key : explored) {
            int bx = ChunkKey.x(key) * 16;
            int bz = ChunkKey.z(key) * 16;
            int x0 = (int) Math.floor(view.toScreenX(bx));
            int x1 = (int) Math.floor(view.toScreenX(bx + 16));
            if (x1 < view.left() || x0 > view.right()) {
                continue;
            }
            int y0 = (int) Math.floor(view.toScreenY(bz));
            int y1 = (int) Math.floor(view.toScreenY(bz + 16));
            if (y1 < view.top() || y0 > view.bottom()) {
                continue;
            }
            g.fill(x0, y0, x1, y1, chunkColor(colors, key));
        }
    }

    /** The map color of an explored chunk: its lightened terrain color, or plain tan if it has none. */
    private int chunkColor(Map<Long, Integer> colors, long key) {
        Integer rgb = colors.get(key);
        return rgb == null ? EXPLORED : shadeCache.computeIfAbsent(rgb, MapShading::forMap);
    }

    /** Fills chunks [fromCx, toCx) in row cz. */
    private void fillChunks(GuiGraphics g, int fromCx, int toCx, int cz, int color) {
        g.fill((int) Math.floor(view.toScreenX(fromCx * 16)), (int) Math.floor(view.toScreenY(cz * 16)),
                (int) Math.floor(view.toScreenX(toCx * 16)), (int) Math.floor(view.toScreenY(cz * 16 + 16)), color);
    }

    private void drawTrail(GuiGraphics g, String dim) {
        for (Breadcrumb b : session.data().breadcrumbsOrEmpty(dim)) {
            int sx = (int) Math.floor(view.toScreenX(b.x() + 0.5));
            int sy = (int) Math.floor(view.toScreenY(b.z() + 0.5));
            if (view.contains(sx, sy)) {
                g.fill(sx - 1, sy - 1, sx + 1, sy + 1, TRAIL);
            }
        }
    }

    private void drawPins(GuiGraphics g, String dim, Pin selected, Pin hovered) {
        for (Pin pin : session.pinsIn(dim)) {
            int sx = (int) Math.floor(view.toScreenX(pin.x() + 0.5));
            int sy = (int) Math.floor(view.toScreenY(pin.z() + 0.5));
            int r = pin.type().isLocked() ? 4 : 3;
            boolean highlight = pin == selected || pin == hovered;
            if (highlight) {
                g.fill(sx - r - 2, sy - r - 2, sx + r + 3, sy + r + 3, TEXT);
            }
            g.fill(sx - r - 1, sy - r - 1, sx + r + 2, sy + r + 2, OUTLINE);
            int color = pin.stale() ? (pin.color() & 0x00FFFFFF) | 0x60000000 : pin.color();
            g.fill(sx - r, sy - r, sx + r + 1, sy + r + 1, color);
            if (pin == selected) {
                int lx = sx + r + 5;
                g.fill(lx - 2, sy - 6, lx + font.width(pin.name()) + 2, sy + 5, Palette.LABEL_BG);
                g.drawString(font, pin.name(), lx, sy - 4, TEXT, false);
            }
        }
    }

    /** Fix #11: portals the player has used, as small purple squares. */
    private void drawPortals(GuiGraphics g, String dim) {
        for (Point p : session.portalsIn(dim)) {
            int sx = (int) Math.floor(view.toScreenX(p.x()));
            int sy = (int) Math.floor(view.toScreenY(p.z()));
            if (view.contains(sx, sy)) {
                g.fill(sx - 3, sy - 3, sx + 4, sy + 4, OUTLINE);
                g.fill(sx - 2, sy - 2, sx + 3, sy + 3, Palette.PORTAL);
            }
        }
    }

    /** The previewed route, or else the active route if it's in this dimension. */
    private void drawRoute(GuiGraphics g, String dim) {
        Route route = preview;
        RouteFollower active = session.activeRoute();
        if (route == null && active != null && active.route().dimension().equals(dim)) {
            route = active.route();
        }
        if (route == null) {
            return;
        }
        // Black edge first (stands out on light ground), then the pink line (stands out on dark ground).
        List<Point> pts = route.points();
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < pts.size() - 1; i++) {
                drawLine(g, view.toScreenX(pts.get(i).x()), view.toScreenY(pts.get(i).z()),
                        view.toScreenX(pts.get(i + 1).x()), view.toScreenY(pts.get(i + 1).z()),
                        pass == 0 ? 2 : 1, pass == 0 ? OUTLINE : ROUTE);
            }
        }
    }

    /** A line {@code 2 * halfWidth} px thick, drawn as a rotated rectangle. */
    private static void drawLine(GuiGraphics g, double x1, double y1, double x2, double y2, int halfWidth, int color) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double len = Math.sqrt(dx * dx + dy * dy);
        if (len < 0.5) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(x1, y1, 0);
        g.pose().mulPose(Axis.ZP.rotation((float) Math.atan2(dy, dx)));
        g.fill(-halfWidth + 1, -halfWidth, (int) Math.ceil(len) + halfWidth - 1, halfWidth, color);
        g.pose().popPose();
    }

    /**
     * Shows or hides the card buttons for the current state and returns the card text, or null to hide
     * the card: a route preview (Start / Cancel), a selected pin (Route or Cancel Route, plus Edit Pin),
     * or just the active route (Cancel Route: FR-10, one click after opening the map).
     */
    private Component updateCard(String dim, Pin selected) {
        RouteFollower active = session.activeRoute();
        Pin destination = active == null ? null : session.findById(active.route().pinId()).orElse(null);
        boolean previewing = preview != null && selected != null;
        boolean selectedIsDestination = selected != null && selected == destination;

        startButton.visible = previewing;
        closePreviewButton.visible = previewing;
        routeButton.visible = !previewing && selected != null && !selectedIsDestination;
        routeButton.active = session.guidanceAllowed();
        cancelRouteButton.visible = !previewing && destination != null && (selected == null || selectedIsDestination);
        editButton.visible = !previewing && selected != null;

        if (previewing && preview.viaPortal()) {
            return Component.translatable("screen.homebound.preview_portal", selected.name(), Math.round(preview.length()));
        }
        if (previewing) {
            String key = preview.usesTrail() ? "screen.homebound.preview_trail" : "screen.homebound.preview_straight";
            return Component.translatable(key, selected.name(), Math.round(preview.length()));
        }
        if (destination != null && (selected == null || selectedIsDestination)) {
            if (!active.route().dimension().equals(dim)) {
                return Component.translatable("screen.homebound.routing_elsewhere", destination.name());
            }
            Guidance g = active.latest();
            long left = Math.round(g != null ? g.remaining() : active.route().length());
            String key = active.route().viaPortal() ? "screen.homebound.routing_portal" : "screen.homebound.routing";
            return Component.translatable(key, destination.name(), left);
        }
        if (selected != null && !selected.dimension().equals(dim)) {
            return Component.translatable("screen.homebound.selected_elsewhere", selected.name(),
                    PinEditScreen.dimensionName(selected.dimension()));
        }
        if (selected != null && !session.guidanceAllowed()) {
            return Component.translatable("screen.homebound.guidance_off", selected.name(), Math.round(distanceTo(selected)));
        }
        if (selected != null) {
            return Component.translatable("screen.homebound.selected", selected.name(), Math.round(distanceTo(selected)));
        }
        return null;
    }

    private void drawCard(GuiGraphics g, Component text) {
        int top = cardTop();
        g.fill(cardLeft(), top, cardRight(), top + CARD_H, Palette.CARD_BG);
        g.renderOutline(cardLeft(), top, cardRight() - cardLeft(), CARD_H, Palette.BORDER);
        int textWidth = cardRight() - 2 * (CARD_BUTTON_W + 4) - (cardLeft() + 8) - 8;
        String line = font.plainSubstrByWidth(text.getString(), Math.max(20, textWidth));
        g.drawString(font, line, cardLeft() + 8, top + 9, TEXT, false);
    }

    private int cardLeft() {
        return view.left() + 8;
    }

    private int cardRight() {
        return view.right() - 8;
    }

    private int cardTop() {
        return height - 16 - CARD_H - 4;
    }

    private boolean inCard(double mouseX, double mouseY) {
        return (preview != null || selectedPin() != null || session.activeRoute() != null)
                && mouseX >= cardLeft() && mouseX < cardRight() && mouseY >= cardTop() && mouseY < cardTop() + CARD_H;
    }

    /** A small arrow at the player's position pointing the way they face. */
    private void drawPlayer(GuiGraphics g) {
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        if (player == null) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(view.toScreenX(player.getX()), view.toScreenY(player.getZ()), 0);
        // Yaw 0 faces south (+Z, screen down); the arrow is drawn pointing up, so turn it by yaw + 180.
        g.pose().mulPose(Axis.ZP.rotationDegrees(player.getYRot() + 180f));
        drawArrow(g, OUTLINE, 1);
        drawArrow(g, TEXT, 0);
        g.pose().popPose();
    }

    private static void drawArrow(GuiGraphics g, int color, int grow) {
        for (int i = 0; i < 7; i++) {
            int halfWidth = i / 2 + grow;
            int top = -4 + i - (i == 0 ? grow : 0);
            int bottom = -3 + i + (i == 6 ? grow : 0);
            g.fill(-halfWidth, top, halfWidth + 1, bottom, color);
        }
    }

    private void drawPanel(GuiGraphics g, int mouseX, int mouseY, Pin selected) {
        g.fill(0, 0, PANEL_W, height, Palette.PANEL_BG);
        g.drawString(font, Component.translatable("screen.homebound.pins", listed.size()), 6, 6, TEXT, false);

        int rows = visibleRows();
        listScroll = Math.max(0, Math.min(listScroll, listed.size() - rows));
        if (listed.isEmpty()) {
            String key = searchText.isBlank() ? "screen.homebound.no_pins" : "screen.homebound.no_matches";
            g.drawString(font, Component.translatable(key), 6, LIST_TOP, TEXT_DIM, false);
        }
        for (int i = 0; i < rows && listScroll + i < listed.size(); i++) {
            Pin pin = listed.get(listScroll + i);
            int y = LIST_TOP + i * ROW_H;
            boolean hover = mouseX >= 0 && mouseX < PANEL_W && mouseY >= y - 1 && mouseY < y + ROW_H - 1;
            if (pin == selected) {
                g.fill(2, y - 1, PANEL_W - 2, y + ROW_H - 1, Palette.ROW_SELECTED);
            } else if (hover) {
                g.fill(2, y - 1, PANEL_W - 2, y + ROW_H - 1, Palette.ROW_HOVER);
            }
            g.fill(6, y + 1, 14, y + 9, OUTLINE);
            g.fill(7, y + 2, 13, y + 8, pin.color());
            boolean elsewhere = !pin.dimension().equals(currentDimension());
            String label = elsewhere ? pin.name() + " · " + PinEditScreen.dimensionName(pin.dimension()) : pin.name();
            String name = font.plainSubstrByWidth(label, PANEL_W - 24);
            g.drawString(font, name, 18, y + 1, pin.stale() || elsewhere ? TEXT_DIM : TEXT, false);
        }
        if (listed.size() > rows) {
            String more = (listScroll + 1) + "-" + Math.min(listed.size(), listScroll + rows) + " / " + listed.size();
            g.drawString(font, more, 6, height - 12, TEXT_DIM, false);
        }
    }

    private void drawFooter(GuiGraphics g, int mouseX, int mouseY) {
        Component line;
        int color = TEXT_DIM;
        if (status != null && System.currentTimeMillis() < statusUntil) {
            line = status;
            color = Palette.STATUS;
        } else {
            line = Component.translatable("screen.homebound.hint");
        }
        int y = height - 12;
        g.fill(view.left(), y - 3, view.right(), height, Palette.FOOTER_BG);
        g.drawString(font, line, view.left() + 6, y, color, false);

        if (view.contains(mouseX, mouseY) && mouseY < y - 3) {
            String coords = String.format(Locale.ROOT, "%d, %d",
                    (int) Math.floor(view.toWorldX(mouseX)), (int) Math.floor(view.toWorldZ(mouseY)));
            g.drawString(font, coords, view.right() - 6 - font.width(coords), y, TEXT_DIM, false);
        }
    }

    private List<Component> pinTooltip(Pin pin) {
        Component name = Component.literal(pin.name()).withStyle(ChatFormatting.WHITE);
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        if (player == null) {
            return List.of(name);
        }
        int distance = (int) Math.round(distanceTo(pin));
        Component dist = Component.translatable("screen.homebound.distance", distance).withStyle(ChatFormatting.GRAY);
        if (pin.stale()) {
            return List.of(name, dist, Component.translatable("screen.homebound.stale").withStyle(ChatFormatting.RED));
        }
        return List.of(name, dist);
    }

    // ---- input -------------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        setFocused(null); // clicking anywhere else takes focus away from the search box

        if (mouseX < PANEL_W) {
            int row = (int) Math.floor((mouseY - LIST_TOP + 1) / ROW_H);
            int index = listScroll + row;
            if (mouseY >= LIST_TOP - 1 && row < visibleRows() && index < listed.size()) {
                Pin pin = listed.get(index);
                selectedPinId = pin.id();
                if (pin.dimension().equals(currentDimension())) {
                    view.centerOn(pin.x() + 0.5, pin.z() + 0.5);
                }
            }
            return true;
        }
        if (!view.contains(mouseX, mouseY)) {
            return false;
        }
        if (inCard(mouseX, mouseY)) {
            return true; // clicks on the card background don't pan the map or select a pin
        }

        String dim = currentDimension();
        if (button == 0) {
            Pin pin = pinAt(dim, mouseX, mouseY);
            if (pin != null) {
                selectedPinId = pin.id();
            } else {
                dragging = true;
            }
            return true;
        }
        if (button == 1) {
            newPinAt(dim, view.toWorldX(mouseX), view.toWorldZ(mouseY));
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (dragging && button == 0) {
            view.panBy(dragX, dragY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) {
            dragging = false;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (mouseX < PANEL_W) {
            listScroll -= (int) Math.signum(delta) * 3;
            return true;
        }
        if (view.contains(mouseX, mouseY)) {
            view.zoomAt(delta > 0 ? ZOOM_STEP : 1 / ZOOM_STEP, mouseX, mouseY);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // Pressing the map key again closes the map, unless the player is typing in the search box.
        if (getFocused() != search && KeyBindings.OPEN_MAP.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // ---- actions -----------------------------------------------------------------------------

    private void centerOnPlayer() {
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        if (player != null) {
            view.centerOn(player.getX(), player.getZ());
        }
    }

    private void pinHere() {
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        if (player == null || minecraft == null) {
            return;
        }
        minecraft.setScreen(PinEditScreen.create(this, session, currentDimension(),
                player.getBlockX(), player.getBlockY(), player.getBlockZ()));
    }

    /** FR-03: right-clicking explored ground opens the new-pin dialog there. */
    private void newPinAt(String dim, double worldX, double worldZ) {
        int bx = (int) Math.floor(worldX);
        int bz = (int) Math.floor(worldZ);
        if (!session.data().isExplored(dim, ChunkKey.ofBlock(bx), ChunkKey.ofBlock(bz))) {
            showStatus(Component.translatable("screen.homebound.unexplored"));
            return;
        }
        if (minecraft == null || minecraft.level == null || minecraft.player == null) {
            return;
        }
        // Use the ground height if that chunk is loaded, otherwise the player's height.
        // MOTION_BLOCKING is one of the height maps the server actually sends to the client.
        int y = minecraft.level.hasChunk(bx >> 4, bz >> 4)
                ? minecraft.level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz)
                : minecraft.player.getBlockY();
        minecraft.setScreen(PinEditScreen.create(this, session, dim, bx, y, bz));
    }

    private void editSelected() {
        Pin pin = selectedPin();
        if (pin != null && minecraft != null) {
            minecraft.setScreen(PinEditScreen.edit(this, session, pin));
        }
    }

    /** WF-04: plan a route to the selected pin and preview it with Start / Cancel. */
    private void routeSelected() {
        Pin pin = selectedPin();
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        if (pin == null || player == null) {
            return;
        }
        preview = session.planRoute(pin.id(), currentDimension(), new Point(player.getX(), player.getY(), player.getZ()))
                .orElse(null);
        if (preview == null && !pin.dimension().equals(currentDimension())) {
            showStatus(Component.translatable("screen.homebound.no_portal", PinEditScreen.dimensionName(pin.dimension())));
        }
    }

    /** Starts the previewed route and closes the map so the HUD is visible. */
    private void startPreview() {
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        if (preview == null || player == null) {
            return;
        }
        RouteFollower started = session.startRoute(preview);
        if (started != null) {
            started.update(player.getX(), player.getZ());
        }
        preview = null;
        onClose();
    }

    /** FR-10: one click stops guidance; the HUD and route line are gone on the next frame. */
    private void cancelRoute() {
        if (session.cancelRoute()) {
            showStatus(Component.translatable("screen.homebound.route_cancelled"));
        }
    }

    /** Horizontal distance from the player to a pin, in blocks. */
    private double distanceTo(Pin pin) {
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        if (player == null) {
            return 0;
        }
        return Point.distance(player.getX(), player.getZ(), pin.x() + 0.5, pin.z() + 0.5);
    }

    private void showStatus(Component message) {
        status = message;
        statusUntil = System.currentTimeMillis() + STATUS_MS;
    }

    // ---- helpers -----------------------------------------------------------------------------

    private String currentDimension() {
        return minecraft == null || minecraft.level == null
                ? NavSession.OVERWORLD
                : minecraft.level.dimension().location().toString();
    }

    private Pin selectedPin() {
        if (selectedPinId == null) {
            return null;
        }
        Pin pin = session.findById(selectedPinId).orElse(null);
        if (pin == null) {
            selectedPinId = null;
            return null;
        }
        return pin;
    }

    /** The pin closest to the mouse within a few pixels, or null. */
    private Pin pinAt(String dim, double mouseX, double mouseY) {
        Pin best = null;
        double bestDist = PIN_HIT_RADIUS * PIN_HIT_RADIUS;
        for (Pin pin : session.pinsIn(dim)) {
            double dx = view.toScreenX(pin.x() + 0.5) - mouseX;
            double dy = view.toScreenY(pin.z() + 0.5) - mouseY;
            double d = dx * dx + dy * dy;
            if (d <= bestDist) {
                bestDist = d;
                best = pin;
            }
        }
        return best;
    }

    private int visibleRows() {
        return Math.max(1, (height - LIST_TOP - 16) / ROW_H);
    }
}
