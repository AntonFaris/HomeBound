package com.homebound.platform.ui;

import com.homebound.HomeBound;
import com.homebound.core.NavSession;
import com.homebound.core.model.Pin;
import com.homebound.core.route.Guidance;
import com.homebound.core.route.RouteFollower;
import com.homebound.core.ui.Palette;
import com.homebound.platform.ClientEvents;
import com.homebound.platform.map.PinLook;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import org.joml.Matrix4f;

/**
 * The live route HUD at the top of the screen, laid out like a navigation app: a green
 * card with a big white arrow that turns to show which way to walk and the next step, and a darker strip
 * underneath with the distance left and how the route was planned.
 */
public final class RouteHud {
    private static final int WIDTH = 232;
    private static final int CARD = 32;
    private static final int STRIP = 14;
    private static final int TOP = 6;
    private static final float ARROW = 10;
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
        // any open screen except chat hides the banner; titles like "Game Menu" sit right where it is
        if (mc.options.hideGui || session == null || player == null || mc.level == null
                || mc.screen != null && !(mc.screen instanceof ChatScreen)) {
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
        int right = left + WIDTH;
        int bottom = TOP + CARD + STRIP;

        rounded(g, left + 1, TOP + 2, right + 1, bottom + 2, 0x50000000);
        rounded(g, left, TOP, right, bottom, Palette.NAV_GREEN_DARK);
        g.fill(left + 2, TOP, right - 2, TOP + CARD, Palette.NAV_GREEN);
        g.fill(left + 1, TOP + 1, right - 1, TOP + CARD, Palette.NAV_GREEN);
        g.fill(left, TOP + 2, right, TOP + CARD, Palette.NAV_GREEN);

        double angle = RouteFollower.relativeBearing(player.getViewYRot(partialTick),
                player.getX(), player.getZ(), guidance.target().x(), guidance.target().z());
        g.pose().pushPose();
        g.pose().translate(left + 18, TOP + CARD / 2f + 1, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees((float) angle));
        arrow(g, 1, 0x40000000);
        arrow(g, 0, Palette.TEXT);
        g.pose().popPose();

        g.renderItem(PinLook.item(pin), right - 21, TOP + 8);

        int textX = left + 36;
        int textW = right - 26 - textX;
        Component step = nextStep(follower, guidance, pin.y() - player.getY());
        Component bold = step.copy().withStyle(ChatFormatting.BOLD);
        g.drawString(font, font.width(bold) <= textW ? bold : step, textX, TOP + 7, Palette.TEXT, true);
        String title = follower.route().viaPortal()
                ? Component.translatable("hud.homebound.via_portal", pin.name()).getString() : pin.name();
        g.drawString(font, font.plainSubstrByWidth(title, textW), textX, TOP + 19, Palette.NAV_TEXT_DIM, false);

        int stripY = TOP + CARD + 3;
        g.drawString(font, Component.translatable("hud.homebound.left", Math.round(guidance.remaining())),
                left + 8, stripY, Palette.TEXT, false);
        Component how = Component.translatable(follower.route().viaPortal() ? "hud.homebound.how_portal"
                : follower.route().usesTrail() ? "hud.homebound.how_trail" : "hud.homebound.how_straight");
        g.drawString(font, how, right - 8 - font.width(how), stripY, Palette.NAV_TEXT_DIM, false);
    }

    // a box with its corners cut by two pixels, the closest the GUI gets to rounded corners
    private static void rounded(GuiGraphics g, int x1, int y1, int x2, int y2, int color) {
        g.fill(x1 + 2, y1, x2 - 2, y2, color);
        g.fill(x1 + 1, y1 + 1, x2 - 1, y2 - 1, color);
        g.fill(x1, y1 + 2, x2, y2 - 2, color);
    }

    // an arrow pointing up before the pose turns it; offset moves it down a pixel for the drop shadow
    private static void arrow(GuiGraphics g, int offset, int color) {
        Matrix4f m = g.pose().last().pose();
        VertexConsumer v = g.bufferSource().getBuffer(RenderType.gui());
        float head = ARROW * 0.85f;
        float stem = ARROW * 0.32f;
        float o = offset;
        quad(v, m, color, 0, -ARROW + o, -head, o, head, o, 0, -ARROW + o);
        quad(v, m, color, -stem, o, -stem, ARROW + o, stem, ARROW + o, stem, o);
        g.flush();
    }

    private static void quad(VertexConsumer v, Matrix4f m, int color, float... xy) {
        for (int i = 0; i < 8; i += 2) {
            v.vertex(m, xy[i], xy[i + 1], 0).color(color).endVertex();
        }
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
