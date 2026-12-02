package com.homebound.platform.ui;

import com.homebound.core.NavSession;
import com.homebound.core.map.MapViewport;
import com.homebound.core.model.Breadcrumb;
import com.homebound.core.model.ChunkKey;
import com.homebound.core.model.Pin;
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

import java.util.List;
import java.util.Locale;

/**
 * The full-screen map (FR-06, WF-02). A simple grid: explored chunks are light, unexplored stay dark.
 * Shows the breadcrumb trail, the player's position and heading, and the pins in the current dimension.
 * A side panel lists the pins with a search box.
 */
public final class MapScreen extends Screen {
    private static final int PANEL_W = 150;
    private static final int LIST_TOP = 44;
    private static final int ROW_H = 12;

    private static final int UNEXPLORED = 0xFF16181B;
    private static final int EXPLORED = 0xFFB8B29A;
    private static final int TRAIL = 0xFF1E4F8C;
    private static final int PANEL_BG = 0xF0101214;
    private static final int TEXT = 0xFFFFFFFF;
    private static final int TEXT_DIM = 0xFF9A9A9A;
    private static final int OUTLINE = 0xFF000000;

    private static final double ZOOM_STEP = 1.25;
    private static final double PIN_HIT_RADIUS = 6;
    private static final long STATUS_MS = 2500;

    private final NavSession session;
    private final MapViewport view = new MapViewport();
    private boolean centered;
    private EditBox search;
    private String searchText = "";
    private Button editButton;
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
        editButton = addRenderableWidget(Button.builder(Component.translatable("screen.homebound.edit_pin"), b -> editSelected())
                .bounds(x, y, 64, 20).build());
        x -= 66;
        addRenderableWidget(Button.builder(Component.translatable("screen.homebound.pin_here"), b -> pinHere())
                .bounds(x, y, 64, 20)
                .tooltip(Tooltip.create(Component.translatable("screen.homebound.pin_here.tooltip"))).build());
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
        listed = session.searchPins(dim, searchText);
        Pin selected = selectedPin();
        editButton.active = selected != null;

        g.fill(0, 0, width, height, UNEXPLORED);
        g.enableScissor(view.left(), view.top(), view.right(), view.bottom());
        drawExplored(g, dim);
        drawTrail(g, dim);
        Pin hovered = view.contains(mouseX, mouseY) ? pinAt(dim, mouseX, mouseY) : null;
        drawPins(g, dim, selected, hovered);
        drawPlayer(g);
        g.disableScissor();

        drawPanel(g, mouseX, mouseY, selected);
        drawFooter(g, mouseX, mouseY);
        super.render(g, mouseX, mouseY, partialTick);

        if (hovered != null) {
            g.renderComponentTooltip(font, pinTooltip(hovered), mouseX, mouseY);
        }
    }

    private void drawExplored(GuiGraphics g, String dim) {
        for (long key : session.data().exploredOrEmpty(dim)) {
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
            g.fill(x0, y0, x1, y1, EXPLORED);
        }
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
                g.drawString(font, pin.name(), sx + r + 5, sy - 4, TEXT, true);
            }
        }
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
        g.fill(0, 0, PANEL_W, height, PANEL_BG);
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
                g.fill(2, y - 1, PANEL_W - 2, y + ROW_H - 1, 0x50FFFFFF);
            } else if (hover) {
                g.fill(2, y - 1, PANEL_W - 2, y + ROW_H - 1, 0x25FFFFFF);
            }
            g.fill(6, y + 1, 14, y + 9, OUTLINE);
            g.fill(7, y + 2, 13, y + 8, pin.color());
            String name = font.plainSubstrByWidth(pin.name(), PANEL_W - 24);
            g.drawString(font, name, 18, y + 1, pin.stale() ? TEXT_DIM : TEXT, false);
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
            color = 0xFFFFD866;
        } else {
            line = Component.translatable("screen.homebound.hint");
        }
        int y = height - 12;
        g.fill(view.left(), y - 3, view.right(), height, 0xA0000000);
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
        double dx = pin.x() + 0.5 - player.getX();
        double dz = pin.z() + 0.5 - player.getZ();
        int distance = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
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
                view.centerOn(pin.x() + 0.5, pin.z() + 0.5);
            }
            return true;
        }
        if (!view.contains(mouseX, mouseY)) {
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
        if (pin == null || !pin.dimension().equals(currentDimension())) {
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
