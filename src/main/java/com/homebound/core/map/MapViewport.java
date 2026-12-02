package com.homebound.core.map;

/**
 * Converts between world coordinates (block x / z) and screen coordinates for the map,
 * and handles zooming and panning. World +X is screen right, world +Z (south) is screen down.
 */
public final class MapViewport {
    public static final double MIN_ZOOM = 0.125; // a chunk is 2 px
    public static final double MAX_ZOOM = 8.0;   // a block is 8 px
    public static final double DEFAULT_ZOOM = 1.0;

    private int left;
    private int top;
    private int right;
    private int bottom;
    private double centerX;
    private double centerZ;
    /** Screen pixels per block. */
    private double zoom = DEFAULT_ZOOM;

    /** Sets the screen rectangle the map is drawn in. */
    public void setArea(int left, int top, int right, int bottom) {
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
    }

    public int left() { return left; }
    public int top() { return top; }
    public int right() { return right; }
    public int bottom() { return bottom; }
    public double zoom() { return zoom; }
    public double centerX() { return centerX; }
    public double centerZ() { return centerZ; }

    public boolean contains(double screenX, double screenY) {
        return screenX >= left && screenX < right && screenY >= top && screenY < bottom;
    }

    public void centerOn(double worldX, double worldZ) {
        centerX = worldX;
        centerZ = worldZ;
    }

    public double toScreenX(double worldX) {
        return (left + right) / 2.0 + (worldX - centerX) * zoom;
    }

    public double toScreenY(double worldZ) {
        return (top + bottom) / 2.0 + (worldZ - centerZ) * zoom;
    }

    public double toWorldX(double screenX) {
        return centerX + (screenX - (left + right) / 2.0) / zoom;
    }

    public double toWorldZ(double screenY) {
        return centerZ + (screenY - (top + bottom) / 2.0) / zoom;
    }

    /** Moves the map with the mouse: dragging right shows what is further left (west). */
    public void panBy(double screenDx, double screenDy) {
        centerX -= screenDx / zoom;
        centerZ -= screenDy / zoom;
    }

    /** Zooms by {@code factor}, keeping the world point under (screenX, screenY) in place. */
    public void zoomAt(double factor, double screenX, double screenY) {
        double worldX = toWorldX(screenX);
        double worldZ = toWorldZ(screenY);
        zoom = clamp(zoom * factor);
        centerX = worldX - (screenX - (left + right) / 2.0) / zoom;
        centerZ = worldZ - (screenY - (top + bottom) / 2.0) / zoom;
    }

    /** Zooms around the middle of the map (for the +/- buttons). */
    public void zoomCentered(double factor) {
        zoomAt(factor, (left + right) / 2.0, (top + bottom) / 2.0);
    }

    private static double clamp(double z) {
        return Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, z));
    }
}
