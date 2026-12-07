package com.homebound.platform;

import com.homebound.HomeBound;
import com.homebound.core.NavSession;
import com.homebound.core.route.Point;
import com.homebound.core.route.Route;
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
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * The route on the ground in the world (FR-05): a red band with a dark edge and white chevrons that slide
 * towards the destination. It follows the real ground block by block, so it lies on the grass instead of
 * cutting through hills or floating over trees, and a faint copy shows through anything in the way.
 */
final class RouteLineRenderer {
    private static final double DRAW_DISTANCE = 80;
    private static final double STEP = 1.0;
    private static final float LIFT = 0.07f;
    private static final float EDGE = 0.34f;
    private static final float BAND = 0.22f;
    private static final double CHEVRON_SPACING = 2.0;
    private static final double CHEVRON_SPEED = 2.5; // blocks per second
    private static final double THROUGH_FROM = 8;

    // ground-hugging points near the player, rebuilt a few times a second (x, y, z, distance along)
    private List<double[]> path = List.of();
    private Route builtFor;
    private int builtAtX = Integer.MIN_VALUE;
    private int builtAtZ;
    private int ticks;

    /** Called every client tick. Rebuilding on the tick keeps the per-frame work to drawing. */
    void update(ClientLevel level, LocalPlayer player, NavSession session) {
        RouteFollower follower = session == null ? null : session.activeRoute();
        if (follower == null || !session.guidanceAllowed()
                || !follower.route().dimension().equals(level.dimension().location().toString())) {
            path = List.of();
            builtFor = null;
            return;
        }
        Route route = follower.route();
        int bx = player.getBlockX();
        int bz = player.getBlockZ();
        boolean moved = Math.abs(bx - builtAtX) + Math.abs(bz - builtAtZ) >= 2;
        if (route == builtFor && !moved && ++ticks < 10) {
            return;
        }
        ticks = 0;
        builtFor = route;
        builtAtX = bx;
        builtAtZ = bz;
        path = build(level, player, route.points());
    }

    private static List<double[]> build(ClientLevel level, LocalPlayer player, List<Point> points) {
        List<double[]> out = new ArrayList<>();
        boolean underground = Ground.isUnderground(level, player.getX(), player.getY(), player.getZ());
        double px = player.getX();
        double pz = player.getZ();
        double along = 0;
        for (int s = 0; s < points.size() - 1; s++) {
            Point a = points.get(s);
            Point b = points.get(s + 1);
            double len = a.distanceTo(b);
            if (len < 1e-6) {
                continue;
            }
            int pieces = Math.max(1, (int) Math.ceil(len / STEP));
            for (int i = (s == 0 ? 0 : 1); i <= pieces; i++) {
                double t = (double) i / pieces;
                double x = a.x() + t * (b.x() - a.x());
                double z = a.z() + t * (b.z() - a.z());
                double d = along + t * len;
                if (Point.distance(px, pz, x, z) > DRAW_DISTANCE) {
                    if (!out.isEmpty() && out.get(out.size() - 1) != null) {
                        out.add(null); // gap: the route leaves the drawn area here
                    }
                    continue;
                }
                // the route's own height is only a hint; the ground decides
                int refY = (int) Math.floor(underground ? a.y() + t * (b.y() - a.y()) : player.getY());
                int y = Ground.at(level, (int) Math.floor(x), (int) Math.floor(z), refY, underground);
                double[] last = out.isEmpty() ? null : out.get(out.size() - 1);
                if (last != null && Math.abs(last[1] - LIFT - y) >= 1) {
                    // a step up or down: stay flat to the edge, then continue on the new level
                    double mx = (last[0] + x) / 2;
                    double mz = (last[2] + z) / 2;
                    double md = (last[3] + d) / 2;
                    out.add(new double[]{mx, last[1], mz, md});
                    out.add(new double[]{mx, y + LIFT, mz, md});
                }
                out.add(new double[]{x, y + LIFT, z, d});
            }
            along += len;
        }
        return out;
    }

    @SubscribeEvent
    public void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || path.size() < 2) {
            return;
        }
        try {
            draw(event);
        } catch (Exception e) {
            HomeBound.LOGGER.error("HomeBound route line failed", e);
        }
    }

    private void draw(RenderLevelStageEvent event) {
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f m = pose.last().pose();
        double time = (Minecraft.getInstance().level.getGameTime() + event.getPartialTick()) / 20.0;

        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        try {
            // a faint copy that shows through hills and walls
            RenderSystem.disableDepthTest();
            band(m, EDGE, 0, 0x38, Palette.ROUTE, cam, THROUGH_FROM);
            RenderSystem.enableDepthTest();
            band(m, EDGE, 0, 0xB0, Palette.OUTLINE, cam, 0);
            band(m, BAND, 0.005f, 0xFF, Palette.ROUTE, cam, 0);
            chevrons(m, time);
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            pose.popPose();
        }
    }

    // pieces closer to the camera than minDistance are left out (the see-through copy would fill the screen)
    private void band(Matrix4f m, float half, float lift, int alpha, int rgb, Vec3 cam, double minDistance) {
        int r = rgb >> 16 & 0xFF;
        int g = rgb >> 8 & 0xFF;
        int b = rgb & 0xFF;
        BufferBuilder buf = Tesselator.getInstance().getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i + 1 < path.size(); i++) {
            double[] p = path.get(i);
            double[] q = path.get(i + 1);
            if (p == null || q == null || Point.distance(cam.x, cam.z, p[0], p[2]) < minDistance) {
                continue;
            }
            double dx = q[0] - p[0];
            double dz = q[2] - p[2];
            double len = Math.sqrt(dx * dx + dz * dz);
            if (len < 1e-4) {
                continue;
            }
            float nx = (float) (-dz / len * half);
            float nz = (float) (dx / len * half);
            float py = (float) p[1] + lift;
            float qy = (float) q[1] + lift;
            buf.vertex(m, (float) p[0] - nx, py, (float) p[2] - nz).color(r, g, b, alpha).endVertex();
            buf.vertex(m, (float) p[0] + nx, py, (float) p[2] + nz).color(r, g, b, alpha).endVertex();
            buf.vertex(m, (float) q[0] + nx, qy, (float) q[2] + nz).color(r, g, b, alpha).endVertex();
            buf.vertex(m, (float) q[0] - nx, qy, (float) q[2] - nz).color(r, g, b, alpha).endVertex();
        }
        BufferUploader.drawWithShader(buf.end());
    }

    // small white arrows on the band, sliding forward so the way to go is obvious at a glance
    private void chevrons(Matrix4f m, double time) {
        BufferBuilder buf = Tesselator.getInstance().getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        double offset = (time * CHEVRON_SPEED) % CHEVRON_SPACING;
        for (int i = 0; i + 1 < path.size(); i++) {
            double[] p = path.get(i);
            double[] q = path.get(i + 1);
            if (p == null || q == null) {
                continue;
            }
            double first = Math.ceil((p[3] - offset) / CHEVRON_SPACING) * CHEVRON_SPACING + offset;
            for (double d = first; d < q[3]; d += CHEVRON_SPACING) {
                double t = (d - p[3]) / (q[3] - p[3]);
                chevron(buf, m, p, q, t);
            }
        }
        BufferUploader.drawWithShader(buf.end());
    }

    private static void chevron(BufferBuilder buf, Matrix4f m, double[] p, double[] q, double t) {
        double dx = q[0] - p[0];
        double dz = q[2] - p[2];
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 1e-4) {
            return;
        }
        float fx = (float) (dx / len);
        float fz = (float) (dz / len);
        float x = (float) (p[0] + t * dx);
        float y = (float) (p[1] + t * (q[1] - p[1])) + 0.01f;
        float z = (float) (p[2] + t * dz);
        float w = 0.16f;  // half width of the arrow
        float l = 0.14f;  // how far the tip sticks out
        float th = 0.06f; // stroke thickness
        // two arms of a ">" pointing along (fx, fz)
        for (int side = -1; side <= 1; side += 2) {
            float sx = -fz * w * side;
            float sz = fx * w * side;
            float tipX = x + fx * l;
            float tipZ = z + fz * l;
            buf.vertex(m, x + sx, y, z + sz).color(255, 255, 255, 230).endVertex();
            buf.vertex(m, tipX, y, tipZ).color(255, 255, 255, 230).endVertex();
            buf.vertex(m, tipX - fx * th, y, tipZ - fz * th).color(255, 255, 255, 230).endVertex();
            buf.vertex(m, x + sx - fx * th, y, z + sz - fz * th).color(255, 255, 255, 230).endVertex();
        }
    }
}
