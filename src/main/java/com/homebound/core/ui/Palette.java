package com.homebound.core.ui;

/**
 * Every color the map, dialogs, HUD and toasts use (ARGB). Kept in pure Java so the contrast check
 * (NFR-07, {@code PaletteContrastTest}) can test the real values. Change a color here, not in a screen.
 */
public final class Palette {
    // Map
    public static final int UNEXPLORED = 0xFF16181B;
    public static final int EXPLORED = 0xFFB8B29A;
    public static final int TRAIL = 0xFF163A6B;
    public static final int ROUTE = 0xFFFF4FA8;
    public static final int OUTLINE = 0xFF000000;
    /** Portals the player has used, on the map (black-outlined like pins). */
    public static final int PORTAL = 0xFFB07CFF;
    /** Dark box behind the selected pin's name, so white text stays readable on light ground. */
    public static final int LABEL_BG = 0xC0000000;

    // Text
    public static final int TEXT = 0xFFFFFFFF;
    public static final int TEXT_DIM = 0xFF9A9A9A;
    public static final int STATUS = 0xFFFFD866;

    // Panels
    public static final int PANEL_BG = 0xF0101214;
    public static final int CARD_BG = 0xE0202326;
    public static final int BORDER = 0xFF5A5F66;
    public static final int FOOTER_BG = 0xE0000000;
    public static final int DIALOG_BG = 0xFF202326;
    /** Dims the map behind a dialog (no text is drawn directly on it). */
    public static final int BACKDROP = 0xA0000000;
    public static final int ROW_SELECTED = 0x50FFFFFF;
    public static final int ROW_HOVER = 0x25FFFFFF;

    // HUD (drawn over the game world, which can be any color)
    public static final int HUD_BG = 0xD8000000;
    public static final int HUD_TEXT_DIM = 0xFFBBBBBB;

    private Palette() {
    }
}
