package com.homebound.core.ui;

/**
 * Every color HomeBound draws with (ARGB). Most of them are Minecraft's own: the map parchment, the grey
 * inventory panel and its label gray, the tooltip box, the dark advancement toast. The route and its
 * directions banner borrow a navigation app's blue line and green card. They live here so the
 * contrast test checks the real values.
 */
public final class Palette {
    // map
    public static final int PARCHMENT = 0xFFD6BE96;
    // darkest and brightest colors a vanilla map pixel can have (black wool in shadow, lit snow)
    public static final int MAP_DARKEST = 0xFF0D0D0D;
    public static final int MAP_BRIGHTEST = 0xFFFFFFFF;
    public static final int OUTLINE = 0xFF000000;
    public static final int TRAIL = 0xFFFFFFFF;
    // the route is drawn like a navigation app line: blue with a dark navy edge
    public static final int ROUTE = 0xFF4285F4;
    public static final int ROUTE_CASING = 0xFF0D3C84;
    public static final int PORTAL = 0xFFB46CFF;
    // chunks explored before the map was painted (older saves)
    public static final int UNPAINTED = 0x40805A2C;
    // behind pin names on the map and over pins in the world, like a vanilla name tag but darker
    public static final int LABEL_BG = 0xA0000000;

    // the grey vanilla panel (inventory / demo screen)
    public static final int PANEL = 0xFFC6C6C6;
    public static final int PANEL_TEXT = 0xFF404040;
    public static final int PANEL_TEXT_DIM = 0xFF5E4A2E;
    public static final int ROW_SELECTED = 0x80FFFFFF;
    public static final int ROW_HOVER = 0x40FFFFFF;
    public static final int STATUS = 0xFF8B1A10;
    public static final int SLOT = 0xFF8B8B8B;
    public static final int SLOT_SHADOW = 0xFF373737;
    public static final int SLOT_LIGHT = 0xFFFFFFFF;
    public static final int SLOT_PICKED = 0xFFFFFFFF;

    // white text with shadow, used over the dimmed world and on vanilla buttons
    public static final int TEXT = 0xFFFFFFFF;

    // the directions banner (route HUD): green card with the turn, darker strip with the destination
    public static final int NAV_GREEN = 0xFF188038;
    public static final int NAV_GREEN_DARK = 0xFF0D652D;
    public static final int NAV_TEXT_DIM = 0xFFCEEAD6;

    // the dark advancement toast
    public static final int TOAST_BG = 0xFF212121;
    public static final int TOAST_TITLE = 0xFFFFFF00;

    private Palette() {
    }
}
