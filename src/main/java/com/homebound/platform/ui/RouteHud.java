package com.homebound.platform.ui;

import com.homebound.HomeBound;
import com.homebound.core.NavSession;
import com.homebound.core.model.Pin;
import com.homebound.core.route.Guidance;
import com.homebound.core.route.RouteFollower;
import com.homebound.core.ui.Palette;
import com.homebound.platform.ClientEvents;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.gui.overlay.ForgeGui;

/**
 * The live route HUD (FR-05, WF-05), drawn at the top centre of the screen while a route is active:
 * an arrow pointing the way to go, the destination, the distance left, and the next turn.
 */
public final class RouteHud {
    private static final int WIDTH = 190;
    private static final int HEIGHT = 34;
    private static final int TOP = 4;
    private static final int BG = Palette.HUD_BG;
    private static final int TEXT = Palette.TEXT;
    private static final int TEXT_DIM = Palette.HUD_TEXT_DIM;
    private static final int ARROW = Palette.ROUTE;
    /** Turns closer than this are announced as "now". */
    private static final double TURN_NOW = 3.0;
    /** Closer than this (horizontally), a pin far above or below gets a height hint instead of the turn text. */
    private static final double HEIGHT_HINT_RANGE = 16.0;
    /** On a route to a portal, closer than this says "Walk into the portal". */
    private static final double PORTAL_NEAR = 4.0;

    private RouteHud() {
    }

    /** Registered as a Forge GUI overlay; signature matches {@code IGuiOverlay.render}. */
    public static void render(ForgeGui gui, GuiGraphics g, float partialTick, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        NavSession session = ClientEvents.session();
        LocalPlayer player = mc.player;
        if (mc.options.hideGui || session == null || player == null || mc.level == null) {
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
        g.fill(left, TOP, left + WIDTH, TOP + HEIGHT, BG);
        g.fill(left, TOP, left + 3, TOP + HEIGHT, pin.color()); // destination color stripe

        // Arrow: which way to walk, relative to where the player is looking.
        double angle = RouteFollower.relativeBearing(player.getViewYRot(partialTick),
                player.getX(), player.getZ(), guidance.target().x(), guidance.target().z());
        g.pose().pushPose();
        g.pose().translate(left + 20, TOP + HEIGHT / 2f, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees((float) angle));
        g.pose().scale(2f, 2f, 1f);
        drawArrow(g, Palette.OUTLINE, 1);
        drawArrow(g, ARROW, 0);
        g.pose().popPose();

        int textX = left + 40;
        int maxText = WIDTH - 46;
        String title = follower.route().viaPortal()
                ? Component.translatable("hud.homebound.via_portal", pin.name()).getString() : pin.name();
        String name = font.plainSubstrByWidth(title, maxText - 50);
        g.drawString(font, name, textX, TOP + 5, TEXT, false);
        String distance = Component.translatable("hud.homebound.blocks", Math.round(guidance.remaining())).getString();
        g.drawString(font, distance, left + WIDTH - 6 - font.width(distance), TOP + 5, TEXT, false);

        g.drawString(font, nextStep(follower, guidance, pin.y() - player.getY()), textX, TOP + 19, TEXT_DIM, false);
    }

    private static Component nextStep(RouteFollower follower, Guidance guidance, double heightToPin) {
        if (follower.route().viaPortal() && guidance.remaining() < PORTAL_NEAR) {
            return Component.translatable("hud.homebound.enter_portal");
        }
        if (follower.route().viaPortal()) {
            heightToPin = 0; // the pin is in another dimension; its height means nothing here
        }
        if (guidance.remaining() < HEIGHT_HINT_RANGE && Math.abs(heightToPin) > NavSession.ARRIVAL_HEIGHT) {
            long blocks = Math.round(Math.abs(heightToPin));
            return Component.translatable(heightToPin < 0 ? "hud.homebound.below" : "hud.homebound.above", blocks);
        }
        if (!follower.route().usesTrail()) {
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

    /** The same pointing-up triangle used on the map, centred on the origin. */
    private static void drawArrow(GuiGraphics g, int color, int grow) {
        for (int i = 0; i < 7; i++) {
            int halfWidth = i / 2 + grow;
            int top = -4 + i - (i == 0 ? grow : 0);
            int bottom = -3 + i + (i == 6 ? grow : 0);
            g.fill(-halfWidth, top, halfWidth + 1, bottom, color);
        }
    }
}
