package org.ha2yo.paint.service;

import org.bukkit.FluidCollisionMode;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.RayTraceResult;
import org.ha2yo.paint.PaintApplication;
import org.ha2yo.paint.api.PaintHandPalette;
import org.ha2yo.paint.api.PaintPaletteMode;
import org.ha2yo.paint.api.PaintService;
import org.ha2yo.paint.model.tool.Tool;

import java.awt.Color;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * 팔레트의 두 모드. HAND(기본)는 팔레트를 들면 눈앞에 판이 뜨고, BOARD(레거시)는 월드에 판을 세운다.
 * 게임이 handPalette()로 맡은 플레이어의 판은 게임이 틱을 부르고, 나머지는 여기서 부른다.
 */
public final class HandPaletteService implements Listener {
    private final Plugin plugin;
    private final PaintService paint;
    private final Map<UUID, Integer> brushRadii;
    private final Predicate<Player> yields;
    private final PaintPaletteMode usual;
    private final NamespacedKey toolKey;
    private final NamespacedKey seen;
    private final NamespacedKey held;
    private final NamespacedKey choice;
    private final Map<UUID, PaintPaletteMode> modes = new HashMap<>();
    private final Map<UUID, HandPaletteBoard> boards = new HashMap<>();
    private final Map<UUID, HandPaletteBoard> games = new HashMap<>();

    public HandPaletteService(Plugin plugin, PaintService paint, NamespacedKey toolKey, Map<UUID, Integer> brushRadii,
                              Predicate<Player> yields, PaintPaletteMode usual) {
        this.plugin = plugin;
        this.paint = paint;
        this.toolKey = toolKey;
        this.brushRadii = brushRadii;
        this.yields = yields;
        this.usual = usual;
        this.seen = new NamespacedKey(plugin, Tool.PALETTE.itemModel());
        this.held = new NamespacedKey(plugin, "palette_held");
        this.choice = new NamespacedKey(plugin, "palette_mode");
    }

    public void start() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getServer().getOnlinePlayers().forEach(this::recall);
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public void stop() {
        boards.values().forEach(HandPaletteBoard::close);
        games.values().forEach(HandPaletteBoard::close);
        boards.clear();
        games.clear();
    }

    public PaintPaletteMode mode(UUID playerId) {
        return games.containsKey(playerId) ? PaintPaletteMode.HAND : modes.getOrDefault(playerId, usual);
    }

    /** 게임이 맡은 플레이어의 모드는 바꾸지 않는다. */
    public boolean mode(UUID playerId, PaintPaletteMode mode) {
        if (games.containsKey(playerId)) {
            return false;
        }
        modes.put(playerId, mode);
        Player player = plugin.getServer().getPlayer(playerId);
        if (player != null) {
            player.getPersistentDataContainer().set(choice, PersistentDataType.STRING, mode.name());
        }
        if (mode == PaintPaletteMode.BOARD) {
            shut(playerId);
        }
        return true;
    }

    public PaintHandPalette game(Player player, PaintHandPalette.Extra extra) {
        release(player.getUniqueId());
        shut(player.getUniqueId());
        HandPaletteBoard board = board(player, extra == null ? new HandPaletteLook() : extra);
        games.put(player.getUniqueId(), board);
        return board;
    }

    public void release(UUID playerId) {
        HandPaletteBoard board = games.remove(playerId);
        if (board != null) {
            board.close();
        }
    }

    /** 손 팔레트로 받은 클릭이면 true. 이때 Paint의 다른 처리는 하지 않는다. */
    public boolean interact(PlayerInteractEvent event) {
        if (!hit(event.getPlayer())) {
            return false;
        }
        event.setUseInteractedBlock(Event.Result.DENY);
        return !event.getAction().isRightClick() || use(event.getPlayer(), event.getHand());
    }

    /** 캔버스 액자처럼 엔티티를 겨눈 채 누른 우클릭. */
    public boolean use(Player player, EquipmentSlot hand) {
        if (!hit(player)) {
            return false;
        }
        HandPaletteBoard board = games.getOrDefault(player.getUniqueId(), boards.get(player.getUniqueId()));
        if (hand == EquipmentSlot.HAND && board != null && board.click()) {
            player.startUsingItem(EquipmentSlot.HAND);
        }
        return true;
    }

    /** 지금 손 팔레트를 들고 있는가. */
    public boolean hit(Player player) {
        return palette(player.getInventory().getItemInMainHand()) && hand(player);
    }

    /** 떠 있는 손 팔레트를 바라보고 있는가. 그 뒤에 있는 것은 가려진 것으로 친다. */
    public boolean covers(Player player) {
        HandPaletteBoard board = boards.get(player.getUniqueId());
        return board != null && board.covers();
    }

    /** 세워진 판이 있으면 그 판을 쓴다. 게임이 맡은 판은 언제나 손 팔레트다. */
    private boolean hand(Player player) {
        return mode(player.getUniqueId()) == PaintPaletteMode.HAND
                && (games.containsKey(player.getUniqueId()) || !yields.test(player));
    }

    /** 직접 고른 모드는 재접속해도 남는다. */
    private void recall(Player player) {
        String kept = player.getPersistentDataContainer().get(choice, PersistentDataType.STRING);
        for (PaintPaletteMode mode : PaintPaletteMode.values()) {
            if (mode.name().equals(kept)) {
                modes.put(player.getUniqueId(), mode);
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        recall(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        release(event.getPlayer().getUniqueId());
        shut(event.getPlayer().getUniqueId());
        modes.remove(event.getPlayer().getUniqueId());
    }

    /** 탈것이 있으면 순간이동이 막힐 수 있다. */
    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        shut(event.getPlayer().getUniqueId());
    }

    private void shut(UUID playerId) {
        HandPaletteBoard board = boards.get(playerId);
        if (board != null) {
            board.close();
        }
    }

    private HandPaletteBoard board(Player player, PaintHandPalette.Extra extra) {
        UUID id = player.getUniqueId();
        return new HandPaletteBoard(plugin, player, extra,
                () -> paint.selectedColor(id).orElse(Color.BLACK).getRGB() & 0xFFFFFF,
                color -> paint.selectColor(id, new Color(color)),
                () -> brushRadii.getOrDefault(id, PaintApplication.DEFAULT_BRUSH_RADIUS),
                size -> brushRadii.put(id, size));
    }

    private void tick() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            UUID id = player.getUniqueId();
            boolean holds = palette(player.getInventory().getItemInMainHand());
            boolean hand = holds ? hand(player) : mode(id) == PaintPaletteMode.HAND;
            // 팔레트는 0번 칸에만 지급된다.
            for (int slot : player.getInventory().getHeldItemSlot() == 0 ? new int[] {0} : new int[] {0, player.getInventory().getHeldItemSlot()}) {
                ItemStack item = player.getInventory().getItem(slot);
                if (palette(item)) {
                    look(player, slot, item, hand ? held : seen);
                }
            }
            if (games.containsKey(id)) {
                continue;
            }
            if (hand && holds) {
                boards.computeIfAbsent(id, one -> board(player, new HandPaletteLook())).tick((way, most) -> {
                    RayTraceResult hit = player.getWorld().rayTraceBlocks(player.getEyeLocation(), way, most, FluidCollisionMode.NEVER, false);
                    return hit == null ? most : hit.getHitPosition().distance(player.getEyeLocation().toVector());
                });
            } else {
                shut(id);
            }
        }
    }

    /** 손 팔레트일 때는 핫바에서만 보인다. 손에 들면 판을 가린다. */
    private void look(Player player, int slot, ItemStack item, NamespacedKey model) {
        ItemMeta meta = item.getItemMeta();
        if (!model.equals(meta.getItemModel())) {
            meta.setItemModel(model);
            item.setItemMeta(meta);
            player.getInventory().setItem(slot, item);
        }
    }

    private boolean palette(ItemStack item) {
        return item != null && item.getType() == Tool.PALETTE.material() && item.hasItemMeta()
                && Tool.PALETTE.name().equals(item.getItemMeta().getPersistentDataContainer().get(toolKey, PersistentDataType.STRING));
    }
}
