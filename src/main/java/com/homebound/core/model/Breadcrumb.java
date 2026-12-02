package com.homebound.core.model;

/**
 * One trail checkpoint. {@code segmentStart} marks the first point after a gap
 * (login, dimension change, respawn, teleport) so the trail isn't drawn across it.
 */
public record Breadcrumb(int x, int y, int z, boolean segmentStart) {
    public Breadcrumb asSegmentStart() {
        return segmentStart ? this : new Breadcrumb(x, y, z, true);
    }
}
