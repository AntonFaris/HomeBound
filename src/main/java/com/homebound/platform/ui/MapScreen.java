package com.homebound.platform.ui;

import com.homebound.core.NavSession;
import com.homebound.core.map.MapTiles;
import com.homebound.core.map.MapViewport;
import com.homebound.core.model.Breadcrumb;
import com.homebound.core.model.ChunkKey;
import com.homebound.core.model.Pin;
import com.homebound.core.route.Guidance;
import com.homebound.core.route.Point;
import com.homebound.core.route.Route;
import com.homebound.core.route.RouteFollower;
import com.homebound.core.ui.Palette;
import com.homebound.platform.Ground;
import com.homebound.platform.KeyBindings;
import com.homebound.platform.map.MapTextures;
import com.homebound.platform.map.PinLook;
import com.mojang.math.Axis;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The map: a sheet of vanilla map parchment showing every explored block the way a map item
 * would, with vanilla map markers for the player and the pins. The pin list sits on the grey inventory panel.
 */
public final class MapScreen extends Screen {
    private static final int PAD = 6;
    private static final int PANEL_W = 150;
    private static final int TOP_BAR = PAD + 24;
    private static final int LIST_TOP = 44;
    private static final int ROW_H = 20;
    private static final int HINT_H = 34;
    private static final int CARD_H = 28;
    private static final int CARD_BUTTON_W = 76;
    private static final int FRAME_INSET = 9;
    private static final double ZOOM_STEP = 1.25;
    private static final double PIN_HIT = 8;
    private static final long STATUS_MS = 3000;

    private final NavSession session;
    private final MapTiles tiles;
    private final MapTextures textures;
    private final MapViewport view = new MapViewport();
    private static double lastZoom = MapViewport.DEFAULT_ZOOM;
    private boolean centered;
    private EditBox search;
    private String searchText = "";
    private Button routeButton;
    private Button startButton;
    private Button cancelRouteButton;
    private Button editButton;
    private Button closePreviewButton;
    // a planned route shown on the map with a Start button, not running yet
    private Route preview;
    private String selectedPinId;
    private List<Pin> listed = List.of();
    private int listScroll;
    private boolean dragging;
    private Component status;
    private long statusUntil;

    public MapScreen(NavSession session, MapTiles tiles, MapTextures textures) {
        super(Component.translatable("screen.homebound.map"));
        this.session = session;
        this.tiles = tiles;
        this.textures = textures;
    }

    // layout

    private int frameLeft() {
        return PAD + PANEL_W + PAD;
    }

    private int cardLeft() {
        return view.left() + 4;
    }

    private int cardRight() {
        return view.right() - 4;
    }

    private int cardTop() {
        return view.bottom() - CARD_H - 4;
    }

    private int listBottom() {
        return height - PAD - HINT_H;
    }

    private int visibleRows() {
        return Math.max(1, (listBottom() - (PAD + LIST_TOP)) / ROW_H);
    }

    @Override
    protected void init() {
        view.setArea(frameLeft() + FRAME_INSET, TOP_BAR + FRAME_INSET, width - PAD - FRAME_INSET, height - PAD - FRAME_INSET);
        if (!centered) {
            view.zoomCentered(lastZoom / view.zoom());
            centerOnPlayer();
            centered = true;
        }

        search = new EditBox(font, PAD + 8, PAD + 20, PANEL_W - 16, 14, Component.translatable("screen.homebound.search"));
        search.setHint(Component.translatable("screen.homebound.search").withStyle(ChatFormatting.DARK_GRAY));
        search.setMaxLength(32);
        search.setValue(searchText);
        search.setResponder(text -> {
            searchText = text;
            listScroll = 0;
        });
        addRenderableWidget(search);

        int x = width - PAD;
        int y = PAD;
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
        x -= 66;
        addRenderableWidget(Button.builder(Component.translatable("screen.homebound.settings"), b -> {
            if (minecraft != null) {
                minecraft.setScreen(new SettingsScreen(this));
            }
        }).bounds(x, y, 64, 20).build());

        int slotB = cardRight() - 5 - CARD_BUTTON_W;
        int slotA = slotB - 3 - CARD_BUTTON_W;
        int by = cardTop() + 4;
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

    @Override
    public void removed() {
        lastZoom = view.zoom(); // the next map opens at the same zoom
    }

    void select(String pinId) {
        selectedPinId = pinId;
    }

    // drawing

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        String dim = currentDimension();
        listed = new ArrayList<>(session.searchPins(dim, searchText));
        listed.addAll(session.searchPinsElsewhere(dim, searchText));
        Pin selected = selectedPin();
        if (preview != null && (selected == null || !preview.pinId().equals(selected.id()))) {
            preview = null;
        }
        Component cardText = updateCard(dim, selected);

        renderBackground(g);
        Vanilla.parchment(g, frameLeft(), TOP_BAR, width - PAD - frameLeft(), height - PAD - TOP_BAR);
        g.drawString(font, PinEditScreen.dimensionName(dim), frameLeft() + 2, PAD + 6, Palette.TEXT, true);

        g.enableScissor(view.left(), view.top(), view.right(), view.bottom());
        drawTerrain(g, dim);
        drawTrail(g, dim);
        drawRoute(g, dim);
        drawPortals(g, dim);
        Pin hovered = view.contains(mouseX, mouseY) && !inCard(mouseX, mouseY) ? pinAt(dim, mouseX, mouseY) : null;
        drawPins(g, dim, selected, hovered);
        drawPlayer(g, partialTick);
        if (view.contains(mouseX, mouseY) && hovered == null && !inCard(mouseX, mouseY)) {
            String coords = String.format(Locale.ROOT, "%d, %d",
                    (int) Math.floor(view.toWorldX(mouseX)), (int) Math.floor(view.toWorldZ(mouseY)));
            label(g, coords, view.left() + 4 + font.width(coords) / 2, view.top() + 4);
        }
        g.disableScissor();

        drawPanel(g, mouseX, mouseY, selected);
        if (cardText != null) {
            drawCard(g, cardText, selected);
        }
        super.render(g, mouseX, mouseY, partialTick);

        if (hovered != null) {
            g.renderComponentTooltip(font, pinTooltip(hovered), mouseX, mouseY);
        }
    }

    // the painted map, one texture per 8 x 8 chunk region, plus explored chunks that haven't been painted yet
    private void drawTerrain(GuiGraphics g, String dim) {
        int size = MapTiles.REGION_PIXELS;
        int rx0 = Math.floorDiv((int) Math.floor(view.toWorldX(view.left())), size);
        int rx1 = Math.floorDiv((int) Math.floor(view.toWorldX(view.right())), size);
        int rz0 = Math.floorDiv((int) Math.floor(view.toWorldZ(view.top())), size);
        int rz1 = Math.floorDiv((int) Math.floor(view.toWorldZ(view.bottom())), size);
        float zoom = (float) view.zoom();
        for (int rz = rz0; rz <= rz1; rz++) {
            for (int rx = rx0; rx <= rx1; rx++) {
                long region = ChunkKey.pack(rx, rz);
                if (tiles.stamp(dim, region) == 0) {
                    continue;
                }
                ResourceLocation id = textures.get(tiles, dim, region);
                g.pose().pushPose();
                g.pose().translate(view.toScreenX(rx * size), view.toScreenY(rz * size), 0);
                g.pose().scale(zoom, zoom, 1);
                g.blit(id, 0, 0, 0, 0f, 0f, size, size, size, size);
                g.pose().popPose();
            }
        }

        Set<Long> explored = session.data().exploredOrEmpty(dim);
        int cx0 = rx0 * MapTiles.REGION_CHUNKS;
        int cz0 = rz0 * MapTiles.REGION_CHUNKS;
        int cx1 = rx1 * MapTiles.REGION_CHUNKS + MapTiles.REGION_CHUNKS - 1;
        int cz1 = rz1 * MapTiles.REGION_CHUNKS + MapTiles.REGION_CHUNKS - 1;
        long visible = (long) (cx1 - cx0 + 1) * (cz1 - cz0 + 1);
        if (visible > explored.size()) {
            for (long key : explored) {
                unpainted(g, dim, key);
            }
        } else {
            for (int cz = cz0; cz <= cz1; cz++) {
                for (int cx = cx0; cx <= cx1; cx++) {
                    long key = ChunkKey.pack(cx, cz);
                    if (explored.contains(key)) {
                        unpainted(g, dim, key);
                    }
                }
            }
        }
    }

    // explored before the map was painted (older saves): a faint wash so the area still shows as visited
    private void unpainted(GuiGraphics g, String dim, long key) {
        if (tiles.get(dim, key) != null) {
            return;
        }
        int bx = ChunkKey.x(key) * 16;
        int bz = ChunkKey.z(key) * 16;
        int x0 = (int) Math.floor(view.toScreenX(bx));
        int x1 = (int) Math.floor(view.toScreenX(bx + 16));
        int y0 = (int) Math.floor(view.toScreenY(bz));
        int y1 = (int) Math.floor(view.toScreenY(bz + 16));
        if (x1 >= view.left() && x0 <= view.right() && y1 >= view.top() && y0 <= view.bottom()) {
            g.fill(x0, y0, x1, y1, Palette.UNPAINTED);
        }
    }

    private void drawTrail(GuiGraphics g, String dim) {
        for (Breadcrumb b : session.data().breadcrumbsOrEmpty(dim)) {
            int sx = (int) Math.floor(view.toScreenX(b.x() + 0.5));
            int sy = (int) Math.floor(view.toScreenY(b.z() + 0.5));
            if (view.contains(sx, sy)) {
                g.fill(sx - 2, sy - 2, sx + 2, sy + 2, Palette.OUTLINE);
                g.fill(sx - 1, sy - 1, sx + 1, sy + 1, Palette.TRAIL);
            }
        }
    }

    private void drawRoute(GuiGraphics g, String dim) {
        Route route = preview;
        RouteFollower active = session.activeRoute();
        if (route == null && active != null && active.route().dimension().equals(dim)) {
            route = active.route();
        }
        if (route == null || !route.dimension().equals(dim)) {
            return;
        }
        List<Point> pts = route.points();
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < pts.size() - 1; i++) {
                line(g, view.toScreenX(pts.get(i).x()), view.toScreenY(pts.get(i).z()),
                        view.toScreenX(pts.get(i + 1).x()), view.toScreenY(pts.get(i + 1).z()),
                        pass == 0 ? 3 : 2, pass == 0 ? Palette.ROUTE_CASING : Palette.ROUTE);
            }
        }
        if (route.viaPortal()) {
            Point end = route.end();
            Vanilla.icon(g, Vanilla.ICON_RED_X, (int) view.toScreenX(end.x()), (int) view.toScreenY(end.z()), 12);
        }
    }

    private static void line(GuiGraphics g, double x1, double y1, double x2, double y2, int halfWidth, int color) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double len = Math.sqrt(dx * dx + dy * dy);
        if (len < 0.5) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(x1, y1, 0);
        g.pose().mulPose(Axis.ZP.rotation((float) Math.atan2(dy, dx)));
        g.fill(-halfWidth, -halfWidth, (int) Math.ceil(len) + halfWidth, halfWidth + 1, color);
        g.pose().popPose();
    }

    private void drawPortals(GuiGraphics g, String dim) {
        for (Point p : session.portalsIn(dim)) {
            int sx = (int) Math.floor(view.toScreenX(p.x()));
            int sy = (int) Math.floor(view.toScreenY(p.z()));
            if (view.contains(sx, sy)) {
                g.fill(sx - 3, sy - 4, sx + 3, sy + 4, Palette.OUTLINE);
                g.fill(sx - 2, sy - 3, sx + 2, sy + 3, Palette.PORTAL);
            }
        }
    }

    private void drawPins(GuiGraphics g, String dim, Pin selected, Pin hovered) {
        List<Pin> pins = session.pinsIn(dim);
        List<Pin> order = new ArrayList<>();
        for (Pin pin : pins) {
            if (pin != selected && pin != hovered) {
                order.add(pin);
            }
        }
        if (hovered != null && hovered != selected) {
            order.add(hovered);
        }
        if (selected != null && selected.dimension().equals(dim)) {
            order.add(selected);
        }
        // names go under the marker, or above it if that spot would cover another name or marker. The
        // selected / hovered name is always drawn; the rest are left out when both spots are taken
        boolean names = view.zoom() >= 2 || pins.size() <= 12;
        List<int[]> taken = new ArrayList<>();
        for (Pin pin : order) {
            int half = pin == selected || pin == hovered ? 8 : 6;
            taken.add(new int[]{screenX(pin) - half, screenY(pin) - half, screenX(pin) + half, screenY(pin) + half});
        }
        for (int i = order.size() - 1; i >= 0; i--) {
            Pin pin = order.get(i);
            boolean always = pin == selected || pin == hovered;
            if (!always && !names) {
                continue;
            }
            int w = font.width(pin.name()) + 4;
            int below = screenY(pin) + (always ? 10 : 8);
            int[] box = labelBox(pin, w, below);
            if (overlaps(box, taken)) {
                int[] above = labelBox(pin, w, screenY(pin) - (always ? 10 : 8) - 10);
                if (!overlaps(above, taken)) {
                    box = above;
                } else if (!always) {
                    continue;
                }
            }
            taken.add(box);
            label(g, pin.name(), screenX(pin), box[1]);
        }

        // markers go on top of the names so a name never hides a pin
        for (Pin pin : order) {
            boolean big = pin == selected || pin == hovered;
            if (pin.stale()) {
                g.setColor(1f, 1f, 1f, 0.45f);
            }
            Vanilla.icon(g, PinLook.mapIcon(pin), screenX(pin), screenY(pin), big ? 16 : 12);
            g.setColor(1f, 1f, 1f, 1f);
        }
    }

    private int[] labelBox(Pin pin, int w, int top) {
        return new int[]{screenX(pin) - w / 2, top, screenX(pin) + w / 2, top + 10};
    }

    private static boolean overlaps(int[] box, List<int[]> taken) {
        return taken.stream().anyMatch(t -> box[0] < t[2] && t[0] < box[2] && box[1] < t[3] && t[1] < box[3]);
    }

    private int screenX(Pin pin) {
        return (int) Math.floor(view.toScreenX(pin.x() + 0.5));
    }

    private int screenY(Pin pin) {
        return (int) Math.floor(view.toScreenY(pin.z() + 0.5));
    }

    // white text on a dark strip, like the names under banners on a vanilla map
    private void label(GuiGraphics g, String text, int cx, int top) {
        int w = font.width(text);
        g.fill(cx - w / 2 - 2, top, cx + w - w / 2 + 1, top + 10, Palette.LABEL_BG);
        g.drawString(font, text, cx - w / 2, top + 1, Palette.TEXT, false);
    }

    private void drawPlayer(GuiGraphics g, float partialTick) {
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        if (player == null) {
            return;
        }
        double sx = view.toScreenX(player.getX());
        double sy = view.toScreenY(player.getZ());
        if (!view.contains(sx, sy)) {
            int cx = (int) Math.max(view.left() + 5, Math.min(view.right() - 5, sx));
            int cy = (int) Math.max(view.top() + 5, Math.min(view.bottom() - 5, sy));
            Vanilla.icon(g, Vanilla.ICON_PLAYER_OFF_MAP, cx, cy, 12);
            return;
        }
        g.pose().pushPose();
        g.pose().translate(sx, sy, 0);
        // yaw 0 faces south (down the map); the marker points up, so turn it half way round
        g.pose().mulPose(Axis.ZP.rotationDegrees(player.getViewYRot(partialTick) + 180f));
        Vanilla.iconAtOrigin(g, Vanilla.ICON_PLAYER, 16);
        g.pose().popPose();
    }

    // the route card along the bottom of the map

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
            Guidance guidance = active.latest();
            long left = Math.round(guidance != null ? guidance.remaining() : active.route().length());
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

    private void drawCard(GuiGraphics g, Component text, Pin selected) {
        int left = cardLeft();
        int top = cardTop();
        Vanilla.panel(g, left, top, cardRight() - left, CARD_H);
        Pin shown = selected;
        if (shown == null && session.activeRoute() != null) {
            shown = session.findById(session.activeRoute().route().pinId()).orElse(null);
        }
        int textX = left + 8;
        if (shown != null) {
            g.renderItem(PinLook.item(shown), left + 6, top + 6);
            textX = left + 26;
        }
        int buttons = (routeButton.visible || startButton.visible || cancelRouteButton.visible ? CARD_BUTTON_W + 3 : 0)
                + (editButton.visible || closePreviewButton.visible ? CARD_BUTTON_W + 5 : 0);
        int room = Math.max(20, cardRight() - buttons - textX - 6);
        List<FormattedCharSequence> lines = font.split(text, room);
        if (lines.size() == 1) {
            g.drawString(font, lines.get(0), textX, top + 10, Palette.PANEL_TEXT, false);
        } else {
            g.drawString(font, lines.get(0), textX, top + 5, Palette.PANEL_TEXT, false);
            g.drawString(font, lines.get(1), textX, top + 15, Palette.PANEL_TEXT, false);
        }
    }

    private boolean inCard(double mouseX, double mouseY) {
        return (preview != null || selectedPin() != null || session.activeRoute() != null)
                && mouseX >= cardLeft() && mouseX < cardRight() && mouseY >= cardTop() && mouseY < cardTop() + CARD_H;
    }

    // the pin list on the left

    private void drawPanel(GuiGraphics g, int mouseX, int mouseY, Pin selected) {
        int left = PAD;
        int top = PAD;
        Vanilla.panel(g, left, top, PANEL_W, height - 2 * PAD);
        g.drawString(font, Component.translatable("screen.homebound.pins", listed.size()), left + 8, top + 8, Palette.PANEL_TEXT, false);

        int rows = visibleRows();
        listScroll = Math.max(0, Math.min(listScroll, listed.size() - rows));
        int listTop = top + LIST_TOP;
        if (listed.isEmpty()) {
            String key = searchText.isBlank() ? "screen.homebound.no_pins" : "screen.homebound.no_matches";
            g.drawString(font, Component.translatable(key), left + 8, listTop + 6, Palette.PANEL_TEXT_DIM, false);
        }
        String dim = currentDimension();
        for (int i = 0; i < rows && listScroll + i < listed.size(); i++) {
            Pin pin = listed.get(listScroll + i);
            int y = listTop + i * ROW_H;
            boolean hover = mouseX >= left + 4 && mouseX < left + PANEL_W - 4 && mouseY >= y && mouseY < y + ROW_H;
            if (pin == selected) {
                g.fill(left + 4, y, left + PANEL_W - 4, y + ROW_H, Palette.ROW_SELECTED);
            } else if (hover) {
                g.fill(left + 4, y, left + PANEL_W - 4, y + ROW_H, Palette.ROW_HOVER);
            }
            g.renderItem(PinLook.item(pin), left + 7, y + 2);
            boolean elsewhere = !pin.dimension().equals(dim);
            String label = elsewhere ? pin.name() + " · " + PinEditScreen.dimensionName(pin.dimension()) : pin.name();
            int color = pin.stale() || elsewhere ? Palette.PANEL_TEXT_DIM : Palette.PANEL_TEXT;
            g.drawString(font, font.plainSubstrByWidth(label, PANEL_W - 38), left + 27, y + 6, color, false);
        }
        if (listed.size() > rows) {
            String more = (listScroll + 1) + "-" + Math.min(listed.size(), listScroll + rows) + " / " + listed.size();
            g.drawString(font, more, left + PANEL_W - 8 - font.width(more), top + 8, Palette.PANEL_TEXT_DIM, false);
        }

        boolean showStatus = status != null && System.currentTimeMillis() < statusUntil;
        Component hint = showStatus ? status : Component.translatable("screen.homebound.hint");
        int y = listBottom() + 2;
        for (FormattedCharSequence line : font.split(hint, PANEL_W - 16)) {
            g.drawString(font, line, left + 8, y, showStatus ? Palette.STATUS : Palette.PANEL_TEXT_DIM, false);
            y += 9;
        }
    }

    private List<Component> pinTooltip(Pin pin) {
        Component name = Component.literal(pin.name()).withStyle(ChatFormatting.WHITE);
        Component dist = Component.translatable("screen.homebound.distance", Math.round(distanceTo(pin))).withStyle(ChatFormatting.GRAY);
        if (pin.stale()) {
            return List.of(name, dist, Component.translatable("screen.homebound.stale").withStyle(ChatFormatting.RED));
        }
        return List.of(name, dist);
    }

    // input

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        setFocused(null);

        if (mouseX < PAD + PANEL_W) {
            int listTop = PAD + LIST_TOP;
            int row = (int) Math.floor((mouseY - listTop) / ROW_H);
            int index = listScroll + row;
            if (mouseY >= listTop && row < visibleRows() && index < listed.size()) {
                Pin pin = listed.get(index);
                selectedPinId = pin.id();
                if (pin.dimension().equals(currentDimension())) {
                    view.centerOn(pin.x() + 0.5, pin.z() + 0.5);
                }
            }
            return true;
        }
        if (!view.contains(mouseX, mouseY) || inCard(mouseX, mouseY)) {
            return false;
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
        if (mouseX < PAD + PANEL_W) {
            listScroll -= (int) Math.signum(delta) * 2;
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
        // the map key closes the map again, unless the player is typing in the search box
        if (getFocused() != search && KeyBindings.OPEN_MAP.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // actions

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

    // right-clicking explored ground opens the new-pin dialog there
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
        LocalPlayer player = minecraft.player;
        int y;
        if (minecraft.level.hasChunk(bx >> 4, bz >> 4)) {
            boolean underground = Ground.isUnderground(minecraft.level, player.getX(), player.getY(), player.getZ());
            y = Ground.at(minecraft.level, bx, bz, player.getBlockY(), underground);
        } else {
            int known = tiles.height(dim, bx, bz);
            y = known == MapTiles.NO_HEIGHT ? player.getBlockY() : known;
        }
        minecraft.setScreen(PinEditScreen.create(this, session, dim, bx, y, bz));
    }

    private void editSelected() {
        Pin pin = selectedPin();
        if (pin != null && minecraft != null) {
            minecraft.setScreen(PinEditScreen.edit(this, session, pin));
        }
    }

    // plan a route to the selected pin and show it with Start / Cancel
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

    // one click stops guidance; the HUD and route line are gone on the next frame
    private void cancelRoute() {
        if (session.cancelRoute()) {
            showStatus(Component.translatable("screen.homebound.route_cancelled"));
        }
    }

    private double distanceTo(Pin pin) {
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        return player == null ? 0 : Point.distance(player.getX(), player.getZ(), pin.x() + 0.5, pin.z() + 0.5);
    }

    private void showStatus(Component message) {
        status = message;
        statusUntil = System.currentTimeMillis() + STATUS_MS;
    }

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
        }
        return pin;
    }

    private Pin pinAt(String dim, double mouseX, double mouseY) {
        Pin best = null;
        double bestDist = PIN_HIT * PIN_HIT;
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
}
