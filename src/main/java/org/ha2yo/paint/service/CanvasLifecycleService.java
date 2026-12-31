package org.ha2yo.paint.service;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.GlowItemFrame;
import org.bukkit.entity.ItemFrame;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.entity.Player;
import io.papermc.paper.event.player.PlayerTrackEntityEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.ha2yo.paint.model.BlockKey;
import org.ha2yo.paint.model.CanvasPlane;
import org.ha2yo.paint.model.PixelCanvas;
import org.ha2yo.paint.model.PlayerCanvas;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class CanvasLifecycleService implements Listener {
    private CanvasMapSyncService directUpdates;
    private boolean frameHookFailed;
    private boolean frameHookVerified;

    public void enableDirectUpdates(CanvasMapSyncService updates) {
        directUpdates = updates;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    // Entity tracking is chunk-dependent. A viewer can enter after an idle
    // canvas's last stroke without receiving a tracking event for a distant frame.
    @EventHandler(priority = EventPriority.MONITOR)
    public void onViewerJoin(PlayerJoinEvent event) {
        queueInitialMaps(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onViewerWorldChange(PlayerChangedWorldEvent event) {
        queueInitialMaps(event.getPlayer());
    }

    private void queueInitialMaps(Player viewer) {
        for (PlayerCanvas canvas : canvases.values()) {
            if (canvas.plane().worldId().equals(viewer.getWorld().getUID())) {
                directUpdates.trackingStarted(canvas, viewer);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTrackFrame(PlayerTrackEntityEvent event) {
        if (!(event.getEntity() instanceof GlowItemFrame)) return;
        PlayerCanvas canvas = canvasByFrame(event.getEntity().getUniqueId());
        if (canvas != null) directUpdates.trackingStarted(canvas, event.getPlayer());
    }

    // Paper 26.3 ServerEntity reads this cache only for its periodic map poll.
    // Keep the item's actual map component and entity metadata intact.
    private void disableFramePoll(ItemFrame frame) {
        if (frameHookFailed || !frame.isFixed()) return;
        try {
            Object handle = frame.getClass().getMethod("getHandle").invoke(frame);
            var cache = handle.getClass().getField("cachedMapId");
            if (!cache.getType().getSimpleName().equals("MapId") || cache.get(handle) == null) {
                throw new IllegalStateException("Unexpected map cache");
            }
            cache.set(handle, null);
            if (!frameHookVerified) {
                frameHookVerified = true;
                plugin.getLogger().info("Direct canvas map updates active (Paper 26.3)");
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            frameHookFailed = true;
            plugin.getLogger().warning("Keeping Paper frame polling: " + error);
        }
    }
    private final Plugin plugin;
    private final String canvasFrameTag;
    private final Map<UUID, PlayerCanvas> canvases = new HashMap<>();
    private final Map<BlockKey, PlayerCanvas> blockCanvases = new HashMap<>();
    private final Map<UUID, PlayerCanvas> frameCanvases = new HashMap<>();
    private final Set<BlockKey> generatedCanvasBlocks = new HashSet<>();

    public CanvasLifecycleService(Plugin plugin, String canvasFrameTag) {
        this.plugin = plugin;
        this.canvasFrameTag = canvasFrameTag;
    }

    public PlayerCanvas create(UUID ownerId, PixelCanvas pixelCanvas, Location origin, BlockFace facing, BlockFace right, MapItemFactory mapItemFactory) {
        World world = origin.getWorld();
        if (world == null) {
            throw new IllegalArgumentException("origin world is null");
        }
        BlockFace front = facing.getOppositeFace();
        PlayerCanvas canvas = new PlayerCanvas(
                ownerId,
                new CanvasPlane(world.getUID(), origin.getBlockX(), origin.getBlockY(), origin.getBlockZ(), facing, right),
                pixelCanvas,
                pixelCanvas.blockWidth() * pixelCanvas.blockHeight()
        );
        canvases.put(ownerId, canvas);
        boolean direct = directUpdates != null && !frameHookFailed
                && pixelCanvas.blockWidth() == 5 && pixelCanvas.blockHeight() == 5;

        for (int y = 0; y < pixelCanvas.blockHeight(); y++) {
            for (int x = 0; x < pixelCanvas.blockWidth(); x++) {
                Block block = world.getBlockAt(origin).getRelative(right, x).getRelative(BlockFace.UP, y);
                BlockKey blockKey = BlockKey.from(block);
                canvas.blocks().add(blockKey);
                // 벽에 붙인 캔버스는 벽을 그대로 둔다. 빈 곳에 세울 때만 뒷면을 채운다.
                if (block.getType().isAir()) {
                    block.setType(Material.BLACK_CONCRETE, false);
                    generatedCanvasBlocks.add(blockKey);
                }
                blockCanvases.put(blockKey, canvas);

                ItemFrame frame = spawnMapFrame(world, block, front);
                canvas.frameIds().add(frame.getUniqueId());
                frameCanvases.put(frame.getUniqueId(), canvas);
                frame.setItem(mapItemFactory.create(world, canvas, x, pixelCanvas.blockHeight() - 1 - y), false);
                if (direct) disableFramePoll(frame);
            }
        }
        // The initial tracking event can fire before the frame is indexed.
        if (direct) directUpdates.startDirect(canvas);
        return canvas;
    }

    public PlayerCanvas remove(UUID ownerId) {
        return remove(ownerId, true);
    }

    public PlayerCanvas remove(UUID ownerId, boolean clearBlocks) {
        PlayerCanvas canvas = canvases.remove(ownerId);
        if (canvas == null) {
            return null;
        }

        for (UUID frameId : canvas.frameIds()) {
            frameCanvases.remove(frameId);
            Entity entity = Bukkit.getEntity(frameId);
            if (entity != null) {
                entity.remove();
            }
        }
        for (BlockKey blockKey : canvas.blocks()) {
            blockCanvases.remove(blockKey);
            World world = Bukkit.getServer().getWorld(blockKey.worldId());
            if (world != null && generatedCanvasBlocks.remove(blockKey)) {
                if (clearBlocks) {
                    Block block = world.getBlockAt(blockKey.x(), blockKey.y(), blockKey.z());
                    if (block.getType() == Material.BLACK_CONCRETE) block.setType(Material.AIR, false);
                }
            }
        }
        return canvas;
    }

    public PlayerCanvas canvas(UUID ownerId) {
        return canvases.get(ownerId);
    }

    public PlayerCanvas canvasByBlock(BlockKey key) {
        return blockCanvases.get(key);
    }

    public PlayerCanvas canvasByFrame(UUID frameId) {
        return frameCanvases.get(frameId);
    }

    public boolean hasCanvas(UUID ownerId) {
        return canvases.containsKey(ownerId);
    }

    public boolean grantEditAccess(UUID ownerId, UUID editorId) {
        PlayerCanvas canvas = canvases.get(ownerId);
        return canvas != null && canvas.grantEditor(editorId);
    }

    public boolean revokeEditAccess(UUID ownerId, UUID editorId) {
        PlayerCanvas canvas = canvases.get(ownerId);
        return canvas != null && canvas.revokeEditor(editorId);
    }

    public boolean setCanvasVisibleFor(UUID ownerId, Player viewer, boolean visible) {
        PlayerCanvas canvas = canvases.get(ownerId);
        if (canvas == null || viewer == null) {
            return false;
        }

        canvas.setVisibleFor(viewer.getUniqueId(), visible);
        if (visible && directUpdates != null) directUpdates.trackingStarted(canvas, viewer);
        for (UUID frameId : canvas.frameIds()) {
            Entity entity = Bukkit.getEntity(frameId);
            if (entity == null) {
                continue;
            }
            if (visible) {
                viewer.showEntity(plugin, entity);
            } else {
                viewer.hideEntity(plugin, entity);
            }
        }
        return true;
    }

    public boolean hasBlock(BlockKey key) {
        return blockCanvases.containsKey(key);
    }

    public boolean hasFrame(UUID frameId) {
        return frameCanvases.containsKey(frameId);
    }

    public boolean isEmpty() {
        return canvases.isEmpty();
    }

    public Collection<PlayerCanvas> canvases() {
        return canvases.values();
    }

    public Set<UUID> ownerIds() {
        return Set.copyOf(canvases.keySet());
    }

    private ItemFrame spawnMapFrame(World world, Block backingBlock, BlockFace front) {
        Location location = backingBlock.getRelative(front).getLocation().add(0.5D, 0.5D, 0.5D);
        ItemFrame frame = world.spawn(location, GlowItemFrame.class,
                entity -> PaintTransientCleanupService.prepare(entity, canvasFrameTag));
        frame.setFacingDirection(front, true);
        frame.setFixed(true);
        frame.setVisible(false);
        return frame;
    }

    @FunctionalInterface
    public interface MapItemFactory {
        ItemStack create(World world, PlayerCanvas canvas, int tileX, int tileY);
    }
}
