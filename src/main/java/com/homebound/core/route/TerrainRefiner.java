package com.homebound.core.route;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Fix #10: makes the part of a route near the player follow the real ground. Every leg (or the part of a
 * leg) inside the {@link TerrainGrid} that can't be walked in a straight line — lava, cactus, a cliff more
 * than 1 block up or 3 down, open water — is replaced by a grid A* path around the obstacle, then smoothed
 * back into a few straight lines. Legs outside the grid, and legs with no way around, stay as they were.
 */
public final class TerrainRefiner {
    /** Highest step up the player can walk (jump) and lowest drop they should take. */
    static final int MAX_UP = 1;
    static final int MAX_DOWN = 3;
    /** Swimming counts as this many times the distance. */
    static final double WATER_COST = 3.0;
    static final double CLIMB_COST = 0.5;
    /** Cells this close to the grid edge aren't used, so paths don't hug the unknown edge. */
    private static final int EDGE = 2;
    private static final int MAX_EXPANSIONS = 40_000;

    private TerrainRefiner() {
    }

    /** The route with its legs inside {@code grid} fitted to the terrain; the same route if nothing changed. */
    public static Route refine(Route route, TerrainGrid grid) {
        if (grid == null) {
            return route;
        }
        List<Point> pts = route.points();
        List<Point> out = new ArrayList<>();
        out.add(pts.get(0));
        boolean changed = false;
        for (int i = 0; i < pts.size() - 1; i++) {
            List<Point> leg = refineLeg(pts.get(i), pts.get(i + 1), grid);
            if (leg == null) {
                out.add(pts.get(i + 1));
            } else {
                changed = true;
                out.addAll(leg.subList(1, leg.size()));
            }
        }
        if (!changed) {
            return route;
        }
        return new Route(route.pinId(), route.dimension(), out, Route.lengthOf(out), route.usesTrail(), route.viaPortal());
    }

    /** Points from a to b (inclusive) that go around obstacles, or null to keep the straight leg. */
    private static List<Point> refineLeg(Point a, Point b, TerrainGrid grid) {
        double[] clip = clip(a, b, grid);
        if (clip == null) {
            return null;
        }
        Point from = lerp(a, b, clip[0]);
        Point to = lerp(a, b, clip[1]);
        if (from.distanceTo(to) < 2 || lineWalkable(grid, cell(from.x()), cell(from.z()), cell(to.x()), cell(to.z()), false)) {
            return null;
        }
        List<int[]> path = astar(grid, cell(from.x()), cell(from.z()), cell(to.x()), cell(to.z()));
        if (path == null) {
            return null;
        }
        List<Point> leg = new ArrayList<>();
        leg.add(a);
        if (clip[0] > 0) {
            leg.add(from);
        }
        for (int[] c : smooth(grid, path)) {
            leg.add(new Point(c[0] + 0.5, standY(grid, c[0], c[1], a, b), c[1] + 0.5));
        }
        if (clip[1] < 1) {
            leg.add(to);
        }
        leg.add(b);
        return dedupe(leg);
    }

    // ---- A* over the grid --------------------------------------------------------------------

    private static List<int[]> astar(TerrainGrid grid, int sx, int sz, int gx, int gz) {
        int size = grid.size();
        int n = size * size;
        double[] cost = new double[n];
        Arrays.fill(cost, Double.POSITIVE_INFINITY);
        int[] parent = new int[n];
        boolean[] closed = new boolean[n];
        int start = local(grid, sx, sz);
        int goal = local(grid, gx, gz);
        cost[start] = 0;
        parent[start] = -1;
        PriorityQueue<double[]> open = new PriorityQueue<>((p, q) -> Double.compare(p[0], q[0]));
        open.add(new double[]{octile(sx, sz, gx, gz), start});
        int expansions = 0;
        while (!open.isEmpty() && expansions++ < MAX_EXPANSIONS) {
            int cur = (int) open.poll()[1];
            if (closed[cur]) {
                continue;
            }
            if (cur == goal) {
                return backtrack(grid, parent, goal);
            }
            closed[cur] = true;
            int cx = grid.minX() + cur % size;
            int cz = grid.minZ() + cur / size;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) {
                        continue;
                    }
                    int nx = cx + dx;
                    int nz = cz + dz;
                    if (!inside(grid, nx, nz) || !canStep(grid, cx, cz, nx, nz, true, nx == gx && nz == gz)) {
                        continue;
                    }
                    // No cutting corners past an obstacle.
                    if (dx != 0 && dz != 0 && (!canStep(grid, cx, cz, nx, cz, true, false)
                            || !canStep(grid, cx, cz, cx, nz, true, false))) {
                        continue;
                    }
                    int next = local(grid, nx, nz);
                    double step = (dx != 0 && dz != 0 ? Math.sqrt(2) : 1)
                            * (grid.kind(nx, nz) == TerrainGrid.WATER ? WATER_COST : 1)
                            + (climb(grid, cx, cz, nx, nz) > 0 ? CLIMB_COST : 0);
                    double c = cost[cur] + step;
                    if (c < cost[next]) {
                        cost[next] = c;
                        parent[next] = cur;
                        open.add(new double[]{c + octile(nx, nz, gx, gz), next});
                    }
                }
            }
        }
        return null;
    }

    private static List<int[]> backtrack(TerrainGrid grid, int[] parent, int goal) {
        List<int[]> path = new ArrayList<>();
        for (int c = goal; c != -1; c = parent[c]) {
            path.add(0, new int[]{grid.minX() + c % grid.size(), grid.minZ() + c / grid.size()});
        }
        return path;
    }

    /** Keeps only the cells needed so that each straight piece between them is walkable. */
    private static List<int[]> smooth(TerrainGrid grid, List<int[]> path) {
        int[] waterBefore = new int[path.size() + 1];
        for (int i = 0; i < path.size(); i++) {
            int[] c = path.get(i);
            waterBefore[i + 1] = waterBefore[i] + (grid.kind(c[0], c[1]) == TerrainGrid.WATER ? 1 : 0);
        }
        List<int[]> out = new ArrayList<>();
        int i = 0;
        out.add(path.get(0));
        while (i < path.size() - 1) {
            int j = path.size() - 1;
            while (j > i + 1) {
                boolean pathSwims = waterBefore[j + 1] - waterBefore[i] > 0;
                int[] a = path.get(i);
                int[] b = path.get(j);
                if (lineWalkable(grid, a[0], a[1], b[0], b[1], pathSwims)) {
                    break;
                }
                j--;
            }
            out.add(path.get(j));
            i = j;
        }
        return out;
    }

    // ---- walkability -------------------------------------------------------------------------

    /** Can the player walk straight from cell (ax, az) to (bx, bz)? */
    static boolean lineWalkable(TerrainGrid grid, int ax, int az, int bx, int bz, boolean allowWater) {
        double len = Math.hypot(bx - ax, bz - az);
        int steps = Math.max(1, (int) Math.ceil(len * 4));
        int px = ax;
        int pz = az;
        for (int s = 1; s <= steps; s++) {
            double t = (double) s / steps;
            int x = cell(ax + 0.5 + t * (bx - ax));
            int z = cell(az + 0.5 + t * (bz - az));
            if (x == px && z == pz) {
                continue;
            }
            boolean last = x == bx && z == bz;
            if (!canStep(grid, px, pz, x, z, allowWater, last)) {
                return false;
            }
            px = x;
            pz = z;
        }
        return true;
    }

    /** One step between neighbouring columns. The destination may be blocked if it's the route's end point. */
    private static boolean canStep(TerrainGrid grid, int fx, int fz, int tx, int tz, boolean allowWater, boolean isEnd) {
        byte kind = grid.kind(tx, tz);
        if (!isEnd && (kind == TerrainGrid.BLOCKED || (!allowWater && kind == TerrainGrid.WATER))) {
            return false;
        }
        int climb = climb(grid, fx, fz, tx, tz);
        return climb <= MAX_UP && climb >= -MAX_DOWN;
    }

    /** Height change from one column to the next; 0 if either is unknown. */
    private static int climb(TerrainGrid grid, int fx, int fz, int tx, int tz) {
        if (grid.kind(fx, fz) == TerrainGrid.UNKNOWN || grid.kind(tx, tz) == TerrainGrid.UNKNOWN) {
            return 0;
        }
        return grid.height(tx, tz) - grid.height(fx, fz);
    }

    // ---- geometry ----------------------------------------------------------------------------

    /** The [t0, t1] part of a-b inside the usable grid area, or null if the leg doesn't cross it. */
    private static double[] clip(Point a, Point b, TerrainGrid grid) {
        double minX = grid.minX() + EDGE;
        double minZ = grid.minZ() + EDGE;
        double maxX = grid.minX() + grid.size() - EDGE - 0.001;
        double maxZ = grid.minZ() + grid.size() - EDGE - 0.001;
        double t0 = 0;
        double t1 = 1;
        double dx = b.x() - a.x();
        double dz = b.z() - a.z();
        double[] p = {-dx, dx, -dz, dz};
        double[] q = {a.x() - minX, maxX - a.x(), a.z() - minZ, maxZ - a.z()};
        for (int i = 0; i < 4; i++) {
            if (p[i] == 0) {
                if (q[i] < 0) {
                    return null;
                }
                continue;
            }
            double r = q[i] / p[i];
            if (p[i] < 0) {
                t0 = Math.max(t0, r);
            } else {
                t1 = Math.min(t1, r);
            }
        }
        return t0 < t1 ? new double[]{t0, t1} : null;
    }

    private static boolean inside(TerrainGrid grid, int x, int z) {
        return x >= grid.minX() + EDGE && z >= grid.minZ() + EDGE
                && x < grid.minX() + grid.size() - EDGE && z < grid.minZ() + grid.size() - EDGE;
    }

    private static double standY(TerrainGrid grid, int x, int z, Point a, Point b) {
        return grid.kind(x, z) == TerrainGrid.UNKNOWN ? (a.y() + b.y()) / 2 : grid.height(x, z);
    }

    private static Point lerp(Point a, Point b, double t) {
        return new Point(a.x() + t * (b.x() - a.x()), a.y() + t * (b.y() - a.y()), a.z() + t * (b.z() - a.z()));
    }

    /** Drops points closer than 0.75 blocks to the previous one; the first and last points always stay. */
    private static List<Point> dedupe(List<Point> pts) {
        List<Point> out = new ArrayList<>();
        for (int i = 0; i < pts.size(); i++) {
            Point p = pts.get(i);
            if (out.isEmpty() || out.get(out.size() - 1).distanceTo(p) > 0.75) {
                out.add(p);
            } else if (i == pts.size() - 1) {
                if (out.size() == 1) {
                    out.add(p);
                } else {
                    out.set(out.size() - 1, p);
                }
            }
        }
        return out;
    }

    private static int local(TerrainGrid grid, int x, int z) {
        return (z - grid.minZ()) * grid.size() + (x - grid.minX());
    }

    private static int cell(double v) {
        return (int) Math.floor(v);
    }

    private static double octile(int ax, int az, int bx, int bz) {
        int dx = Math.abs(ax - bx);
        int dz = Math.abs(az - bz);
        return Math.max(dx, dz) + (Math.sqrt(2) - 1) * Math.min(dx, dz);
    }
}
