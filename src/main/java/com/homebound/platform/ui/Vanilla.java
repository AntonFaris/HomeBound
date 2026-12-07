package com.homebound.platform.ui;

import com.homebound.core.ui.Palette;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** Draws HomeBound's screens out of Minecraft's own textures: the grey panel, item slots, the map parchment. */
public final class Vanilla {
    public static final ResourceLocation PANEL = ResourceLocation.withDefaultNamespace("textures/gui/demo_background.png");
    public static final ResourceLocation MAP_BACKGROUND = ResourceLocation.withDefaultNamespace("textures/map/map_background.png");
    public static final ResourceLocation MAP_ICONS = ResourceLocation.withDefaultNamespace("textures/map/map_icons.png");

    // map_icons.png, 8 x 8 each
    public static final int ICON_PLAYER = 0;
    public static final int ICON_GREEN_ARROW = 1;
    public static final int ICON_TARGET_POINT = 5;
    public static final int ICON_PLAYER_OFF_MAP = 6;
    public static final int ICON_MANSION = 8;
    public static final int ICON_FIRST_BANNER = 10;
    public static final int ICON_RED_X = 26;

    // map_background.png is 64 x 64; the torn edge fits in the outer 8 pixels
    private static final int MAP_TEX = 64;
    private static final int EDGE = 8;

    private Vanilla() {
    }

    /** The grey bevelled panel behind inventories. */
    public static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.blitNineSliced(PANEL, x, y, w, h, 4, 248, 166, 0, 0);
    }

    /** An inventory slot, 18 x 18. */
    public static void slot(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, Palette.SLOT);
        g.fill(x, y, x + 17, y + 1, Palette.SLOT_SHADOW);
        g.fill(x, y, x + 1, y + 17, Palette.SLOT_SHADOW);
        g.fill(x + 1, y + 17, x + 18, y + 18, Palette.SLOT_LIGHT);
        g.fill(x + 17, y + 1, x + 18, y + 18, Palette.SLOT_LIGHT);
    }

    /** A sheet of map paper with the torn vanilla map border, any size. */
    public static void parchment(GuiGraphics g, int x, int y, int w, int h) {
        int mid = MAP_TEX - 2 * EDGE;
        g.fill(x + EDGE, y + EDGE, x + w - EDGE, y + h - EDGE, Palette.PARCHMENT);
        part(g, x, y, EDGE, EDGE, 0, 0);
        part(g, x + w - EDGE, y, EDGE, EDGE, MAP_TEX - EDGE, 0);
        part(g, x, y + h - EDGE, EDGE, EDGE, 0, MAP_TEX - EDGE);
        part(g, x + w - EDGE, y + h - EDGE, EDGE, EDGE, MAP_TEX - EDGE, MAP_TEX - EDGE);
        for (int dx = EDGE; dx < w - EDGE; dx += mid) {
            int len = Math.min(mid, w - EDGE - dx);
            part(g, x + dx, y, len, EDGE, EDGE, 0);
            part(g, x + dx, y + h - EDGE, len, EDGE, EDGE, MAP_TEX - EDGE);
        }
        for (int dy = EDGE; dy < h - EDGE; dy += mid) {
            int len = Math.min(mid, h - EDGE - dy);
            part(g, x, y + dy, EDGE, len, 0, EDGE);
            part(g, x + w - EDGE, y + dy, EDGE, len, MAP_TEX - EDGE, EDGE);
        }
    }

    private static void part(GuiGraphics g, int x, int y, int w, int h, int u, int v) {
        g.blit(MAP_BACKGROUND, x, y, u, v, w, h, MAP_TEX, MAP_TEX);
    }

    /** One vanilla map marker, centred on (cx, cy), {@code size} pixels across. */
    public static void icon(GuiGraphics g, int index, int cx, int cy, int size) {
        g.blit(MAP_ICONS, cx - size / 2, cy - size / 2, size, size, (index % 16) * 8, (index / 16) * 8f, 8, 8, 128, 128);
    }

    /** Same, but at the pose's origin, for rotated markers. */
    public static void iconAtOrigin(GuiGraphics g, int index, int size) {
        icon(g, index, 0, 0, size);
    }
}
