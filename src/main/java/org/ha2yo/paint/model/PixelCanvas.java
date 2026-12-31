package org.ha2yo.paint.model;

import java.awt.Color;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Objects;

public final class PixelCanvas {
    public static final int LAYER_COUNT = 3;

    private final int width;
    private final int height;
    private final int blockWidth;
    private final int blockHeight;
    private final int mapSize;
    private final int drawScale;
    private final int mapMarginX;
    private final int mapMarginY;
    private final Color backgroundColor;
    private final Color[][] layers;
    private final Color[] compositePixels;
    private final boolean[] layerVisible;
    private final int[] layerOpacityPercent;
    private final int[] layerLabels;
    private final int[] tileVersions;
    private final boolean[] dirtyTiles;
    private final BitSet[] changedSamples;
    private final int[] sampleBaseVersions;
    private int activeLayerCount = 1;
    private int activeLayerIndex;
    private int version;
    private final int[] layerStamps = new int[LAYER_COUNT];
    private int layerStampCounter;
    // 되돌리기에 넣은 마지막 복사본. 그 뒤로 안 바뀐 레이어는 다시 복사하지 않고 같이 쓴다.
    private final Color[][] keptLayers = new Color[LAYER_COUNT][];
    private final int[] keptStamps = new int[LAYER_COUNT];

    public PixelCanvas(
            int width,
            int height,
            int blockWidth,
            int blockHeight,
            int mapSize,
            int drawScale,
            int mapMarginX,
            int mapMarginY,
            Color backgroundColor
    ) {
        this.width = width;
        this.height = height;
        this.blockWidth = blockWidth;
        this.blockHeight = blockHeight;
        this.mapSize = mapSize;
        this.drawScale = drawScale;
        this.mapMarginX = mapMarginX;
        this.mapMarginY = mapMarginY;
        this.backgroundColor = backgroundColor;
        this.layers = new Color[LAYER_COUNT][width * height];
        this.compositePixels = new Color[width * height];
        this.layerVisible = new boolean[LAYER_COUNT];
        this.layerOpacityPercent = new int[LAYER_COUNT];
        this.layerLabels = new int[LAYER_COUNT];
        Arrays.fill(layerVisible, true);
        Arrays.fill(layerOpacityPercent, 100);
        this.tileVersions = new int[blockWidth * blockHeight];
        this.dirtyTiles = new boolean[blockWidth * blockHeight];
        this.changedSamples = new BitSet[tileVersions.length];
        this.sampleBaseVersions = new int[tileVersions.length];
        clear();
    }

    public synchronized void clear() {
        stampLayers();
        for (int layer = 0; layer < layers.length; layer++) {
            Arrays.fill(layers[layer], null);
        }
        Arrays.fill(layerVisible, true);
        Arrays.fill(layerOpacityPercent, 100);
        for (int layer = 0; layer < layerLabels.length; layer++) {
            layerLabels[layer] = layer + 1;
        }
        activeLayerCount = 1;
        activeLayerIndex = 0;
        rebuildComposite();
        version++;
        Arrays.fill(tileVersions, version);
        markAllTilesDirty();
    }

    public synchronized void clearPixels() {
        stampLayers();
        for (int layer = 0; layer < layers.length; layer++) {
            Arrays.fill(layers[layer], null);
        }
        rebuildComposite();
        version++;
        Arrays.fill(tileVersions, version);
        markAllTilesDirty();
    }

    public synchronized void clearActiveLayer() {
        stampLayers();
        Arrays.fill(layers[activeLayerIndex], null);
        rebuildComposite();
        version++;
        Arrays.fill(tileVersions, version);
        markAllTilesDirty();
    }

    public synchronized void setPixel(int x, int y, Color color) {
        if (x < 0 || x >= width || y < 0 || y >= height) {
            return;
        }

        int index = y * width + x;
        if (Objects.equals(layers[activeLayerIndex][index], color)) {
            return;
        }

        Color before = compositePixels[index];
        layers[activeLayerIndex][index] = color;
        layerStamps[activeLayerIndex] = ++layerStampCounter;
        updateCompositePixel(index);
        version++;
        if (!Objects.equals(before, compositePixels[index])) markDirtyTiles(x, y);
    }

    public synchronized void erasePixel(int x, int y) {
        if (x < 0 || x >= width || y < 0 || y >= height) {
            return;
        }

        int index = y * width + x;
        if (layers[activeLayerIndex][index] == null) {
            return;
        }

        Color before = compositePixels[index];
        layers[activeLayerIndex][index] = null;
        layerStamps[activeLayerIndex] = ++layerStampCounter;
        updateCompositePixel(index);
        version++;
        if (!Objects.equals(before, compositePixels[index])) markDirtyTiles(x, y);
    }

    public synchronized Color getPixel(int x, int y) {
        if (x < 0 || x >= width || y < 0 || y >= height) {
            return backgroundColor;
        }
        int index = y * width + x;
        return compositePixels[index];
    }

    public synchronized Color getActiveLayerPixel(int x, int y) {
        if (x < 0 || x >= width || y < 0 || y >= height) {
            return null;
        }
        return layers[activeLayerIndex][y * width + x];
    }

    public synchronized Color getPixelWithoutActiveLayer(int x, int y) {
        if (x < 0 || x >= width || y < 0 || y >= height) {
            return backgroundColor;
        }
        return compositePixel(y * width + x, activeLayerIndex);
    }

    public synchronized boolean hasPaintedPixels() {
        for (Color[] layer : layers) {
            for (Color color : layer) {
                if (color != null) {
                    return true;
                }
            }
        }
        return false;
    }

    public synchronized int version() {
        return version;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public int blockWidth() {
        return blockWidth;
    }

    public int blockHeight() {
        return blockHeight;
    }

    public int mapSize() {
        return mapSize;
    }

    public int drawScale() {
        return drawScale;
    }

    public int mapMarginX() {
        return mapMarginX;
    }

    public int mapMarginY() {
        return mapMarginY;
    }

    public synchronized Color[] snapshot() {
        return compositePixels.clone();
    }

    public synchronized Color[] snapshotMapTile(int tileX, int tileY) {
        Color[] snapshot = new Color[mapSize * mapSize];
        int panelOffsetX = tileX * mapSize;
        int panelOffsetY = tileY * mapSize;
        for (int y = 0; y < mapSize; y++) {
            for (int x = 0; x < mapSize; x++) {
                int panelX = panelOffsetX + x;
                int panelY = panelOffsetY + y;
                if (panelX < mapMarginX || panelY < mapMarginY) {
                    continue;
                }

                int imageX = (panelX - mapMarginX) / drawScale;
                int imageY = (panelY - mapMarginY) / drawScale;
                if (imageX < 0 || imageX >= width || imageY < 0 || imageY >= height) {
                    continue;
                }

                snapshot[y * mapSize + x] = compositePixels[imageY * width + imageX];
            }
        }
        return snapshot;
    }

    public synchronized void restore(Color[] snapshot) {
        stampLayers();
        if (snapshot.length != layers[0].length) {
            return;
        }

        for (int layer = 0; layer < layers.length; layer++) {
            Arrays.fill(layers[layer], null);
        }
        System.arraycopy(snapshot, 0, layers[0], 0, layers[0].length);
        Arrays.fill(layerVisible, true);
        Arrays.fill(layerOpacityPercent, 100);
        for (int layer = 0; layer < layerLabels.length; layer++) {
            layerLabels[layer] = layer + 1;
        }
        activeLayerCount = 1;
        activeLayerIndex = 0;
        rebuildComposite();
        version++;
        Arrays.fill(tileVersions, version);
        markAllTilesDirty();
    }

    public synchronized LayerSnapshot layerSnapshot() {
        Color[][] layerCopies = new Color[layers.length][];
        for (int layer = 0; layer < layers.length; layer++) {
            if (keptLayers[layer] == null || keptStamps[layer] != layerStamps[layer]) {
                keptLayers[layer] = layers[layer].clone();
                keptStamps[layer] = layerStamps[layer];
            }
            layerCopies[layer] = keptLayers[layer];
        }
        return new LayerSnapshot(layerCopies, layerVisible.clone(), layerOpacityPercent.clone(), layerLabels.clone(), activeLayerCount, activeLayerIndex);
    }

    public synchronized void restore(LayerSnapshot snapshot) {
        stampLayers();
        if (snapshot.layers().length != layers.length
                || snapshot.visible().length != layerVisible.length
                || snapshot.opacityPercent().length != layerOpacityPercent.length
                || snapshot.labels().length != layerLabels.length) {
            return;
        }
        for (int layer = 0; layer < layers.length; layer++) {
            if (snapshot.layers()[layer].length != layers[layer].length) {
                return;
            }
        }

        for (int layer = 0; layer < layers.length; layer++) {
            System.arraycopy(snapshot.layers()[layer], 0, layers[layer], 0, layers[layer].length);
            keptLayers[layer] = snapshot.layers()[layer];
            keptStamps[layer] = layerStamps[layer];
        }
        System.arraycopy(snapshot.visible(), 0, layerVisible, 0, layerVisible.length);
        System.arraycopy(snapshot.opacityPercent(), 0, layerOpacityPercent, 0, layerOpacityPercent.length);
        System.arraycopy(snapshot.labels(), 0, layerLabels, 0, layerLabels.length);
        activeLayerCount = Math.max(1, Math.min(layers.length, snapshot.activeLayerCount()));
        activeLayerIndex = Math.max(0, Math.min(activeLayerCount - 1, snapshot.activeLayerIndex()));
        rebuildComposite();
        version++;
        Arrays.fill(tileVersions, version);
        markAllTilesDirty();
    }

    public synchronized int activeLayerCount() {
        return activeLayerCount;
    }

    public synchronized int activeLayerIndex() {
        return activeLayerIndex;
    }

    /** 레이어의 그림이 바뀔 때마다 달라지는 번호. */
    public synchronized int layerStamp(int layerIndex) {
        return layerStamps[layerIndex];
    }

    private void stampLayers() {
        for (int layer = 0; layer < layerStamps.length; layer++) {
            layerStamps[layer] = ++layerStampCounter;
        }
    }

    /** 이 레이어에 그린 것만 종이 위에 줄여 그린다. 긴 변이 size다. */
    public synchronized java.awt.image.BufferedImage layerThumbnail(int layerIndex, int size) {
        int longest = Math.max(width, height);
        int columns = Math.max(1, width * size / longest);
        int rows = Math.max(1, height * size / longest);
        Color[] pixels = layers[layerIndex];
        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(columns, rows, java.awt.image.BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < rows; y++) {
            int fromY = y * height / rows;
            int toY = Math.max(fromY + 1, (y + 1) * height / rows);
            for (int x = 0; x < columns; x++) {
                int fromX = x * width / columns;
                int toX = Math.max(fromX + 1, (x + 1) * width / columns);
                int red = 0;
                int green = 0;
                int blue = 0;
                for (int sourceY = fromY; sourceY < toY; sourceY++) {
                    for (int sourceX = fromX; sourceX < toX; sourceX++) {
                        Color color = pixels[sourceY * width + sourceX];
                        int rgb = (color == null ? backgroundColor : color).getRGB();
                        red += (rgb >> 16) & 255;
                        green += (rgb >> 8) & 255;
                        blue += rgb & 255;
                    }
                }
                int count = (toX - fromX) * (toY - fromY);
                image.setRGB(x, y, red / count << 16 | green / count << 8 | blue / count);
            }
        }
        return image;
    }

    public synchronized int layerLabel(int layerIndex) {
        if (layerIndex < 0 || layerIndex >= activeLayerCount) {
            return layerIndex + 1;
        }
        return layerLabels[layerIndex];
    }

    public synchronized void setActiveLayerIndex(int layerIndex) {
        int clamped = Math.max(0, Math.min(activeLayerCount - 1, layerIndex));
        if (activeLayerIndex == clamped) {
            return;
        }
        activeLayerIndex = clamped;
    }

    public synchronized boolean isLayerVisible(int layerIndex) {
        if (layerIndex < 0 || layerIndex >= activeLayerCount) {
            return false;
        }
        return layerVisible[layerIndex];
    }

    public synchronized void setLayerVisible(int layerIndex, boolean visible) {
        if (layerIndex < 0 || layerIndex >= activeLayerCount || layerVisible[layerIndex] == visible) {
            return;
        }
        layerVisible[layerIndex] = visible;
        rebuildComposite();
        version++;
        Arrays.fill(tileVersions, version);
        markAllTilesDirty();
    }

    public synchronized int layerOpacityPercent(int layerIndex) {
        if (layerIndex < 0 || layerIndex >= activeLayerCount) {
            return 100;
        }
        return layerOpacityPercent[layerIndex];
    }

    public synchronized boolean setLayerOpacityPercent(int layerIndex, int opacityPercent) {
        if (layerIndex < 0 || layerIndex >= activeLayerCount) {
            return false;
        }

        int clamped = Math.max(0, Math.min(100, opacityPercent));
        if (layerOpacityPercent[layerIndex] == clamped) {
            return false;
        }

        layerOpacityPercent[layerIndex] = clamped;
        rebuildComposite();
        version++;
        Arrays.fill(tileVersions, version);
        markAllTilesDirty();
        return true;
    }

    public synchronized boolean addLayer() {
        stampLayers();
        if (activeLayerCount >= layers.length) {
            return false;
        }

        Arrays.fill(layers[activeLayerCount], null);
        layerVisible[activeLayerCount] = true;
        layerOpacityPercent[activeLayerCount] = 100;
        layerLabels[activeLayerCount] = nextAvailableLayerLabel();
        activeLayerIndex = activeLayerCount;
        activeLayerCount++;
        rebuildComposite();
        version++;
        Arrays.fill(tileVersions, version);
        markAllTilesDirty();
        return true;
    }

    /** 고른 레이어 바로 위에 새 레이어를 넣고 그것을 고른다. */
    public synchronized boolean addLayerAboveActive() {
        if (activeLayerCount >= layers.length) {
            return false;
        }

        stampLayers();
        int at = activeLayerIndex;
        int moved = activeLayerCount - at;
        int label = nextAvailableLayerLabel();
        Color[] added = layers[activeLayerCount];
        Arrays.fill(added, null);
        System.arraycopy(layers, at, layers, at + 1, moved);
        System.arraycopy(layerVisible, at, layerVisible, at + 1, moved);
        System.arraycopy(layerOpacityPercent, at, layerOpacityPercent, at + 1, moved);
        System.arraycopy(layerLabels, at, layerLabels, at + 1, moved);
        layers[at] = added;
        layerVisible[at] = true;
        layerOpacityPercent[at] = 100;
        layerLabels[at] = label;
        activeLayerCount++;
        rebuildComposite();
        version++;
        Arrays.fill(tileVersions, version);
        markAllTilesDirty();
        return true;
    }

    public synchronized boolean moveLayerUp(int layerIndex) {
        if (layerIndex < 0 || layerIndex >= activeLayerCount - 1) {
            return false;
        }

        swapLayers(layerIndex, layerIndex + 1);
        return true;
    }

    public synchronized boolean moveLayerDown(int layerIndex) {
        if (layerIndex <= 0 || layerIndex >= activeLayerCount) {
            return false;
        }

        swapLayers(layerIndex, layerIndex - 1);
        return true;
    }

    public synchronized boolean moveLayerTo(int fromIndex, int toIndex) {
        stampLayers();
        if (fromIndex < 0 || fromIndex >= activeLayerCount || toIndex < 0 || toIndex >= activeLayerCount || fromIndex == toIndex) {
            return false;
        }

        Color[] movingLayer = layers[fromIndex];
        boolean movingVisible = layerVisible[fromIndex];
        int movingOpacityPercent = layerOpacityPercent[fromIndex];
        int movingLabel = layerLabels[fromIndex];
        if (fromIndex < toIndex) {
            System.arraycopy(layers, fromIndex + 1, layers, fromIndex, toIndex - fromIndex);
            System.arraycopy(layerVisible, fromIndex + 1, layerVisible, fromIndex, toIndex - fromIndex);
            System.arraycopy(layerOpacityPercent, fromIndex + 1, layerOpacityPercent, fromIndex, toIndex - fromIndex);
            System.arraycopy(layerLabels, fromIndex + 1, layerLabels, fromIndex, toIndex - fromIndex);
        } else {
            System.arraycopy(layers, toIndex, layers, toIndex + 1, fromIndex - toIndex);
            System.arraycopy(layerVisible, toIndex, layerVisible, toIndex + 1, fromIndex - toIndex);
            System.arraycopy(layerOpacityPercent, toIndex, layerOpacityPercent, toIndex + 1, fromIndex - toIndex);
            System.arraycopy(layerLabels, toIndex, layerLabels, toIndex + 1, fromIndex - toIndex);
        }
        layers[toIndex] = movingLayer;
        layerVisible[toIndex] = movingVisible;
        layerOpacityPercent[toIndex] = movingOpacityPercent;
        layerLabels[toIndex] = movingLabel;

        if (activeLayerIndex == fromIndex) {
            activeLayerIndex = toIndex;
        } else if (fromIndex < activeLayerIndex && activeLayerIndex <= toIndex) {
            activeLayerIndex--;
        } else if (toIndex <= activeLayerIndex && activeLayerIndex < fromIndex) {
            activeLayerIndex++;
        }

        version++;
        rebuildComposite();
        Arrays.fill(tileVersions, version);
        markAllTilesDirty();
        return true;
    }

    public synchronized boolean deleteLayer(int layerIndex) {
        stampLayers();
        if (activeLayerCount <= 1 || layerIndex < 0 || layerIndex >= activeLayerCount) {
            return false;
        }

        boolean deletedActiveLayer = activeLayerIndex == layerIndex;
        int lastIndex = activeLayerCount - 1;
        if (layerIndex < lastIndex) {
            System.arraycopy(layers, layerIndex + 1, layers, layerIndex, lastIndex - layerIndex);
            System.arraycopy(layerVisible, layerIndex + 1, layerVisible, layerIndex, lastIndex - layerIndex);
            System.arraycopy(layerOpacityPercent, layerIndex + 1, layerOpacityPercent, layerIndex, lastIndex - layerIndex);
            System.arraycopy(layerLabels, layerIndex + 1, layerLabels, layerIndex, lastIndex - layerIndex);
        }
        layers[lastIndex] = new Color[width * height];
        layerVisible[lastIndex] = true;
        layerOpacityPercent[lastIndex] = 100;
        layerLabels[lastIndex] = lastIndex + 1;
        activeLayerCount--;
        if (deletedActiveLayer) {
            activeLayerIndex = Math.min(layerIndex, activeLayerCount - 1);
        } else if (activeLayerIndex > layerIndex) {
            activeLayerIndex--;
        }
        rebuildComposite();
        version++;
        Arrays.fill(tileVersions, version);
        markAllTilesDirty();
        return true;
    }

    public synchronized int tileVersion(int tileX, int tileY) {
        return tileVersions[tileY * blockWidth + tileX];
    }

    private Color compositePixel(int index) {
        return compositePixel(index, -1);
    }

    private Color compositePixel(int index, int excludedLayer) {
        Color result = backgroundColor;
        for (int layer = activeLayerCount - 1; layer >= 0; layer--) {
            if (layer == excludedLayer || !layerVisible[layer]) {
                continue;
            }
            Color color = layers[layer][index];
            if (color != null) {
                result = blend(result, color, layerOpacityPercent[layer]);
            }
        }
        return result;
    }

    private void rebuildComposite() {
        for (int index = 0; index < compositePixels.length; index++) {
            updateCompositePixel(index);
        }
    }

    private void updateCompositePixel(int index) {
        compositePixels[index] = compositePixel(index);
    }

    private Color blend(Color bottom, Color top, int opacityPercent) {
        if (opacityPercent >= 100) {
            return top;
        }
        if (opacityPercent <= 0) {
            return bottom;
        }

        double opacity = opacityPercent / 100.0D;
        double inverse = 1.0D - opacity;
        return new Color(
                (int) Math.round(top.getRed() * opacity + bottom.getRed() * inverse),
                (int) Math.round(top.getGreen() * opacity + bottom.getGreen() * inverse),
                (int) Math.round(top.getBlue() * opacity + bottom.getBlue() * inverse)
        );
    }

    private void swapLayers(int first, int second) {
        stampLayers();
        Color[] colors = layers[first];
        layers[first] = layers[second];
        layers[second] = colors;

        boolean visible = layerVisible[first];
        layerVisible[first] = layerVisible[second];
        layerVisible[second] = visible;

        int opacityPercent = layerOpacityPercent[first];
        layerOpacityPercent[first] = layerOpacityPercent[second];
        layerOpacityPercent[second] = opacityPercent;

        int label = layerLabels[first];
        layerLabels[first] = layerLabels[second];
        layerLabels[second] = label;

        if (activeLayerIndex == first) {
            activeLayerIndex = second;
        } else if (activeLayerIndex == second) {
            activeLayerIndex = first;
        }

        version++;
        rebuildComposite();
        Arrays.fill(tileVersions, version);
        markAllTilesDirty();
    }

    public synchronized int[] dirtyTileIndexes() {
        int count = 0;
        for (boolean dirtyTile : dirtyTiles) {
            if (dirtyTile) {
                count++;
            }
        }
        int[] indexes = new int[count];
        int writeIndex = 0;
        for (int index = 0; index < dirtyTiles.length; index++) {
            if (dirtyTiles[index]) {
                indexes[writeIndex++] = index;
            }
        }
        return indexes;
    }

    public synchronized void clearDirtyTile(int tileIndex) {
        if (tileIndex < 0 || tileIndex >= dirtyTiles.length) {
            return;
        }
        dirtyTiles[tileIndex] = false;
    }

    private int nextAvailableLayerLabel() {
        for (int label = 1; label <= LAYER_COUNT; label++) {
            boolean used = false;
            for (int layer = 0; layer < activeLayerCount; layer++) {
                if (layerLabels[layer] == label) {
                    used = true;
                    break;
                }
            }
            if (!used) {
                return label;
            }
        }
        return activeLayerCount + 1;
    }

    private void markDirtyTiles(int x, int y) {
        if (supportsRgbSamples()) {
            int tile = (y / 64) * blockWidth + x / 64;
            if (changedSamples[tile] == null) changedSamples[tile] = new BitSet(4096);
            changedSamples[tile].set((y % 64) * 64 + x % 64);
            tileVersions[tile] = version;
            dirtyTiles[tile] = true;
            return;
        }
        int panelX1 = mapMarginX + x * drawScale;
        int panelY1 = mapMarginY + y * drawScale;
        int panelX2 = panelX1 + drawScale - 1;
        int panelY2 = panelY1 + drawScale - 1;

        markDirtyTile(panelX1 / mapSize, panelY1 / mapSize);
        markDirtyTile(panelX2 / mapSize, panelY1 / mapSize);
        markDirtyTile(panelX1 / mapSize, panelY2 / mapSize);
        markDirtyTile(panelX2 / mapSize, panelY2 / mapSize);
    }

    private void markDirtyTile(int tileX, int tileY) {
        if (tileX < 0 || tileX >= blockWidth || tileY < 0 || tileY >= blockHeight) {
            return;
        }
        int tileIndex = tileY * blockWidth + tileX;
        tileVersions[tileIndex] = version;
        dirtyTiles[tileIndex] = true;
    }

    private void markAllTilesDirty() {
        Arrays.fill(dirtyTiles, true);
        Arrays.fill(changedSamples, null);
        System.arraycopy(tileVersions, 0, sampleBaseVersions, 0, tileVersions.length);
    }

    // One 128x128 RGB map stores 64x64 logical samples. Other layouts use full snapshots.
    private boolean supportsRgbSamples() {
        return mapSize == 128 && drawScale == 2 && mapMarginX == 0 && mapMarginY == 0
                && width == blockWidth * 64 && height == blockHeight * 64;
    }

    public record RgbChanges(int[] offsets, Color[] colors) {}

    // Renderer history is independent of the per-recipient delivery queue. A missed
    // baseline, layer rebuild or large edit always falls back to a full snapshot.
    public synchronized RgbChanges takeRgbChanges(int tileX, int tileY, int from, int to) {
        if (!supportsRgbSamples()) return null;
        int tile = tileY * blockWidth + tileX;
        if (tileVersions[tile] != to) return null;
        BitSet samples = changedSamples[tile];
        int base = sampleBaseVersions[tile];
        sampleBaseVersions[tile] = to;
        if (samples == null) return null;
        int count = samples.cardinality();
        if (from != base || count == 0 || count > 256) {
            samples.clear();
            return null;
        }
        int[] offsets = new int[count];
        Color[] colors = new Color[count];
        int i = 0;
        for (int s = samples.nextSetBit(0); s >= 0; s = samples.nextSetBit(s + 1)) {
            int x = s % 64, y = s / 64;
            offsets[i] = (y * 128 + x) * 2;
            colors[i++] = compositePixels[(tileY * 64 + y) * width + tileX * 64 + x];
        }
        samples.clear();
        return new RgbChanges(offsets, colors);
    }

    /** 레이어 배열은 다른 복사본과 같이 쓰므로 고치면 안 된다. */
    public record LayerSnapshot(Color[][] layers, boolean[] visible, int[] opacityPercent, int[] labels, int activeLayerCount, int activeLayerIndex) {
    }
}
