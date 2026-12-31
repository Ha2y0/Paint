package org.ha2yo.paint.service;

import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class PaintTransientCleanupService implements Listener {
    private record Cell(UUID world, int x, int z) {}

    private final Plugin plugin;
    private final Set<String> transientTags;
    private final String exhibitDisplayTag;
    private final Map<UUID, Cell> active = new HashMap<>();
    private final Map<Cell, Integer> counts = new HashMap<>();
    private final Set<Cell> tickets = new HashSet<>();
    private final Set<Cell> pending = new HashSet<>();

    public PaintTransientCleanupService(Plugin plugin, Set<String> transientTags, String exhibitDisplayTag) {
        this.plugin = plugin;
        this.transientTags = transientTags;
        this.exhibitDisplayTag = exhibitDisplayTag;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    // Called in World's pre-spawn callback, before tracking or a chunk save can see the entity.
    static void prepare(Entity entity, String tag) {
        entity.setPersistent(false);
        entity.addScoreboardTag(tag);
    }

    public void clearWorldState(Iterable<World> worlds) {
        for (World world : worlds) {
            new ArrayList<>(world.getEntities()).forEach(this::removeStale);
        }
    }

    @EventHandler
    public void onLoad(EntitiesLoadEvent event) {
        event.getEntities().forEach(this::removeStale);
    }

    private void removeStale(Entity entity) {
        // Old saves can contain temporary UI. Never infer ownership from blocks or map contents.
        if (entity.isPersistent() && isTemporary(entity) && !active.containsKey(entity.getUniqueId())) {
            entity.remove();
        }
    }

    private boolean isTemporary(Entity entity) {
        if (!(entity instanceof ItemFrame || entity instanceof BlockDisplay || entity instanceof TextDisplay)) {
            return false;
        }
        Set<String> tags = entity.getScoreboardTags();
        if (tags.contains(exhibitDisplayTag)) return false;
        for (String tag : tags) {
            if (transientTags.contains(tag)) return true;
        }
        return false;
    }

    @EventHandler
    public void onAdd(EntityAddToWorldEvent event) {
        Entity entity = event.getEntity();
        if (entity.isPersistent() || !isTemporary(entity)) return;
        var loc = entity.getLocation();
        Cell cell = new Cell(event.getWorld().getUID(), loc.getBlockX() >> 4, loc.getBlockZ() >> 4);
        if (active.putIfAbsent(entity.getUniqueId(), cell) != null) return;
        if (counts.merge(cell, 1, Integer::sum) == 1) reconcileLater(cell);
    }

    @EventHandler
    public void onRemove(EntityRemoveFromWorldEvent event) {
        if (active.isEmpty()) return;
        Cell cell = active.remove(event.getEntity().getUniqueId());
        if (cell == null) return;
        if (counts.computeIfPresent(cell, (key, n) -> n == 1 ? null : n - 1) == null) {
            reconcileLater(cell);
        }
    }

    // One ticket per occupied chunk. Batch close/open in the same tick and avoid re-entering chunk IO.
    private void reconcileLater(Cell cell) {
        if (!plugin.isEnabled() || !pending.add(cell)) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            pending.remove(cell);
            World world = plugin.getServer().getWorld(cell.world());
            if (world == null) {
                tickets.remove(cell);
            } else if (counts.containsKey(cell)) {
                if (!tickets.contains(cell) && world.addPluginChunkTicket(cell.x(), cell.z(), plugin)) {
                    tickets.add(cell);
                }
            } else if (tickets.remove(cell)) {
                world.removePluginChunkTicket(cell.x(), cell.z(), plugin);
            }
        });
    }
}
