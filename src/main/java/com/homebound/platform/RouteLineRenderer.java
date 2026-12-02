package com.homebound.platform;

import com.homebound.HomeBound;
import com.homebound.core.NavSession;
import com.homebound.core.route.Point;
import com.homebound.core.route.RouteFollower;
import com.homebound.core.ui.Palette;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.List;

/**
 * Draws the active route as a line on the ground in the world (FR-05 "ground route line").
 * Only the part near the player is drawn. Lines are depth-tested, so terrain in front hides them.
 */
final class RouteLineRenderer {
    /** Only draw route pieces within this many blocks of the player. */
    private static final double DRAW_DISTANCE = 96;
    /** Long legs are split into pieces this long so the line can follow the ground. */
    private static final double PIECE_LENGTH = 2.0;
    /** Snap to the ground height only if it is this close to the route's own height (avoids treetops / cave ceilings). */
    private static final int MAX_SNAP = 4;
    private static final float LIFT = 0.15f;
    private static final int R = Palette.ROUTE >> 16 & 0xFF;
    private static final int G = Palette.ROUTE >> 8 & 0xFF;
    private static final int B = Palette.ROUTE & 0xFF;
    private static final int A = 0xE6;

    @SubscribeEvent
    public void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        NavSession session = ClientEvents.session();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (session == null || player == null || level == null) {
            return;
        }
        RouteFollower follower = session.activeRoute();
        if (follower == null || !follower.route().dimension().equals(level.dimension().location().toString())) {
            return;
        }
        try {
            draw(event, mc, level, player, follower.route().points());
        } catch (Exception e) {
            HomeBound.LOGGER.error("HomeBound route line failed", e);
        }
    }

    private static void draw(RenderLevelStageEvent event, Minecraft mc, ClientLevel level, LocalPlayer player,
                             List<Point> points) {
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());

        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f matrix = pose.last().pose();
        Matrix3f normal = pose.last().normal();

        double px = player.getX();
        double pz = player.getZ();
        for (int s = 0; s < points.size() - 1; s++) {
            Point a = points.get(s);
            Point b = points.get(s + 1);
            double len = a.distanceTo(b);
            if (len < 1e-6 || segmentDistance(px, pz, a, b) > DRAW_DISTANCE) {
                continue;
            }
            int pieces = Math.max(1, (int) Math.ceil(len / PIECE_LENGTH));
            float[] prev = null;
            for (int i = 0; i <= pieces; i++) {
                double t = (double) i / pieces;
                double x = a.x() + t * (b.x() - a.x());
                double z = a.z() + t * (b.z() - a.z());
                if (Point.distance(px, pz, x, z) > DRAW_DISTANCE) {
                    prev = null; // skip the far parts of long legs
                    continue;
                }
                float[] next = groundPoint(level, a, b, t);
                if (prev != null) {
                    line(lines, matrix, normal, prev, next);
                }
                prev = next;
            }
        }

        pose.popPose();
        buffers.endBatch(RenderType.lines());
    }

    /** The point a fraction {@code t} along a-b, nudged onto the ground when that's sensible. */
    private static float[] groundPoint(ClientLevel level, Point a, Point b, double t) {
        double x = a.x() + t * (b.x() - a.x());
        double y = a.y() + t * (b.y() - a.y());
        double z = a.z() + t * (b.z() - a.z());
        int bx = (int) Math.floor(x);
        int bz = (int) Math.floor(z);
        if (level.hasChunk(bx >> 4, bz >> 4)) {
            int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz);
            if (Math.abs(ground - y) <= MAX_SNAP) {
                y = ground;
            }
        }
        return new float[]{(float) x, (float) y + LIFT, (float) z};
    }

    private static void line(VertexConsumer lines, Matrix4f matrix, Matrix3f normal, float[] from, float[] to) {
        float dx = to[0] - from[0];
        float dy = to[1] - from[1];
        float dz = to[2] - from[2];
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-4f) {
            return;
        }
        dx /= len;
        dy /= len;
        dz /= len;
        lines.vertex(matrix, from[0], from[1], from[2]).color(R, G, B, A).normal(normal, dx, dy, dz).endVertex();
        lines.vertex(matrix, to[0], to[1], to[2]).color(R, G, B, A).normal(normal, dx, dy, dz).endVertex();
    }

    /** Horizontal distance from (px, pz) to the segment a-b. */
    private static double segmentDistance(double px, double pz, Point a, Point b) {
        double abx = b.x() - a.x();
        double abz = b.z() - a.z();
        double lenSq = abx * abx + abz * abz;
        double t = lenSq == 0 ? 0 : Math.max(0, Math.min(1, ((px - a.x()) * abx + (pz - a.z()) * abz) / lenSq));
        return Point.distance(px, pz, a.x() + t * abx, a.z() + t * abz);
    }
}
