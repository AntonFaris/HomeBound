package com.homebound.core.model;

/**
 * A portal trip the player made (fix #11): where they left one dimension and where they arrived in the
 * other. Portals work both ways, so a link is also used {@link #reversed()}.
 */
public record PortalLink(String fromDimension, int fromX, int fromY, int fromZ,
                         String toDimension, int toX, int toY, int toZ) {
    /** Two trips within this many blocks (horizontal, at both ends) count as the same pair of portals. */
    public static final int SAME_PORTAL_DISTANCE = 16;

    public PortalLink reversed() {
        return new PortalLink(toDimension, toX, toY, toZ, fromDimension, fromX, fromY, fromZ);
    }

    /** True if {@code other} joins the same two portals, in either direction. */
    public boolean samePortalsAs(PortalLink other) {
        return matches(other) || matches(other.reversed());
    }

    private boolean matches(PortalLink o) {
        return fromDimension.equals(o.fromDimension) && toDimension.equals(o.toDimension)
                && near(fromX, fromZ, o.fromX, o.fromZ) && near(toX, toZ, o.toX, o.toZ);
    }

    private static boolean near(int ax, int az, int bx, int bz) {
        long dx = ax - bx;
        long dz = az - bz;
        return dx * dx + dz * dz <= (long) SAME_PORTAL_DISTANCE * SAME_PORTAL_DISTANCE;
    }
}
