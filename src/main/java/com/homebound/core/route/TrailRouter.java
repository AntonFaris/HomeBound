package com.homebound.core.route;

import com.homebound.core.model.Breadcrumb;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Plans a route that follows the player's own breadcrumb trail (FR-04). Ground the player has
 * already walked is known to be walkable, so the route prefers it.
 *
 * <p>The graph:
 * <ul>
 *   <li>Breadcrumbs next to each other in the same trail segment are connected (cost = distance).</li>
 *   <li>Breadcrumbs from different stretches of trail that pass within {@link #LINK_RADIUS} blocks
 *       (and {@link #LINK_MAX_DY} blocks of height) are connected, so crossing trails join up.</li>
 *   <li>The start (player) and the goal (pin) connect to every breadcrumb, and to each other, by a
 *       straight off-trail leg that costs {@link #OFF_TRAIL_PENALTY} times its distance.</li>
 * </ul>
 * A* then finds the cheapest route: trail where the trail helps, straight lines where it doesn't.
 * With no breadcrumbs the result is the straight-line fallback.
 */
public final class TrailRouter {
    public static final double LINK_RADIUS = 12.0;
    public static final double LINK_MAX_DY = 3.0;
    public static final double OFF_TRAIL_PENALTY = 2.0;
    /** Waypoints closer than this to a straight line through their neighbours are dropped. */
    public static final double SIMPLIFY_TOLERANCE = 3.0;

    private TrailRouter() {
    }

    public static Route plan(String pinId, String dimension, Collection<Breadcrumb> trail, Point start, Point goal) {
        int n = trail.size();
        double[] xs = new double[n];
        double[] ys = new double[n];
        double[] zs = new double[n];
        boolean[] segStart = new boolean[n];
        int idx = 0;
        for (Breadcrumb b : trail) {
            xs[idx] = b.x() + 0.5;
            ys[idx] = b.y();
            zs[idx] = b.z() + 0.5;
            segStart[idx] = b.segmentStart();
            idx++;
        }

        // Node ids: 0..n-1 breadcrumbs, n = start, n+1 = goal.
        final int startNode = n;
        final int goalNode = n + 1;
        Map<Long, List<Integer>> grid = buildGrid(xs, zs);

        double[] best = new double[n + 2];
        int[] parent = new int[n + 2];
        boolean[] done = new boolean[n + 2];
        Arrays.fill(best, Double.POSITIVE_INFINITY);
        Arrays.fill(parent, -1);
        best[startNode] = 0;

        PriorityQueue<double[]> open = new PriorityQueue<>((a, b) -> Double.compare(a[0], b[0]));
        open.add(new double[]{heuristic(start.x(), start.z(), goal), startNode});

        while (!open.isEmpty()) {
            int node = (int) open.poll()[1];
            if (done[node]) {
                continue;
            }
            done[node] = true;
            if (node == goalNode) {
                break;
            }

            double nx = node == startNode ? start.x() : xs[node];
            double nz = node == startNode ? start.z() : zs[node];

            // Off-trail leg straight to the goal (from the start or any breadcrumb).
            relax(node, goalNode, best[node] + OFF_TRAIL_PENALTY * Point.distance(nx, nz, goal.x(), goal.z()),
                    goal, goal.x(), goal.z(), best, parent, done, open);

            if (node == startNode) {
                for (int j = 0; j < n; j++) {
                    double cost = OFF_TRAIL_PENALTY * Point.distance(nx, nz, xs[j], zs[j]);
                    relax(node, j, cost, goal, xs[j], zs[j], best, parent, done, open);
                }
                continue;
            }

            // Along the trail.
            if (node > 0 && !segStart[node]) {
                relaxTrail(node, node - 1, xs, zs, goal, best, parent, done, open);
            }
            if (node + 1 < n && !segStart[node + 1]) {
                relaxTrail(node, node + 1, xs, zs, goal, best, parent, done, open);
            }
            // Where other stretches of trail pass close by.
            int cx = cell(nx);
            int cz = cell(nz);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    List<Integer> bucket = grid.get(key(cx + dx, cz + dz));
                    if (bucket == null) {
                        continue;
                    }
                    for (int j : bucket) {
                        if (j != node && Math.abs(ys[j] - ys[node]) <= LINK_MAX_DY
                                && Point.distance(nx, nz, xs[j], zs[j]) <= LINK_RADIUS) {
                            relaxTrail(node, j, xs, zs, goal, best, parent, done, open);
                        }
                    }
                }
            }
        }

        List<Point> path = new ArrayList<>();
        boolean usesTrail = false;
        for (int node = goalNode; node != -1; node = parent[node]) {
            if (node == goalNode) {
                path.add(goal);
            } else if (node == startNode) {
                path.add(start);
            } else {
                path.add(new Point(xs[node], ys[node], zs[node]));
                usesTrail = true;
            }
        }
        Collections.reverse(path);
        List<Point> simplified = simplify(path, SIMPLIFY_TOLERANCE);
        return new Route(pinId, dimension, simplified, Route.lengthOf(simplified), usesTrail);
    }

    private static void relaxTrail(int from, int to, double[] xs, double[] zs, Point goal,
                                   double[] best, int[] parent, boolean[] done, PriorityQueue<double[]> open) {
        double cost = best[from] + Point.distance(xs[from], zs[from], xs[to], zs[to]);
        relax(from, to, cost, goal, xs[to], zs[to], best, parent, done, open);
    }

    private static void relax(int from, int to, double cost, Point goal, double toX, double toZ,
                              double[] best, int[] parent, boolean[] done, PriorityQueue<double[]> open) {
        if (done[to] || cost >= best[to]) {
            return;
        }
        best[to] = cost;
        parent[to] = from;
        open.add(new double[]{cost + heuristic(toX, toZ, goal), to});
    }

    /** Straight-line distance: never more than the real cost, so A* stays correct. */
    private static double heuristic(double x, double z, Point goal) {
        return Point.distance(x, z, goal.x(), goal.z());
    }

    private static Map<Long, List<Integer>> buildGrid(double[] xs, double[] zs) {
        Map<Long, List<Integer>> grid = new HashMap<>();
        for (int i = 0; i < xs.length; i++) {
            grid.computeIfAbsent(key(cell(xs[i]), cell(zs[i])), k -> new ArrayList<>()).add(i);
        }
        return grid;
    }

    private static int cell(double coord) {
        return (int) Math.floor(coord / LINK_RADIUS);
    }

    private static long key(int cx, int cz) {
        return ((long) cx << 32) | (cz & 0xFFFFFFFFL);
    }

    /**
     * Removes waypoints that barely change direction (Ramer–Douglas–Peucker on x/z), so small
     * wobbles in a walked trail don't become "turns". The first and last points are always kept.
     */
    static List<Point> simplify(List<Point> points, double tolerance) {
        if (points.size() <= 2) {
            return points;
        }
        boolean[] keep = new boolean[points.size()];
        keep[0] = true;
        keep[points.size() - 1] = true;
        simplifyRange(points, 0, points.size() - 1, tolerance, keep);
        List<Point> out = new ArrayList<>();
        for (int i = 0; i < points.size(); i++) {
            if (keep[i]) {
                out.add(points.get(i));
            }
        }
        return out;
    }

    private static void simplifyRange(List<Point> pts, int first, int last, double tolerance, boolean[] keep) {
        if (last - first < 2) {
            return;
        }
        Point a = pts.get(first);
        Point b = pts.get(last);
        double maxDist = -1;
        int index = -1;
        for (int i = first + 1; i < last; i++) {
            double d = distanceToSegment(pts.get(i), a, b);
            if (d > maxDist) {
                maxDist = d;
                index = i;
            }
        }
        if (maxDist > tolerance) {
            keep[index] = true;
            simplifyRange(pts, first, index, tolerance, keep);
            simplifyRange(pts, index, last, tolerance, keep);
        }
    }

    /** Horizontal distance from p to the segment a-b. */
    static double distanceToSegment(Point p, Point a, Point b) {
        double abx = b.x() - a.x();
        double abz = b.z() - a.z();
        double lenSq = abx * abx + abz * abz;
        double t = lenSq == 0 ? 0 : ((p.x() - a.x()) * abx + (p.z() - a.z()) * abz) / lenSq;
        t = Math.max(0, Math.min(1, t));
        return Point.distance(p.x(), p.z(), a.x() + t * abx, a.z() + t * abz);
    }
}
