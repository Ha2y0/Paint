package org.ha2yo.paint.renderer;

import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.map.MapCanvas;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;

import java.awt.Color;
import java.awt.image.BufferedImage;

public final class GalleryImageMapRenderer extends MapRenderer {
    private final byte[] indexes;
    private final int mapSize;
    private boolean rendered;

    public GalleryImageMapRenderer(BufferedImage image, int tileX, int tileY, int mapSize, Color backgroundColor, boolean shaderRgb) {
        super(false);
        this.mapSize = mapSize;
        this.indexes = encodeTile(image, tileX, tileY, mapSize, backgroundColor, shaderRgb);
    }

    public GalleryImageMapRenderer(
            BufferedImage image,
            int tileX,
            int tileY,
            int mapSize,
            Color backgroundColor,
            boolean shaderRgb,
            BlockFace front,
            BlockFace right,
            BlockFace up
    ) {
        super(false);
        this.mapSize = mapSize;
        this.indexes = encodeProjectedTile(image, tileX, tileY, mapSize, backgroundColor, shaderRgb, front, right, up);
    }

    @Override
    public synchronized void render(MapView map, MapCanvas canvas, Player player) {
        if (rendered) {
            return;
        }

        VanillaMapEncoder.paint(canvas, indexes, mapSize, mapSize);
        rendered = true;
    }

    public static BufferedImage oklabToVanillaMapColors(BufferedImage image, Color backgroundColor) {
        int width = image.getWidth();
        int height = image.getHeight();
        BufferedImage output = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);

        int[] row = new int[width];
        for (int y = 0; y < height; y++) {
            image.getRGB(0, y, width, 1, row, 0, width);
            for (int x = 0; x < width; x++) {
                row[x] = VanillaMapEncoder.oklabMatch(opaque(row[x], backgroundColor));
            }
            output.setRGB(0, y, width, 1, row, 0, width);
        }

        return output;
    }

    private static byte[] encodeTile(BufferedImage image, int tileX, int tileY, int mapSize, Color backgroundColor, boolean shaderRgb) {
        int[] colors = new int[mapSize * mapSize];
        java.util.Arrays.fill(colors, backgroundColor.getRGB());
        int offsetX = tileX * mapSize;
        int offsetY = tileY * mapSize;
        int fromX = Math.max(0, offsetX);
        int fromY = Math.max(0, offsetY);
        int width = Math.min(image.getWidth(), offsetX + mapSize) - fromX;
        int height = Math.min(image.getHeight(), offsetY + mapSize) - fromY;
        if (width > 0 && height > 0) {
            image.getRGB(fromX, fromY, width, height, colors, (fromY - offsetY) * mapSize + fromX - offsetX, mapSize);
        }
        for (int index = 0; index < colors.length; index++) {
            colors[index] = opaque(colors[index], backgroundColor);
        }
        return encode(colors, mapSize, shaderRgb);
    }

    private static byte[] encode(int[] rgb, int mapSize, boolean shaderRgb) {
        if (!shaderRgb) {
            return VanillaMapEncoder.encode(rgb);
        }
        Color[] colors = new Color[rgb.length];
        for (int index = 0; index < rgb.length; index++) {
            colors[index] = new Color(rgb[index]);
        }
        return RgbMapEncoder.encode(colors, mapSize, mapSize);
    }

    private static byte[] encodeProjectedTile(
            BufferedImage image,
            int tileX,
            int tileY,
            int mapSize,
            Color backgroundColor,
            boolean shaderRgb,
            BlockFace front,
            BlockFace right,
            BlockFace up
    ) {
        int[] colors = new int[mapSize * mapSize];
        BlockFace mapRight = defaultMapRight(front);
        BlockFace mapUp = defaultMapUp(front);
        int offsetX = tileX * mapSize;
        int offsetUp = tileY * mapSize;
        for (int y = 0; y < mapSize; y++) {
            for (int x = 0; x < mapSize; x++) {
                int sourceX = offsetX + localCoordinate(right, mapRight, mapUp, x, y, mapSize);
                int sourceY = image.getHeight() - 1 - (offsetUp + localCoordinate(up, mapRight, mapUp, x, y, mapSize));
                colors[y * mapSize + x] = sourceX >= 0 && sourceX < image.getWidth()
                        && sourceY >= 0 && sourceY < image.getHeight()
                        ? opaque(image.getRGB(sourceX, sourceY), backgroundColor)
                        : backgroundColor.getRGB();
            }
        }
        return encode(colors, mapSize, shaderRgb);
    }

    private static int localCoordinate(BlockFace axis, BlockFace mapRight, BlockFace mapUp, int x, int y, int mapSize) {
        if (axis == mapRight) {
            return x;
        }
        if (axis == mapRight.getOppositeFace()) {
            return mapSize - 1 - x;
        }
        if (axis == mapUp) {
            return mapSize - 1 - y;
        }
        if (axis == mapUp.getOppositeFace()) {
            return y;
        }
        return 0;
    }

    private static BlockFace defaultMapUp(BlockFace front) {
        return switch (front) {
            case UP -> BlockFace.NORTH;
            case DOWN -> BlockFace.SOUTH;
            default -> BlockFace.UP;
        };
    }

    private static BlockFace defaultMapRight(BlockFace front) {
        return switch (front) {
            case UP, DOWN -> BlockFace.EAST;
            case NORTH -> BlockFace.WEST;
            case SOUTH -> BlockFace.EAST;
            case EAST -> BlockFace.NORTH;
            case WEST -> BlockFace.SOUTH;
            default -> BlockFace.EAST;
        };
    }

    /** 비치는 색을 바탕색 위에 얹은 색. */
    private static int opaque(int argb, Color backgroundColor) {
        int alpha = (argb >>> 24) & 0xFF;
        if (alpha >= 255) {
            return argb;
        }
        if (alpha <= 0) {
            return backgroundColor.getRGB();
        }

        double ratio = alpha / 255.0D;
        int red = blend((argb >>> 16) & 0xFF, backgroundColor.getRed(), ratio);
        int green = blend((argb >>> 8) & 0xFF, backgroundColor.getGreen(), ratio);
        int blue = blend(argb & 0xFF, backgroundColor.getBlue(), ratio);
        return 0xFF000000 | red << 16 | green << 8 | blue;
    }

    private static int blend(int foreground, int background, double ratio) {
        return (int) Math.round(foreground * ratio + background * (1.0D - ratio));
    }
}
