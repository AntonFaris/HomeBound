package com.homebound.platform.ui;

import com.homebound.core.ui.Palette;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Route events (FR-08 reroute / arrival) and the FR-12 notice, drawn like a vanilla advancement toast. */
public final class NoticeToast implements Toast {
    private static final long DISPLAY_MS = 4000;

    private final Component title;
    private final Component detail;
    private final ItemStack icon;

    private NoticeToast(Component title, Component detail, ItemStack icon) {
        this.title = title;
        this.detail = detail;
        this.icon = icon;
    }

    /** {@code detail} may be null. */
    public static void show(Component title, Component detail, ItemStack icon) {
        Minecraft.getInstance().getToasts().addToast(new NoticeToast(title, detail, icon));
    }

    @Override
    public Visibility render(GuiGraphics g, ToastComponent toasts, long timeMs) {
        g.blit(TEXTURE, 0, 0, 0, 0, width(), height());
        g.renderFakeItem(icon, 8, 8);
        Font font = toasts.getMinecraft().font;
        if (detail == null) {
            g.drawString(font, font.plainSubstrByWidth(title.getString(), width() - 36), 30, 12, Palette.TOAST_TITLE, false);
        } else {
            g.drawString(font, font.plainSubstrByWidth(title.getString(), width() - 36), 30, 7, Palette.TOAST_TITLE, false);
            g.drawString(font, font.plainSubstrByWidth(detail.getString(), width() - 36), 30, 18, Palette.TEXT, false);
        }
        return timeMs >= DISPLAY_MS * toasts.getNotificationDisplayTimeMultiplier() ? Visibility.HIDE : Visibility.SHOW;
    }
}
