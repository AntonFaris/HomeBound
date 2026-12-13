package com.homebound.platform;

import com.homebound.HomeBound;
import com.homebound.core.NavSession;
import com.homebound.core.route.Point;
import com.homebound.core.route.Route;
import com.homebound.core.route.RouteFollower;
import com.homebound.core.route.Smoothing;
import com.homebound.core.ui.Palette;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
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
 * The route on the ground in the world, drawn like a navigation app: one smooth blue line with a
 * dark edge. Corners are rounded, steps in the ground become short ramps, and a faint copy shows where a
 * hill or wall hides the line, so it reads as one unbroken path from your feet to the pin.
 */
final class RouteLineRenderer {
    private static final double DRAW_DISTANCE = 80;
    private static final double STEP = 0.5;
    private static final int CORNER_PASSES = 3;
    // how many samples each side the height is averaged over, so a one block step becomes a ramp
    private static final int EASE = 3;
    private static final float LIFT = 0.08f;
    private static final float CASING = 0.42f;
    private static final float FILL = 0.29f;
    // the see-through copy fades in between these distances so it never covers the screen near your feet
    private static final double GHOST_FROM = 4;
    private static final double GHOST_FULL = 12;
    private static final int GHOST_ALPHA = 0x58;

    // unbroken pieces of the line near the player, each a list of {x, y, z}
    private List<List<double[]>> runs = List.of();
    private Route builtFor;
    private int builtAtX = Integer.MIN_VALUE;
    private int builtAtZ;
    private int ticks;

    // called every client tick. Rebuilding on the tick keeps the per-frame work to drawing.
    void update(ClientLevel level, LocalPlayer player, NavSession session) {
        RouteFollower follower = session == null ? null : session.activeRoute();
        if (follower == null || !session.guidanceAllowed()
                || !follower.route().dimension().equals(level.dimension().location().toString())) {
            runs = List.of();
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
        runs = build(level, player, Smoothing.chaikin(route.points(), CORNER_PASSES));
    }

    private static List<List<double[]>> build(ClientLevel level, LocalPlayer player, List<Point> points) {
        List<List<double[]>> out = new ArrayList<>();
        List<double[]> run = new ArrayList<>();
        boolean underground = Ground.isUnderground(level, player.getX(), player.getY(), player.getZ());
        double px = player.getX();
        double pz = player.getZ();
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
                if (Point.distance(px, pz, x, z) > DRAW_DISTANCE) {
                    if (run.size() > 1) {
                        out.add(ease(run));
                    }
                    run = new ArrayList<>();
                    continue;
                }
                // the route's own height is only a hint; the ground decides
                int refY = (int) Math.floor(underground ? a.y() + t * (b.y() - a.y()) : player.getY());
                run.add(new double[]{x, Ground.at(level, (int) Math.floor(x), (int) Math.floor(z), refY, underground), z});
            }
        }
        if (run.size() > 1) {
            out.add(ease(run));
        }
        return out;
    }

    // average the height over a few samples so steps turn into ramps, but never dip below the ground
    // right next to a point, or the line would clip into the corner of a block
    private static List<double[]> ease(List<double[]> run) {
        int n = run.size();
        List<double[]> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            double sum = 0;
            int count = 0;
            double floor = Double.NEGATIVE_INFINITY;
            for (int j = Math.max(0, i - EASE); j <= Math.min(n - 1, i + EASE); j++) {
                sum += run.get(j)[1];
                count++;
                if (Math.abs(j - i) <= 1) {
                    floor = Math.max(floor, run.get(j)[1]);
                }
            }
            double[] p = run.get(i);
            out.add(new double[]{p[0], Math.max(sum / count, floor) + LIFT, p[2]});
        }
        return out;
    }

    @SubscribeEvent
    public void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || runs.isEmpty()) {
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

        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        try {
            RenderSystem.disableDepthTest();
            ribbon(m, FILL, Palette.ROUTE, cam, true);
            RenderSystem.enableDepthTest();
            // nothing writes depth, so the fill lands on top of the edge without flickering
            ribbon(m, CASING, Palette.ROUTE_CASING, cam, false);
            ribbon(m, FILL, Palette.ROUTE, cam, false);
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            pose.popPose();
        }
    }

    private void ribbon(Matrix4f m, float half, int argb, Vec3 cam, boolean ghost) {
        int r = argb >> 16 & 0xFF;
        int g = argb >> 8 & 0xFF;
        int b = argb & 0xFF;
        BufferBuilder buf = Tesselator.getInstance().getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (List<double[]> run : runs) {
            float[] prev = null;
            for (int i = 0; i < run.size(); i++) {
                double[] p = run.get(i);
                // each point's sideways direction comes from both neighbours, so pieces share their edges
                // and the line has no gaps or overlaps at a bend
                double[] before = run.get(Math.max(0, i - 1));
                double[] after = run.get(Math.min(run.size() - 1, i + 1));
                double dx = after[0] - before[0];
                double dz = after[2] - before[2];
                double len = Math.sqrt(dx * dx + dz * dz);
                if (len < 1e-6) {
                    continue;
                }
                float nx = (float) (-dz / len * half);
                float nz = (float) (dx / len * half);
                int alpha = ghost ? ghostAlpha(cam, p) : 0xFF;
                float[] cur = {(float) p[0] - nx, (float) p[1], (float) p[2] - nz,
                        (float) p[0] + nx, (float) p[2] + nz, alpha};
                if (prev != null) {
                    buf.vertex(m, prev[0], prev[1], prev[2]).color(r, g, b, (int) prev[5]).endVertex();
                    buf.vertex(m, prev[3], prev[1], prev[4]).color(r, g, b, (int) prev[5]).endVertex();
                    buf.vertex(m, cur[3], cur[1], cur[4]).color(r, g, b, alpha).endVertex();
                    buf.vertex(m, cur[0], cur[1], cur[2]).color(r, g, b, alpha).endVertex();
                }
                prev = cur;
            }
        }
        BufferUploader.drawWithShader(buf.end());
    }

    private static int ghostAlpha(Vec3 cam, double[] p) {
        double d = Point.distance(cam.x, cam.z, p[0], p[2]);
        double t = Math.min(1, Math.max(0, (d - GHOST_FROM) / (GHOST_FULL - GHOST_FROM)));
        return (int) (t * GHOST_ALPHA);
    }
}
