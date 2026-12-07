package com.homebound.platform.ui;

import com.homebound.HomeBound;
import com.homebound.core.NavSession;
import com.homebound.core.model.Pin;
import com.homebound.core.route.Guidance;
import com.homebound.core.route.RouteFollower;
import com.homebound.core.ui.Palette;
import com.homebound.platform.ClientEvents;
import com.homebound.platform.map.PinLook;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.gui.overlay.ForgeGui;

/**
 * The live route HUD (FR-05, WF-05) at the top of the screen, in a vanilla tooltip box: the green map
 * arrow turns to show which way to walk, then the destination, the distance left and the next turn.
 */
public final class RouteHud {
    private static final int WIDTH = 196;
    private static final int HEIGHT = 26;
    private static final int TOP = 6;
    private static final double TURN_NOW = 3.0;
    // closer than this, a pin far above or below gets a height hint instead of the turn text
    private static final double HEIGHT_HINT_RANGE = 16.0;
    private static final double PORTAL_NEAR = 4.0;

    private RouteHud() {
    }

    public static void render(ForgeGui gui, GuiGraphics g, float partialTick, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        NavSession session = ClientEvents.session();
        LocalPlayer player = mc.player;
        if (mc.options.hideGui || session == null || player == null || mc.level == null
                || mc.screen instanceof MapScreen || mc.screen instanceof PinEditScreen) {
            return;
        }
        RouteFollower follower = session.activeRoute();
        if (follower == null || !session.guidanceAllowed() || follower.latest() == null
                || !follower.route().dimension().equals(mc.level.dimension().location().toString())) {
            return;
        }
        Pin pin = session.findById(follower.route().pinId()).orElse(null);
        if (pin == null) {
            return;
        }
        try {
            draw(g, mc.font, player, partialTick, screenWidth, pin, follower);
        } catch (Exception e) {
            HomeBound.LOGGER.error("HomeBound HUD failed", e);
        }
    }

    private static void draw(GuiGraphics g, Font font, LocalPlayer player, float partialTick, int screenWidth,
                             Pin pin, RouteFollower follower) {
        Guidance guidance = follower.latest();
        int left = (screenWidth - WIDTH) / 2;
        TooltipRenderUtil.renderTooltipBackground(g, left, TOP, WIDTH, HEIGHT, 0);

        double angle = RouteFollower.relativeBearing(player.getViewYRot(partialTick),
                player.getX(), player.getZ(), guidance.target().x(), guidance.target().z());
        g.pose().pushPose();
        g.pose().translate(left + 10, TOP + HEIGHT / 2f, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees((float) angle));
        Vanilla.iconAtOrigin(g, Vanilla.ICON_GREEN_ARROW, 16);
        g.pose().popPose();

        g.renderItem(PinLook.item(pin), left + 22, TOP + 5);

        int textX = left + 42;
        String distance = Component.translatable("hud.homebound.blocks", Math.round(guidance.remaining())).getString();
        int distanceX = left + WIDTH - 2 - font.width(distance);
        String title = follower.route().viaPortal()
                ? Component.translatable("hud.homebound.via_portal", pin.name()).getString() : pin.name();
        g.drawString(font, font.plainSubstrByWidth(title, distanceX - textX - 6), textX, TOP + 3, Palette.TEXT, true);
        g.drawString(font, distance, distanceX, TOP + 3, Palette.TEXT_GOLD, true);
        g.drawString(font, nextStep(follower, guidance, pin.y() - player.getY()), textX, TOP + 15, Palette.TEXT_GRAY, true);
    }

    private static Component nextStep(RouteFollower follower, Guidance guidance, double heightToPin) {
        if (follower.route().viaPortal()) {
            return Component.translatable(guidance.remaining() < PORTAL_NEAR ? "hud.homebound.enter_portal" : "hud.homebound.to_portal");
        }
        if (guidance.remaining() < HEIGHT_HINT_RANGE && Math.abs(heightToPin) > NavSession.ARRIVAL_HEIGHT) {
            long blocks = Math.round(Math.abs(heightToPin));
            return Component.translatable(heightToPin < 0 ? "hud.homebound.below" : "hud.homebound.above", blocks);
        }
        if (!follower.route().usesTrail() && guidance.turn() == null) {
            return Component.translatable("hud.homebound.no_trail");
        }
        if (guidance.turn() == null) {
            return Component.translatable("hud.homebound.straight");
        }
        boolean left = guidance.turn() == Guidance.Turn.LEFT;
        if (guidance.turnDistance() < TURN_NOW) {
            return Component.translatable(left ? "hud.homebound.turn_left_now" : "hud.homebound.turn_right_now");
        }
        return Component.translatable(left ? "hud.homebound.turn_left" : "hud.homebound.turn_right",
                Math.round(guidance.turnDistance()));
    }
}
