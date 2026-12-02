package com.homebound.core.tracking;

import com.homebound.core.model.Breadcrumb;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Makes room in a full trail without losing where it goes: the oldest half is reduced to the checkpoints
 * that matter (corners, height changes, segment ends) with Ramer–Douglas–Peucker. Straight stretches
 * shrink to their two ends, so a long walk keeps its whole shape (including the way home).
 */
public final class TrailCompactor {
    /** A checkpoint is dropped only if the trail without it stays within this many blocks (sideways or up/down). */
    public static final double TOLERANCE = 4.0;

    private TrailCompactor() {
    }

    /** Simplifies the oldest half of {@code trail} in place. Segment starts and the last old point are kept. */
    public static void compactOldestHalf(Deque<Breadcrumb> trail) {
        int half = trail.size() / 2;
        if (half < 3) {
            return;
        }
        List<Breadcrumb> old = new ArrayList<>(half);
        for (int i = 0; i < half; i++) {
            old.add(trail.removeFirst());
        }
        List<Breadcrumb> kept = new ArrayList<>(half);
        int runStart = 0;
        for (int i = 1; i <= old.size(); i++) {
            if (i == old.size() || old.get(i).segmentStart()) {
                simplifyRun(old, runStart, i - 1, kept);
                runStart = i;
            }
        }
        for (int i = kept.size() - 1; i >= 0; i--) {
            trail.addFirst(kept.get(i));
        }
    }

    /** RDP over old[from..to] (one segment), appending the kept points to {@code out} in order. */
    private static void simplifyRun(List<Breadcrumb> old, int from, int to, List<Breadcrumb> out) {
        boolean[] keep = new boolean[to - from + 1];
        keep[0] = true;
        keep[keep.length - 1] = true;
        Deque<int[]> stack = new ArrayDeque<>();
        stack.push(new int[]{from, to});
        while (!stack.isEmpty()) {
            int[] range = stack.pop();
            int a = range[0];
            int b = range[1];
            double worst = 0;
            int worstIndex = -1;
            for (int i = a + 1; i < b; i++) {
                double d = deviation(old.get(i), old.get(a), old.get(b));
                if (d > worst) {
                    worst = d;
                    worstIndex = i;
                }
            }
            if (worstIndex >= 0 && worst > TOLERANCE) {
                keep[worstIndex - from] = true;
                stack.push(new int[]{a, worstIndex});
                stack.push(new int[]{worstIndex, b});
            }
        }
        for (int i = 0; i < keep.length; i++) {
            if (keep[i]) {
                out.add(old.get(from + i));
            }
        }
    }

    /** How far p is from the straight line a-b: the larger of the sideways and the up/down distance. */
    static double deviation(Breadcrumb p, Breadcrumb a, Breadcrumb b) {
        double abx = b.x() - a.x();
        double abz = b.z() - a.z();
        double lenSq = abx * abx + abz * abz;
        double t = lenSq == 0 ? 0 : Math.max(0, Math.min(1, ((p.x() - a.x()) * abx + (p.z() - a.z()) * abz) / lenSq));
        double sideways = Math.hypot(p.x() - (a.x() + t * abx), p.z() - (a.z() + t * abz));
        double upDown = Math.abs(p.y() - (a.y() + t * (b.y() - a.y())));
        return Math.max(sideways, upDown);
    }
}
