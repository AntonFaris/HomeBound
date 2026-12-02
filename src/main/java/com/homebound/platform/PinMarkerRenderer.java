package com.homebound.platform;

import com.homebound.HomeBound;
import com.homebound.config.HomeBoundConfig;
import com.homebound.core.NavSession;
import com.homebound.core.model.Pin;
import com.homebound.core.route.Point;
import com.homebound.core.ui.Palette;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * In-world markers for pins near the player: a vertical light beam in the pin's color and a label with the
 * name and distance that faces the camera. Both show through blocks (the beam faintly), so a pin can be
 * found behind hills. Hidden while directions are off (FR-12) or when turned off in the settings.
 */
final class PinMarkerRenderer {
    private static final float BEAM_HEIGHT = 48f;
    private static final float LABEL_LIFT = 2.5f;
    /** Labels grow with distance (up to this many times) so far pins stay readable. */
    private static final float MAX_LABEL_GROWTH = 6f;
    private static final float THROUGH_WIDTH = 2.0f;
    private static final int THROUGH_ALPHA = 0x60;
    private static final float BEAM_WIDTH = 3.0f;

    @SubscribeEvent
    public void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        NavSession session = ClientEvents.session();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (session == null || player == null || level == null || mc.options.hideGui
                || !session.guidanceAllowed() || !HomeBoundConfig.MARKERS_ENABLED.get()) {
            return;
        }
        try {
            double range = HomeBoundConfig.MARKER_RANGE.get();
            List<Pin> near = new ArrayList<>();
            for (Pin pin : session.pinsIn(level.dimension().location().toString())) {
                if (Point.distance(player.getX(), player.getZ(), pin.x() + 0.5, pin.z() + 0.5) <= range) {
                    near.add(pin);
                }
            }
            if (!near.isEmpty()) {
                draw(event, mc, player, near);
            }
        } catch (Exception e) {
            HomeBound.LOGGER.error("HomeBound pin markers failed", e);
        }
    }

    private static void draw(RenderLevelStageEvent event, Minecraft mc, LocalPlayer player, List<Pin> pins) {
        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        PoseStack pose = event.getPoseStack();

        // Beams.
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f matrix = pose.last().pose();
        Matrix3f normal = pose.last().normal();
        RenderSystem.setShader(GameRenderer::getRendertypeLinesShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        try {
            for (Pin pin : pins) {
                float x = pin.x() + 0.5f;
                float z = pin.z() + 0.5f;
                List<float[]> beam = List.<float[]>of(new float[]{x, pin.y(), z, x, pin.y() + BEAM_HEIGHT, z});
                int r = pin.color() >> 16 & 0xFF;
                int g = pin.color() >> 8 & 0xFF;
                int b = pin.color() & 0xFF;
                RenderSystem.disableDepthTest();
                RenderSystem.depthMask(false);
                RouteLineRenderer.pass(beam, matrix, normal, THROUGH_WIDTH, r, g, b, THROUGH_ALPHA);
                RenderSystem.enableDepthTest();
                RenderSystem.depthMask(true);
                RouteLineRenderer.pass(beam, matrix, normal, BEAM_WIDTH, r, g, b, 0xFF);
            }
        } finally {
            RenderSystem.lineWidth(1.0f);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            pose.popPose();
        }

        // Labels, facing the camera like name tags.
        Font font = mc.font;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        for (Pin pin : pins) {
            double dx = pin.x() + 0.5 - cam.x;
            double dy = pin.y() + LABEL_LIFT - cam.y;
            double dz = pin.z() + 0.5 - cam.z;
            double distance = Point.distance(player.getX(), player.getZ(), pin.x() + 0.5, pin.z() + 0.5);
            float scale = 0.025f * (float) Math.min(MAX_LABEL_GROWTH, Math.max(1.0, Math.sqrt(dx * dx + dy * dy + dz * dz) / 10));
            String text = Component.translatable("marker.homebound.label", pin.name(), Math.round(distance)).getString();

            pose.pushPose();
            pose.translate(dx, dy, dz);
            pose.mulPose(camera.rotation());
            pose.scale(-scale, -scale, scale);
            font.drawInBatch(text, -font.width(text) / 2f, 0, Palette.TEXT, false, pose.last().pose(), buffers,
                    Font.DisplayMode.SEE_THROUGH, Palette.LABEL_BG, LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
        buffers.endBatch();
    }
}
