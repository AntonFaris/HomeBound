package com.homebound.platform;

import com.homebound.HomeBound;
import com.homebound.core.NavSession;
import com.homebound.core.route.Point;
import com.homebound.core.route.RouteFollower;
import com.homebound.core.ui.Palette;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws the active route as a line on the ground in the world (FR-05 "ground route line").
 * Only the part near the player is drawn, in three passes so it stays visible on any terrain:
 * <ol>
 *   <li>a faint pink copy with no depth test, so the route shows through hills and walls;</li>
 *   <li>a wide dark edge (stands out on light ground: sand, snow, pink blocks);</li>
 *   <li>the bright pink line on top (stands out on dark ground).</li>
 * </ol>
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
    private static final int A = 0xFF;
    /** Alpha of the see-through copy (pass 1). */
    private static final int THROUGH_ALPHA = 0x55;
    /** Alpha of the dark edge (pass 2). */
    private static final int EDGE_ALPHA = 0xB0;
    private static final float THROUGH_WIDTH = 2.0f;
    private static final float EDGE_WIDTH = 7.0f;
    private static final float LINE_WIDTH = 3.5f;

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
            draw(event, level, player, follower.route().points());
        } catch (Exception e) {
            HomeBound.LOGGER.error("HomeBound route line failed", e);
        }
    }

    private static void draw(RenderLevelStageEvent event, ClientLevel level, LocalPlayer player, List<Point> points) {
        List<float[]> segments = collectSegments(level, player, points);
        if (segments.isEmpty()) {
            return;
        }
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f matrix = pose.last().pose();
        Matrix3f normal = pose.last().normal();

        RenderSystem.setShader(GameRenderer::getRendertypeLinesShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        try {
            // 1) Faint copy that shows through blocks.
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            pass(segments, matrix, normal, THROUGH_WIDTH, R, G, B, THROUGH_ALPHA);
            // 2) Dark edge, hidden by terrain in front; doesn't write depth so pass 3 always lands on top of it.
            RenderSystem.enableDepthTest();
            pass(segments, matrix, normal, EDGE_WIDTH, 0, 0, 0, EDGE_ALPHA);
            // 3) The bright line.
            RenderSystem.depthMask(true);
            pass(segments, matrix, normal, LINE_WIDTH, R, G, B, A);
        } finally {
            RenderSystem.lineWidth(1.0f);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            pose.popPose();
        }
    }

    /** The route near the player as {from x, y, z, to x, y, z} pieces, following the ground. */
    private static List<float[]> collectSegments(ClientLevel level, LocalPlayer player, List<Point> points) {
        List<float[]> segments = new ArrayList<>();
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
                    segments.add(new float[]{prev[0], prev[1], prev[2], next[0], next[1], next[2]});
                }
                prev = next;
            }
        }
        return segments;
    }

    /**
     * Draws {from x, y, z, to x, y, z} line pieces in one color and width with the vanilla lines shader.
     * The caller sets the shader, blend and depth state first (also used by {@link PinMarkerRenderer}).
     */
    static void pass(List<float[]> segments, Matrix4f matrix, Matrix3f normal, float width,
                             int r, int g, int b, int a) {
        RenderSystem.lineWidth(width);
        BufferBuilder builder = Tesselator.getInstance().getBuilder();
        builder.begin(VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR_NORMAL);
        for (float[] seg : segments) {
            float dx = seg[3] - seg[0];
            float dy = seg[4] - seg[1];
            float dz = seg[5] - seg[2];
            float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len < 1e-4f) {
                continue;
            }
            dx /= len;
            dy /= len;
            dz /= len;
            builder.vertex(matrix, seg[0], seg[1], seg[2]).color(r, g, b, a).normal(normal, dx, dy, dz).endVertex();
            builder.vertex(matrix, seg[3], seg[4], seg[5]).color(r, g, b, a).normal(normal, dx, dy, dz).endVertex();
        }
        BufferUploader.drawWithShader(builder.end());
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

    /** Horizontal distance from (px, pz) to the segment a-b. */
    private static double segmentDistance(double px, double pz, Point a, Point b) {
        double abx = b.x() - a.x();
        double abz = b.z() - a.z();
        double lenSq = abx * abx + abz * abz;
        double t = lenSq == 0 ? 0 : Math.max(0, Math.min(1, ((px - a.x()) * abx + (pz - a.z()) * abz) / lenSq));
        return Point.distance(px, pz, a.x() + t * abx, a.z() + t * abz);
    }
}
