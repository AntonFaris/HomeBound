package com.homebound.core.tracking;

import com.homebound.core.model.Breadcrumb;
import com.homebound.core.model.NavData;

import java.util.Deque;
import java.util.function.IntSupplier;

/**
 * Turns the player's per-tick position into breadcrumb checkpoints (FR-01).
 * <ul>
 *   <li>A checkpoint is logged once the player is {@code spacing} blocks (horizontally) from the last one.</li>
 *   <li>Each dimension keeps at most {@code cap} checkpoints. When full, the oldest half is first
 *       simplified to its corners ({@link TrailCompactor}); only if that isn't enough are the oldest dropped.</li>
 *   <li>A new segment starts on the first position after construction (login), after a dimension change,
 *       after {@link #breakSegment()} (respawn), or after a single-tick jump over {@link #TELEPORT_DISTANCE}.</li>
 * </ul>
 */
public final class BreadcrumbTracker {
    /** A per-tick horizontal move larger than this is treated as a teleport, not walking. */
    public static final double TELEPORT_DISTANCE = 64.0;

    private final NavData data;
    private final IntSupplier spacing;
    private final IntSupplier cap;

    private String lastDimension;
    private double lastX;
    private double lastZ;
    private boolean newSegment = true;

    public BreadcrumbTracker(NavData data, IntSupplier spacing, IntSupplier cap) {
        this.data = data;
        this.spacing = spacing;
        this.cap = cap;
    }

    /** Forces the next checkpoint to start a new trail segment (e.g. after a respawn). */
    public void breakSegment() {
        newSegment = true;
    }

    /** @return true if a checkpoint was recorded (the data changed) */
    public boolean onPosition(String dimension, double x, double y, double z) {
        if (lastDimension == null || !lastDimension.equals(dimension)
                || horizontalDistSq(x, z, lastX, lastZ) > TELEPORT_DISTANCE * TELEPORT_DISTANCE) {
            newSegment = true;
        }
        lastDimension = dimension;
        lastX = x;
        lastZ = z;

        Deque<Breadcrumb> trail = data.breadcrumbs(dimension);
        int bx = floor(x);
        int by = floor(y);
        int bz = floor(z);

        if (newSegment || trail.isEmpty()) {
            newSegment = false;
            append(trail, new Breadcrumb(bx, by, bz, true));
            return true;
        }

        Breadcrumb last = trail.peekLast();
        double minDist = Math.max(1, spacing.getAsInt());
        if (horizontalDistSq(bx, bz, last.x(), last.z()) >= minDist * minDist) {
            append(trail, new Breadcrumb(bx, by, bz, false));
            return true;
        }
        return false;
    }

    private void append(Deque<Breadcrumb> trail, Breadcrumb crumb) {
        trail.addLast(crumb);
        int max = Math.max(1, cap.getAsInt());
        if (trail.size() > max) {
            TrailCompactor.compactOldestHalf(trail);
        }
        if (trail.size() > max) {
            while (trail.size() > max) {
                trail.pollFirst();
            }
            // The new oldest point has nothing before it any more, so it starts a segment.
            // Never empty here: we only trim down to max >= 1.
            trail.addFirst(trail.removeFirst().asSegmentStart());
        }
    }

    private static double horizontalDistSq(double x1, double z1, double x2, double z2) {
        double dx = x1 - x2;
        double dz = z1 - z2;
        return dx * dx + dz * dz;
    }

    private static int floor(double v) {
        return (int) Math.floor(v);
    }
}
