package org.ha2yo.paint.service;

import org.ha2yo.paint.model.PixelPoint;
import java.util.ArrayList;
import java.util.List;

public final class BrushOutline {
    private BrushOutline() {}

    public static int sprayRadius(int size) {
        return Math.max(size * 3, 6);
    }

    public static List<PixelPoint> points(PixelPoint center, int size, boolean spray, int width, int height) {
        int diameter = spray ? 2 * sprayRadius(size) + 1 : Math.max(1, size);
        int start = -diameter / 2;
        int end = start + diameter - 1;
        List<PixelPoint> points = new ArrayList<>();
        for (int dy = start; dy <= end; dy++) {
            int y = center.y() + dy;
            if (y < 0 || y >= height) continue;
            for (int dx = start; dx <= end; dx++) {
                int x = center.x() + dx;
                if (x < 0 || x >= width || !inside(dx, dy, diameter)) continue;
                if (inside(dx - 1, dy, diameter) && inside(dx + 1, dy, diameter)
                        && inside(dx, dy - 1, diameter) && inside(dx, dy + 1, diameter)) continue;
                if (!spray || (Math.min(Math.abs(dx), Math.abs(dy)) & 1) == 0) {
                    points.add(new PixelPoint(x, y));
                }
            }
        }
        return points;
    }

    private static boolean inside(int x, int y, int diameter) {
        int offset = diameter % 2 == 0 ? 1 : 0;
        int sx = x * 2 + offset;
        int sy = y * 2 + offset;
        return sx * sx + sy * sy <= diameter * diameter;
    }
}
