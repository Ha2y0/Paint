package org.ha2yo.paint.service;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.GlowItemFrame;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.map.MapView;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.ha2yo.paint.Paint;
import org.ha2yo.paint.model.CanvasPlane;
import org.ha2yo.paint.model.PixelCanvas;
import org.ha2yo.paint.model.PlayerCanvas;
import org.ha2yo.paint.renderer.GalleryImageMapRenderer;
import org.ha2yo.paint.renderer.LayerBoardPainter;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;

/** 캔버스 바로 옆에 지도 칸으로 세우는 레이어 판. */
final class LayerBoardService {
    // 그리는 동안에는 작은 그림을 고치지 않는다. 이만큼 손이 멈추면 고친다.
    private static final long REFRESH_TICKS = 10L;
    private static final double FRAME_DEPTH = 0.0625D;

    private final Paint plugin;
    private final String displayTag;
    private final int mapSize;
    private final Color backgroundColor;
    private final BooleanSupplier shaderRgbEnabled;
    private final ReusableMapPoolService reusableMaps;
    private final BiConsumer<Entity, PlayerCanvas> visibility;
    private final LayerBoardPainter painter;
    private final Map<UUID, Board> boards = new HashMap<>();

    LayerBoardService(
            Paint plugin,
            String displayTag,
            int mapSize,
            Color backgroundColor,
            BooleanSupplier shaderRgbEnabled,
            ReusableMapPoolService reusableMaps,
            BiConsumer<Entity, PlayerCanvas> visibility
    ) {
        this.plugin = plugin;
        this.displayTag = displayTag;
        this.mapSize = mapSize;
        this.backgroundColor = backgroundColor;
        this.shaderRgbEnabled = shaderRgbEnabled;
        this.reusableMaps = reusableMaps;
        this.visibility = visibility;
        this.painter = new LayerBoardPainter(mapSize);
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            painter.closed();
            BufferedImage blank = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
            painter.open(List.of(new LayerBoardPainter.Row("레이어 1", 100, false, blank)), 0, true);
        });
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::refreshSettled, REFRESH_TICKS, REFRESH_TICKS);
    }

    boolean has(UUID ownerId) {
        return boards.containsKey(ownerId);
    }

    /** 판을 그리고 칸들의 id를 돌려준다. 크기가 같으면 칸은 두고 달라진 그림만 바꾼다. */
    List<UUID> update(PlayerCanvas canvas) {
        World world = plugin.getServer().getWorld(canvas.plane().worldId());
        if (world == null) {
            remove(canvas.ownerId());
            return List.of();
        }
        PixelCanvas pixels = canvas.pixelCanvas();
        boolean open = canvas.layerPanelOpen();
        int columns = open ? LayerBoardPainter.COLUMNS : 1;
        int rows = open ? pixels.activeLayerCount() + LayerBoardPainter.EXTRA_ROWS : 1;
        Board board = boards.get(canvas.ownerId());
        if (board == null || board.canvas != canvas || board.columns != columns || board.rows != rows) {
            Map<Integer, BufferedImage> thumbnails = board != null && board.canvas == canvas ? board.thumbnails : new HashMap<>();
            remove(canvas.ownerId());
            board = new Board(canvas, columns, rows, thumbnails, reusableMaps.acquire(world, columns * rows));
            boards.put(canvas.ownerId(), board);
            try {
                spawnFrames(world, board);
            } catch (RuntimeException failure) {
                remove(canvas.ownerId());
                throw failure;
            }
        }
        draw(world, board);
        return List.copyOf(board.frameIds);
    }

    void remove(UUID ownerId) {
        Board board = boards.remove(ownerId);
        if (board == null) {
            return;
        }
        for (UUID frameId : board.frameIds) {
            Entity entity = Bukkit.getEntity(frameId);
            if (entity != null) {
                entity.remove();
            }
        }
        reusableMaps.release(board.lease);
    }

    void clearAll() {
        for (UUID ownerId : new ArrayList<>(boards.keySet())) {
            remove(ownerId);
        }
    }

    /** hit은 캔버스 면에서 잰 자리다. 판은 그보다 앞에 있으므로 눈에서 본 선을 따라 당겨 온다. */
    LayerPanelService.LayerControlLook looked(Player player, PlayerCanvas canvas, LayerPanelService.LayerPlaneHit hit, boolean dragging) {
        Board board = boards.get(canvas.ownerId());
        if (board == null) {
            return null;
        }
        CanvasPlane plane = canvas.plane();
        Vector eye = player.getEyeLocation().toVector().subtract(plane.facePoint());
        double eyeU = eye.dot(direction(plane.right()));
        double eyeV = eye.getY();
        double eyeDepth = eye.dot(direction(plane.facing().getOppositeFace()));
        double depth = (board.forward ? 1.0D : 0.0D) + FRAME_DEPTH;
        if (eyeDepth <= depth) {
            return null;
        }
        double reach = (eyeDepth - depth) / eyeDepth;
        double x = eyeU + (hit.u() - eyeU) * reach - canvas.pixelCanvas().blockWidth();
        double y = topRow(board) + 1 - (eyeV + (hit.v() - eyeV) * reach);
        double distance = hit.distance() * reach;
        if (!canvas.layerPanelOpen()) {
            return x >= 0.0D && x < 1.0D && y >= 0.0D && y < 1.0D
                    ? new LayerPanelService.LayerControlLook(canvas, LayerPanelService.LayerControlAction.TOGGLE_PANEL, -1, -1, distance) : null;
        }
        PixelCanvas pixels = canvas.pixelCanvas();
        LayerBoardPainter.Hit spot = LayerBoardPainter.hit(x, y, pixels.activeLayerCount(), pixels.activeLayerIndex(), dragging);
        if (spot == null) {
            return null;
        }
        LayerPanelService.LayerControlAction action = switch (spot.spot()) {
            case CLOSE -> LayerPanelService.LayerControlAction.TOGGLE_PANEL;
            case ADD -> LayerPanelService.LayerControlAction.ADD_LAYER_ABOVE;
            case SELECT -> LayerPanelService.LayerControlAction.SELECT_LAYER;
            case EYE -> LayerPanelService.LayerControlAction.TOGGLE_VISIBILITY;
            case OPACITY -> LayerPanelService.LayerControlAction.SET_LAYER_OPACITY;
            case UP -> LayerPanelService.LayerControlAction.MOVE_LAYER_UP;
            case DOWN -> LayerPanelService.LayerControlAction.MOVE_LAYER_DOWN;
            case DELETE -> LayerPanelService.LayerControlAction.DELETE_LAYER;
        };
        return new LayerPanelService.LayerControlLook(canvas, action, spot.layer(), spot.percent(), distance);
    }

    private void refreshSettled() {
        for (Board board : boards.values()) {
            int version = board.canvas.pixelCanvas().version();
            boolean settled = version == board.seenVersion;
            board.seenVersion = version;
            if (!settled || version == board.drawnVersion || !board.canvas.layerPanelOpen()) {
                continue;
            }
            if (board.rows != board.canvas.pixelCanvas().activeLayerCount() + LayerBoardPainter.EXTRA_ROWS) {
                continue; // 레이어 수가 바뀌면 update가 따로 불린다.
            }
            // 줄이고 그리는 일은 다른 스레드에서 한다. 그 사이 판을 누르면 그쪽 그림이 더 새것이다.
            int drawn = ++board.drawCount;
            board.drawnVersion = version;
            Map<Integer, BufferedImage> known = Map.copyOf(board.thumbnails);
            plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
                OpenImage open = openImage(known, board.canvas.pixelCanvas());
                if (!plugin.isEnabled()) {
                    return;
                }
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    World world = plugin.getServer().getWorld(board.canvas.plane().worldId());
                    if (world != null && boards.get(board.canvas.ownerId()) == board && board.drawCount == drawn
                            && open.image().getHeight() == board.rows * mapSize) {
                        board.thumbnails = open.thumbnails();
                        show(world, board, open.image());
                    }
                });
            });
        }
    }

    private void draw(World world, Board board) {
        PixelCanvas pixels = board.canvas.pixelCanvas();
        board.drawCount++;
        board.drawnVersion = pixels.version();
        if (board.columns == 1) {
            show(world, board, painter.closed());
            return;
        }
        OpenImage open = openImage(board.thumbnails, pixels);
        board.thumbnails = open.thumbnails();
        show(world, board, open.image());
    }

    private void show(World world, Board board, BufferedImage image) {
        List<MapView> changed = new ArrayList<>();
        for (int index = 0; index < board.frameIds.size(); index++) {
            int column = index % board.columns;
            int row = index / board.columns;
            int[] tile = image.getRGB(column * mapSize, row * mapSize, mapSize, mapSize, null, 0, mapSize);
            if (Arrays.equals(tile, board.shown[index])) {
                continue;
            }
            ReusableMapPoolService.PreparedMap prepared = reusableMaps.prepareMap(board.lease, index,
                    new GalleryImageMapRenderer(image, column, row, mapSize, backgroundColor, shaderRgbEnabled.getAsBoolean()));
            if (board.shown[index] == null && Bukkit.getEntity(board.frameIds.get(index)) instanceof ItemFrame frame) {
                frame.setItem(prepared.itemStack(), false);
            }
            board.shown[index] = tile;
            changed.add(prepared.mapView());
        }
        // 액자가 지도를 보내 주는 때를 기다리면 막대가 뚝뚝 끊긴다.
        for (Player viewer : world.getPlayers()) {
            if (board.canvas.canEdit(viewer)) {
                changed.forEach(viewer::sendMap);
            }
        }
    }

    private record OpenImage(BufferedImage image, Map<Integer, BufferedImage> thumbnails) {
    }

    private OpenImage openImage(Map<Integer, BufferedImage> known, PixelCanvas pixels) {
        List<LayerBoardPainter.Row> rows = new ArrayList<>();
        Map<Integer, BufferedImage> used = new HashMap<>();
        for (int layer = 0; layer < pixels.activeLayerCount(); layer++) {
            int stamp = pixels.layerStamp(layer);
            BufferedImage thumbnail = known.get(stamp);
            if (thumbnail == null) {
                thumbnail = pixels.layerThumbnail(layer, LayerBoardPainter.THUMBNAIL);
            }
            used.put(stamp, thumbnail);
            rows.add(new LayerBoardPainter.Row("레이어 " + pixels.layerLabel(layer), pixels.layerOpacityPercent(layer), pixels.isLayerVisible(layer), thumbnail));
        }
        int active = Math.min(pixels.activeLayerIndex(), rows.size() - 1);
        return new OpenImage(painter.open(rows, active, rows.size() < PixelCanvas.LAYER_COUNT), used);
    }

    private void spawnFrames(World world, Board board) {
        CanvasPlane plane = board.canvas.plane();
        BlockFace front = plane.facing().getOppositeFace();
        Block corner = world.getBlockAt(plane.x(), plane.y(), plane.z())
                .getRelative(plane.right(), board.canvas.pixelCanvas().blockWidth())
                .getRelative(BlockFace.UP, topRow(board))
                .getRelative(front);
        Block opposite = corner.getRelative(plane.right(), board.columns - 1).getRelative(BlockFace.DOWN, board.rows - 1);
        // 옆에 갤러리나 다른 판이 붙어 있으면 한 칸 앞에 띄운다.
        board.forward = !world.getNearbyEntities(BoundingBox.of(corner, opposite).expand(-0.05D), entity -> entity instanceof ItemFrame).isEmpty();
        if (board.forward) {
            corner = corner.getRelative(front);
        }
        for (int row = 0; row < board.rows; row++) {
            for (int column = 0; column < board.columns; column++) {
                Block cell = corner.getRelative(plane.right(), column).getRelative(BlockFace.DOWN, row);
                ItemFrame frame = world.spawn(cell.getLocation().add(0.5D, 0.5D, 0.5D), GlowItemFrame.class,
                        entity -> PaintTransientCleanupService.prepare(entity, displayTag));
                board.frameIds.add(frame.getUniqueId());
                frame.setFacingDirection(front, true);
                frame.setFixed(true);
                frame.setVisible(false);
                visibility.accept(frame, board.canvas);
            }
        }
    }

    /** 캔버스 윗변에 맞춘다. 캔버스가 판보다 낮으면 바닥에 맞춘다. */
    private static int topRow(Board board) {
        return Math.max(board.canvas.pixelCanvas().blockHeight(), board.rows) - 1;
    }

    private static Vector direction(BlockFace face) {
        return new Vector(face.getModX(), face.getModY(), face.getModZ());
    }

    private static final class Board {
        private final PlayerCanvas canvas;
        private final int columns;
        private final int rows;
        private Map<Integer, BufferedImage> thumbnails;
        private final ReusableMapPoolService.MapLease lease;
        private final List<UUID> frameIds = new ArrayList<>();
        private final int[][] shown;
        private boolean forward;
        private int drawnVersion;
        private int seenVersion;
        private int drawCount;

        private Board(PlayerCanvas canvas, int columns, int rows, Map<Integer, BufferedImage> thumbnails, ReusableMapPoolService.MapLease lease) {
            this.canvas = canvas;
            this.columns = columns;
            this.rows = rows;
            this.thumbnails = thumbnails;
            this.lease = lease;
            this.shown = new int[columns * rows][];
        }
    }
}
