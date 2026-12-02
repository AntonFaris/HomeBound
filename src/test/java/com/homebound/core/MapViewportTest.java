package com.homebound.core;

import com.homebound.core.map.MapViewport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MapViewportTest {
    private static final double EPS = 1e-9;

    private MapViewport view;

    @BeforeEach
    void setUp() {
        view = new MapViewport();
        view.setArea(100, 0, 500, 300); // center of the map area is (300, 150)
        view.centerOn(1000, -2000);
    }

    @Test
    void centerOfAreaShowsTheCenterPoint() {
        assertEquals(300, view.toScreenX(1000), EPS);
        assertEquals(150, view.toScreenY(-2000), EPS);
        assertEquals(1000, view.toWorldX(300), EPS);
        assertEquals(-2000, view.toWorldZ(150), EPS);
    }

    @Test
    void eastIsRightAndSouthIsDown() {
        assertEquals(310, view.toScreenX(1010), EPS);
        assertEquals(160, view.toScreenY(-1990), EPS);
    }

    @Test
    void zoomKeepsThePointUnderTheCursorInPlace() {
        double worldX = view.toWorldX(420);
        double worldZ = view.toWorldZ(40);
        view.zoomAt(2.0, 420, 40);
        assertEquals(2.0, view.zoom(), EPS);
        assertEquals(420, view.toScreenX(worldX), EPS);
        assertEquals(40, view.toScreenY(worldZ), EPS);
    }

    @Test
    void zoomIsClamped() {
        for (int i = 0; i < 50; i++) {
            view.zoomCentered(2);
        }
        assertEquals(MapViewport.MAX_ZOOM, view.zoom(), EPS);
        for (int i = 0; i < 50; i++) {
            view.zoomCentered(0.5);
        }
        assertEquals(MapViewport.MIN_ZOOM, view.zoom(), EPS);
    }

    @Test
    void draggingMovesTheMapWithTheMouse() {
        view.zoomCentered(2); // 2 px per block
        double before = view.toScreenX(1000);
        view.panBy(40, -20);
        assertEquals(before + 40, view.toScreenX(1000), EPS);
        assertEquals(1000 - 20, view.centerX(), EPS);
        assertEquals(-2000 + 10, view.centerZ(), EPS);
    }
}
