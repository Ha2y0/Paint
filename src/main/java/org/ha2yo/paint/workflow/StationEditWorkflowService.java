package org.ha2yo.paint.workflow;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.ha2yo.paint.Paint;
import org.ha2yo.paint.service.InventoryVault;
import org.ha2yo.paint.model.station.ManualStation;
import org.ha2yo.paint.model.station.StationCanvasSlot;
import org.ha2yo.paint.model.station.StationPaletteSlot;
import org.ha2yo.paint.model.station.StationPanelSlot;
import org.ha2yo.paint.service.ManualStationService;
import org.ha2yo.paint.service.PlacementPreviewService;
import org.ha2yo.paint.workflow.ManualStationWorkflowService.PlacementType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntUnaryOperator;
import java.util.function.Supplier;

import static org.ha2yo.paint.renderer.PaletteMapRenderer.PALETTE_BLOCK_HEIGHT;
import static org.ha2yo.paint.renderer.PaletteMapRenderer.PALETTE_BLOCK_WIDTH;

/** /paint station <번호>: 그 번호의 네 부분만 핫바 도구로 놓고 옮기는 모드. */
final class StationEditWorkflowService implements Listener {
    private static final PlacementType[] PART_SLOTS = {
            PlacementType.CANVAS, PlacementType.CONTROL, PlacementType.GALLERY, PlacementType.PALETTE
    };
    private static final int DELETE_SLOT = 7;
    private static final int LEAVE_SLOT = 8;
    private static final int DEFAULT_CANVAS_SIZE = 5;
    private static final int FAR_BLOCKS = 32;
    // 누르고 있으면 200ms마다 클릭이 들어온다. 그보다 길어야 누르고 있는 것이 한 번으로 세어진다.
    private static final long CLICK_GAP_MILLIS = 300L;
    private static final long DELETE_CONFIRM_MILLIS = 5000L;
    private static final long STATUS_INTERVAL_MILLIS = 1000L;

    private final Paint plugin;
    private final ManualStationWorkflowService workflow;
    private final ManualStationService stations;
    private final Supplier<PlacementPreviewService> previews;
    private final IntUnaryOperator blockSizeClamp;
    private final Map<UUID, Session> sessions = new HashMap<>();

    StationEditWorkflowService(
            Paint plugin,
            ManualStationWorkflowService workflow,
            ManualStationService stations,
            Supplier<PlacementPreviewService> previews,
            IntUnaryOperator blockSizeClamp
    ) {
        this.plugin = plugin;
        this.workflow = workflow;
        this.stations = stations;
        this.previews = previews;
        this.blockSizeClamp = blockSizeClamp;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    boolean isEditing(UUID playerId) {
        return sessions.containsKey(playerId);
    }

    boolean isStationEdited(String stationId) {
        return sessions.values().stream().anyMatch(session -> session.stationId.equals(stationId));
    }

    void enter(Player player, String stationId) {
        Session current = sessions.get(player.getUniqueId());
        if (current != null && current.stationId.equals(stationId)) {
            player.sendMessage(ChatColor.YELLOW + "이미 " + stationId + "번을 편집하고 있습니다.");
            return;
        }
        if (isStationEdited(stationId)) {
            player.sendMessage(ChatColor.RED + "다른 관리자가 " + stationId + "번을 편집하고 있습니다.");
            return;
        }
        if (workflow.isUsingStation(player.getUniqueId())) {
            player.sendMessage(ChatColor.RED + "그리고 있는 수동 캔버스를 먼저 끝내 주세요.");
            return;
        }
        if (workflow.isStationInUse(player, stationId)) {
            return;
        }
        workflow.endOtherModes(player);
        workflow.endPlacement(player, false);

        Session session = new Session(stationId);
        ManualStation station = station(session);
        if (station.canvas() != null) {
            session.width = station.canvas().width();
            session.height = station.canvas().height();
        }
        if (station.control() != null) {
            session.layout = station.control().layout();
        }
        for (int slot = PART_SLOTS.length - 1; slot >= 0; slot--) {
            if (!has(station, PART_SLOTS[slot])) {
                session.slot = slot;
            }
        }
        sessions.put(player.getUniqueId(), session);
        workflow.vault().take(player, InventoryVault.Layer.STATION_EDIT);
        giveTools(player);
        player.getInventory().setHeldItemSlot(session.slot);
        refreshOutlines(player, session);
        showPreview(player, session);
        sendStatus(player, session);
        player.sendMessage(ChatColor.YELLOW + stationId + "번 station 편집: 휠로 고르고 우클릭으로 놓습니다. 9번 칸이 나가기입니다.");
    }

    boolean leave(Player player) {
        Session session = sessions.remove(player.getUniqueId());
        if (session == null) {
            return false;
        }
        workflow.clearEditPreview(player);
        removeOutlines(session);
        workflow.vault().giveBack(player, InventoryVault.Layer.STATION_EDIT);
        player.sendActionBar(Component.empty());
        return true;
    }

    /** 칸을 바꾼 것이 아니라 크기나 방향을 바꾼 것이면 true. 이때는 칸 이동을 취소해야 한다. */
    boolean onSlotChange(Player player, int previousSlot, int newSlot) {
        Session session = sessions.get(player.getUniqueId());
        int step = Math.floorMod(newSlot - previousSlot, 9) <= 4 ? -1 : 1;
        if (player.isSneaking() && adjust(session, step)) {
            showPreview(player, session);
            sendStatus(player, session);
            return true;
        }
        session.slot = newSlot;
        session.deleteUntil = 0L;
        showPreview(player, session);
        sendStatus(player, session);
        return false;
    }

    void onClick(Player player, Action action) {
        Session session = sessions.get(player.getUniqueId());
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        long now = System.currentTimeMillis();
        boolean ready = now >= session.readyAt;
        session.readyAt = now + CLICK_GAP_MILLIS;
        if (!ready || session.leaving) {
            return;
        }
        if (session.slot == LEAVE_SLOT) {
            // 같은 클릭의 나머지 이벤트가 돌려받은 아이템을 쓰지 않게 다음 틱에 나간다.
            session.leaving = true;
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (sessions.get(player.getUniqueId()) == session) {
                    leave(player);
                    player.sendMessage(ChatColor.YELLOW + session.stationId + "번 station 편집을 끝냈습니다.");
                }
            });
            return;
        }
        if (session.slot == DELETE_SLOT) {
            delete(player, session, now);
            return;
        }
        PlacementType part = part(session);
        if (part != null && workflow.placeEditPart(player)) {
            giveTools(player);
            refreshOutlines(player, session);
            showPreview(player, session);
            sendStatus(player, session);
            player.sendMessage(ChatColor.GREEN + session.stationId + "번 " + partName(part) + " 위치를 저장했습니다.");
        }
    }

    void tick() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, Session> entry : sessions.entrySet()) {
            Session session = entry.getValue();
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null || now < session.statusAt) {
                continue;
            }
            // 멀리 갔다 오면 청크와 함께 테두리가 사라진다.
            if (loadedParts(station(session)) != session.outlinedParts
                    || session.outlines.stream().anyMatch(id -> Bukkit.getEntity(id) == null)) {
                refreshOutlines(player, session);
            }
            sendStatus(player, session);
        }
    }

    /** 명령어로 지워졌을 때 편집 중인 사람의 표시를 맞춘다. */
    void onStationRemoved(String stationId) {
        sessions.forEach((playerId, session) -> {
            Player player = Bukkit.getPlayer(playerId);
            if (player != null && session.stationId.equals(stationId)) {
                giveTools(player);
                refreshOutlines(player, session);
                sendStatus(player, session);
            }
        });
    }

    void clearAll() {
        sessions.values().forEach(this::removeOutlines);
        sessions.clear();
    }

    void giveTools(Player player) {
        if (!workflow.vault().holds(player.getUniqueId(), InventoryVault.Layer.STATION_EDIT)) {
            return;
        }
        Session session = sessions.get(player.getUniqueId());
        ManualStation station = station(session);
        ItemStack[] items = new ItemStack[9];
        Material[] icons = {Material.PAINTING, Material.NAME_TAG, Material.BOOK, Material.MAGENTA_DYE};
        for (int slot = 0; slot < PART_SLOTS.length; slot++) {
            PlacementType part = PART_SLOTS[slot];
            boolean placed = has(station, part);
            int far = farBlocks(station, part);
            String name = !placed ? ChatColor.RED + partName(part) + " (없음)"
                    : far > 0 ? ChatColor.GOLD + partName(part) + " (" + far + "칸 떨어짐)"
                    : ChatColor.GREEN + partName(part);
            items[slot] = tool(icons[slot], name);
        }
        items[DELETE_SLOT] = tool(Material.RED_DYE, ChatColor.RED + session.stationId + "번 전체 삭제");
        items[LEAVE_SLOT] = tool(Material.ARROW, ChatColor.WHITE + "나가기");
        for (int slot = 0; slot < items.length; slot++) {
            player.getInventory().setItem(slot, items[slot]);
        }
        player.updateInventory();
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent event) {
        leave(event.getEntity());
    }

    private void delete(Player player, Session session, long now) {
        if (stations.station(session.stationId).isEmpty()) {
            player.sendMessage(ChatColor.YELLOW + session.stationId + "번에는 지울 것이 없습니다.");
            return;
        }
        if (now > session.deleteUntil) {
            session.deleteUntil = now + DELETE_CONFIRM_MILLIS;
            sendStatus(player, session);
            return;
        }
        session.deleteUntil = 0L;
        workflow.removeStation(player, session.stationId);
    }

    private boolean adjust(Session session, int step) {
        PlacementType part = part(session);
        if (part == PlacementType.CONTROL) {
            session.layout = session.layout == StationPanelSlot.Layout.VERTICAL
                    ? StationPanelSlot.Layout.HORIZONTAL : StationPanelSlot.Layout.VERTICAL;
            return true;
        }
        if (part != PlacementType.CANVAS) {
            return false;
        }
        int width = session.width + step;
        int height = session.height + step;
        if (blockSizeClamp.applyAsInt(width) == width && blockSizeClamp.applyAsInt(height) == height) {
            session.width = width;
            session.height = height;
        }
        return true;
    }

    private void showPreview(Player player, Session session) {
        PlacementType part = part(session);
        if (part == null) {
            workflow.clearEditPreview(player);
        } else {
            workflow.showEditPreview(player, part, session.stationId, session.width, session.height, session.layout);
        }
    }

    private void sendStatus(Player player, Session session) {
        long now = System.currentTimeMillis();
        session.statusAt = now + STATUS_INTERVAL_MILLIS;
        if (session.slot == DELETE_SLOT && now <= session.deleteUntil) {
            player.sendActionBar(Component.text("한 번 더 누르면 " + session.stationId + "번을 전부 지웁니다", NamedTextColor.RED));
            return;
        }
        ManualStation station = station(session);
        int placed = 0;
        List<String> notes = new ArrayList<>();
        for (PlacementType part : PART_SLOTS) {
            if (!has(station, part)) {
                notes.add(partName(part) + " 없음");
                continue;
            }
            placed++;
            int far = farBlocks(station, part);
            if (far > 0) {
                notes.add(partName(part) + " " + far + "칸 떨어짐");
            }
        }
        StringBuilder text = new StringBuilder(session.stationId + "번 station · " + placed + "/" + PART_SLOTS.length);
        if (!notes.isEmpty()) {
            text.append(" · ").append(String.join(", ", notes));
        }
        PlacementType part = part(session);
        if (part == PlacementType.CANVAS) {
            text.append(" · ").append(session.width).append("x").append(session.height).append(" (웅크리고 휠)");
        } else if (part == PlacementType.CONTROL) {
            text.append(session.layout == StationPanelSlot.Layout.VERTICAL ? " · 세로" : " · 가로").append(" (웅크리고 휠)");
        }
        player.sendActionBar(Component.text(text.toString(), notes.isEmpty() ? NamedTextColor.GREEN : NamedTextColor.YELLOW));
    }

    private void refreshOutlines(Player player, Session session) {
        removeOutlines(session);
        ManualStation station = station(session);
        PlacementPreviewService service = previews.get();
        session.outlinedParts = loadedParts(station);
        if (service == null) {
            return;
        }
        for (PlacementType part : PART_SLOTS) {
            Frame frame = frame(station, part);
            if (frame != null && frame.loaded()) {
                session.outlines.addAll(service.spawnFrame(player, frame.corner(), frame.right(), frame.front(),
                        frame.width(), frame.height(), partName(part)));
            }
        }
    }

    private void removeOutlines(Session session) {
        PlacementPreviewService service = previews.get();
        if (service != null) {
            service.removeDisplays(session.outlines);
        }
        session.outlines.clear();
    }

    private int loadedParts(ManualStation station) {
        int mask = 0;
        for (int slot = 0; slot < PART_SLOTS.length; slot++) {
            Frame frame = frame(station, PART_SLOTS[slot]);
            if (frame != null && frame.loaded()) {
                mask |= 1 << slot;
            }
        }
        return mask;
    }

    /** 저장된 위치에서 그 부분이 실제로 차지하는 앞면. 갤러리와 조작판은 저장된 점이 가운데다. */
    private Frame frame(ManualStation station, PlacementType part) {
        return switch (part) {
            case CANVAS -> {
                StationCanvasSlot slot = station.canvas();
                World world = slot == null ? null : Bukkit.getWorld(slot.worldId());
                BlockFace front = slot == null ? null : slot.facing().getOppositeFace();
                yield world == null ? null : new Frame(world, slot.x() + front.getModX(), slot.y(), slot.z() + front.getModZ(),
                        slot.right(), front, slot.width(), slot.height());
            }
            case PALETTE -> {
                StationPaletteSlot slot = station.palette();
                World world = slot == null ? null : Bukkit.getWorld(slot.worldId());
                BlockFace front = slot == null ? null : slot.facing().getOppositeFace();
                yield world == null ? null : new Frame(world, slot.x() + front.getModX(), slot.y(), slot.z() + front.getModZ(),
                        slot.right(), front, PALETTE_BLOCK_WIDTH, PALETTE_BLOCK_HEIGHT);
            }
            case GALLERY -> panelFrame(station.gallery(),
                    ManualStationWorkflowService.MANUAL_GALLERY_BLOCK_WIDTH, ManualStationWorkflowService.MANUAL_GALLERY_BLOCK_HEIGHT);
            case CONTROL -> station.control() != null && station.control().vertical()
                    ? panelFrame(station.control(), 1, 3) : panelFrame(station.control(), 3, 1);
        };
    }

    private Frame panelFrame(StationPanelSlot slot, int width, int height) {
        World world = slot == null ? null : Bukkit.getWorld(slot.worldId());
        if (world == null) {
            return null;
        }
        BlockFace right = workflow.rightOf(slot.facing());
        double side = (width - 1) / 2.0D;
        Location corner = new Location(world,
                slot.x() - right.getModX() * side, slot.y() - (height - 1) / 2.0D, slot.z() - right.getModZ() * side);
        return new Frame(world, corner.getBlockX(), corner.getBlockY(), corner.getBlockZ(),
                right, slot.facing().getOppositeFace(), width, height);
    }

    /** 캔버스에서 너무 멀거나 다른 월드면 칸 수, 아니면 0. */
    private int farBlocks(ManualStation station, PlacementType part) {
        Frame canvas = frame(station, PlacementType.CANVAS);
        Frame other = frame(station, part);
        if (canvas == null || other == null || !canvas.world().equals(other.world())) {
            return 0;
        }
        int distance = (int) Math.round(canvas.center().distance(other.center()));
        return distance > FAR_BLOCKS ? distance : 0;
    }

    private ManualStation station(Session session) {
        return stations.station(session.stationId)
                .orElseGet(() -> new ManualStation(session.stationId, null, null, null, null, null));
    }

    private PlacementType part(Session session) {
        return session.slot < PART_SLOTS.length ? PART_SLOTS[session.slot] : null;
    }

    private static boolean has(ManualStation station, PlacementType part) {
        return switch (part) {
            case CANVAS -> station.canvas() != null;
            case CONTROL -> station.control() != null;
            case GALLERY -> station.gallery() != null;
            case PALETTE -> station.palette() != null;
        };
    }

    private static String partName(PlacementType part) {
        return switch (part) {
            case CANVAS -> "캔버스";
            case CONTROL -> "조작판";
            case GALLERY -> "갤러리";
            case PALETTE -> "팔레트";
        };
    }

    private static ItemStack tool(Material material, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        item.setItemMeta(meta);
        return InventoryVault.mark(item);
    }

    private record Frame(World world, int x, int y, int z, BlockFace right, BlockFace front, int width, int height) {
        boolean loaded() {
            return world.isChunkLoaded(x >> 4, z >> 4);
        }

        Block corner() {
            return world.getBlockAt(x, y, z);
        }

        org.bukkit.util.Vector center() {
            double side = (width - 1) / 2.0D;
            return new org.bukkit.util.Vector(x + right.getModX() * side, y + (height - 1) / 2.0D, z + right.getModZ() * side);
        }
    }

    private static final class Session {
        private final String stationId;
        private final List<UUID> outlines = new ArrayList<>();
        private int outlinedParts;
        private int slot;
        private int width = DEFAULT_CANVAS_SIZE;
        private int height = DEFAULT_CANVAS_SIZE;
        private StationPanelSlot.Layout layout = StationPanelSlot.Layout.HORIZONTAL;
        private boolean leaving;
        private long readyAt = System.currentTimeMillis() + CLICK_GAP_MILLIS;
        private long deleteUntil;
        private long statusAt;

        private Session(String stationId) {
            this.stationId = stationId;
        }
    }
}
