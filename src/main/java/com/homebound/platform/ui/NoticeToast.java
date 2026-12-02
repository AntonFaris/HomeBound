package com.homebound.platform.ui;

import com.homebound.core.ui.Palette;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.network.chat.Component;

/** A small top-right pop-up for route events (FR-08 reroute / arrival) and the FR-12 notice. */
public final class NoticeToast implements Toast {
    private static final long DISPLAY_MS = 4000;

    private final Component title;
    private final Component detail;
    private final int accent;

    private NoticeToast(Component title, Component detail, int accent) {
        this.title = title;
        this.detail = detail;
        this.accent = accent;
    }

    /** Shows a toast; {@code detail} may be null. {@code accent} colors the stripe on the left. */
    public static void show(Component title, Component detail, int accent) {
        Minecraft.getInstance().getToasts().addToast(new NoticeToast(title, detail, accent));
    }

    @Override
    public Visibility render(GuiGraphics g, ToastComponent toasts, long timeMs) {
        int w = width();
        int h = height();
        g.fill(0, 0, w, h, Palette.BORDER);
        g.fill(1, 1, w - 1, h - 1, Palette.DIALOG_BG);
        g.fill(1, 1, 4, h - 1, accent);
        Font font = toasts.getMinecraft().font;
        int textY = detail == null ? 12 : 7;
        g.drawString(font, font.plainSubstrByWidth(title.getString(), w - 16), 10, textY, Palette.TEXT, false);
        if (detail != null) {
            g.drawString(font, font.plainSubstrByWidth(detail.getString(), w - 16), 10, 18, Palette.TEXT_DIM, false);
        }
        return timeMs >= DISPLAY_MS * toasts.getNotificationDisplayTimeMultiplier() ? Visibility.HIDE : Visibility.SHOW;
    }
}
