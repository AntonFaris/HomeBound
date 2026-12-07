package com.homebound.platform;

import com.homebound.HomeBound;
import com.homebound.config.HomeBoundConfig;
import com.homebound.core.NavSession;
import com.homebound.core.model.Pin;
import com.homebound.core.route.Point;
import com.homebound.core.ui.Palette;
import com.homebound.platform.map.PinLook;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Pins near the player get a beacon beam in their dye color (the real vanilla beam) and a name tag with the
 * distance, so a pin can be spotted over hills from far away. Hidden while directions are off (FR-12) or
 * turned off in the settings.
 */
final class PinMarkerRenderer {
    private static final int BEAM_HEIGHT = 256;
    private static final float LABEL_LIFT = 2.2f;
    private static final float MAX_LABEL_GROWTH = 6f;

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
                double d = Point.distance(player.getX(), player.getZ(), pin.x() + 0.5, pin.z() + 0.5);
                if (d <= range && d > 2) {
                    near.add(pin);
                }
            }
            if (!near.isEmpty()) {
                draw(event, mc, level, player, near);
            }
        } catch (Exception e) {
            HomeBound.LOGGER.error("HomeBound pin markers failed", e);
        }
    }

    private static void draw(RenderLevelStageEvent event, Minecraft mc, ClientLevel level, LocalPlayer player, List<Pin> pins) {
        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        long time = level.getGameTime();

        for (Pin pin : pins) {
            if (pin.stale()) {
                continue;
            }
            pose.pushPose();
            pose.translate(pin.x() - cam.x, pin.y() - cam.y, pin.z() - cam.z);
            BeaconRenderer.renderBeaconBeam(pose, buffers, BeaconRenderer.BEAM_LOCATION, event.getPartialTick(),
                    1f, time, 0, BEAM_HEIGHT, PinLook.beamColor(pin), 0.2f, 0.25f);
            pose.popPose();
        }
        buffers.endBatch();

        Font font = mc.font;
        for (Pin pin : pins) {
            double dx = pin.x() + 0.5 - cam.x;
            double dy = pin.y() + LABEL_LIFT - cam.y;
            double dz = pin.z() + 0.5 - cam.z;
            double distance = Point.distance(player.getX(), player.getZ(), pin.x() + 0.5, pin.z() + 0.5);
            float scale = 0.025f * (float) Math.min(MAX_LABEL_GROWTH, Math.max(1.0, Math.sqrt(dx * dx + dy * dy + dz * dz) / 10));
            String text = Component.translatable("marker.homebound.label", pin.name(), Math.round(distance)).getString();
            float x = -font.width(text) / 2f;

            pose.pushPose();
            pose.translate(dx, dy, dz);
            pose.mulPose(camera.rotation());
            pose.scale(-scale, -scale, scale);
            Matrix4f m = pose.last().pose();
            // see-through only: a depth-tested pass got cut off wherever a block edge crossed the tag.
            // box first, since Font draws its own box on top of the letters
            VertexConsumer box = buffers.getBuffer(RenderType.textBackgroundSeeThrough());
            float right = -x + 1;
            box.vertex(m, x - 1, 9, 0).color(Palette.LABEL_BG).uv2(LightTexture.FULL_BRIGHT).endVertex();
            box.vertex(m, right, 9, 0).color(Palette.LABEL_BG).uv2(LightTexture.FULL_BRIGHT).endVertex();
            box.vertex(m, right, -1, 0).color(Palette.LABEL_BG).uv2(LightTexture.FULL_BRIGHT).endVertex();
            box.vertex(m, x - 1, -1, 0).color(Palette.LABEL_BG).uv2(LightTexture.FULL_BRIGHT).endVertex();
            buffers.endBatch(RenderType.textBackgroundSeeThrough());
            font.drawInBatch(text, x, 0, Palette.TEXT, false, m, buffers, Font.DisplayMode.SEE_THROUGH, 0,
                    LightTexture.FULL_BRIGHT);
            buffers.endBatch();
            pose.popPose();
        }
    }
}
