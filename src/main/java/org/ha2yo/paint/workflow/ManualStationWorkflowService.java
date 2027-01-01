package org.ha2yo.paint.workflow;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.ha2yo.paint.Paint;
import org.ha2yo.paint.api.PaintPaletteMode;
import org.ha2yo.paint.service.InventoryVault;
import org.ha2yo.paint.mode.PlayerModeStore;
import org.ha2yo.paint.model.BlockKey;
import org.ha2yo.paint.model.PaintArtwork;
import org.ha2yo.paint.model.PixelCanvas;
import org.ha2yo.paint.model.PlayerCanvas;
import org.ha2yo.paint.model.session.ArtworkPlacementCandidate;
import org.ha2yo.paint.model.station.ManualStation;
import org.ha2yo.paint.model.station.StationCanvasSlot;
import org.ha2yo.paint.model.station.StationPaletteSlot;
import org.ha2yo.paint.model.station.StationPanelSlot;
import org.ha2yo.paint.service.CanvasLifecycleService;
import org.ha2yo.paint.service.CanvasMapRenderService;
import org.ha2yo.paint.service.ManualStationService;
import org.ha2yo.paint.service.ManualStationDraftStorageService;
import org.ha2yo.paint.service.PaintMenuService;
import org.ha2yo.paint.service.PaintPanelModeService;
import org.ha2yo.paint.service.PaintPanelService;
import org.ha2yo.paint.service.PaintWindowPlacementService;
import org.ha2yo.paint.service.PlacementPreviewService;

import java.awt.Color;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntUnaryOperator;
import java.util.function.Predicate;
import java.util.function.Supplier;

import static org.ha2yo.paint.renderer.PaletteMapRenderer.PALETTE_BLOCK_HEIGHT;
import static org.ha2yo.paint.renderer.PaletteMapRenderer.PALETTE_BLOCK_WIDTH;

public final class ManualStationWorkflowService {
    private static final double MANUAL_GALLERY_CENTER_OFFSET = 2.5D;
    static final int MANUAL_GALLERY_BLOCK_WIDTH = 6;
    static final int MANUAL_GALLERY_BLOCK_HEIGHT = 6;
    private static final long PLACEMENT_ARM_DELAY_MILLIS = 200L;
    private static final double PREVIEW_SURFACE_OFFSET = -0.48D;
    // 편집 중에는 이미 놓인 캔버스 액자 앞에 그려야 미리보기가 가려지지 않는다.
    private static final double EDIT_PREVIEW_SURFACE_OFFSET = -0.40D;

    private final Paint plugin;
    private final PlayerModeStore<ManualStationPlacementSession> placementSessions = new PlayerModeStore<>();
    private final ManualStationService stations;
    private final NamespacedKey previewActionKey;
    private final int toolSlot;
    private final String previewAction;
    private final CanvasLifecycleService canvasLifecycle;
    private final CanvasWorkflowService canvasWorkflow;
    private final CanvasMapRenderService canvasMapRenderer;
    private final PaintWindowPlacementService paintWindows;
    private final PaintPanelService paintPanels;
    private final PaintPanelModeService paintPanelModes;
    private final ArtworkGalleryWorkflowService artworkGalleryWorkflow;
    private final ArtworkSaveWorkflowService artworkSaveWorkflow;
    private final ManualStationDraftStorageService draftStorage;
    private final PaletteWorkflowService paletteWorkflow;
    private final Supplier<PlacementPreviewService> placementPreviews;
    private final Consumer<PlayerCanvas> canvasMapSender;
    private final Consumer<PlayerCanvas> layerDisplayUpdater;
    private final Function<UUID, UUID> editingArtworkResolver;
    private final BiConsumer<UUID, UUID> editingArtworkSetter;
    private final Predicate<Player> freeModeChecker;
    private final Consumer<Player> toolGiver;
    private final int pixelsPerBlock;
    private final int mapSize;
    private final int drawScale;
    private final Color backgroundColor;
    private final IntUnaryOperator blockSizeClamp;
    private final Set<UUID> pendingControlRemoveConfirms = new HashSet<>();
    private final Map<BlockKey, BlockData> replacedBlocks = new HashMap<>();
    private final StationEditWorkflowService edits;

    public ManualStationWorkflowService(
            Paint plugin,
            ManualStationService stations,
            NamespacedKey previewActionKey,
            int toolSlot,
            String previewAction,
            CanvasLifecycleService canvasLifecycle,
            CanvasWorkflowService canvasWorkflow,
            CanvasMapRenderService canvasMapRenderer,
            PaintWindowPlacementService paintWindows,
            PaintPanelService paintPanels,
            PaintPanelModeService paintPanelModes,
            ArtworkGalleryWorkflowService artworkGalleryWorkflow,
            ArtworkSaveWorkflowService artworkSaveWorkflow,
            ManualStationDraftStorageService draftStorage,
            PaletteWorkflowService paletteWorkflow,
            Supplier<PlacementPreviewService> placementPreviews,
            Consumer<PlayerCanvas> canvasMapSender,
            Consumer<PlayerCanvas> layerDisplayUpdater,
            Function<UUID, UUID> editingArtworkResolver,
            BiConsumer<UUID, UUID> editingArtworkSetter,
            Predicate<Player> freeModeChecker,
            Consumer<Player> toolGiver,
            int pixelsPerBlock,
            int mapSize,
            int drawScale,
            Color backgroundColor,
            IntUnaryOperator blockSizeClamp
    ) {
        this.plugin = plugin;
        this.stations = stations;
        this.previewActionKey = previewActionKey;
        this.toolSlot = toolSlot;
        this.previewAction = previewAction;
        this.canvasLifecycle = canvasLifecycle;
        this.canvasWorkflow = canvasWorkflow;
        this.canvasMapRenderer = canvasMapRenderer;
        this.paintWindows = paintWindows;
        this.paintPanels = paintPanels;
        this.paintPanelModes = paintPanelModes;
        this.artworkGalleryWorkflow = artworkGalleryWorkflow;
        this.artworkSaveWorkflow = artworkSaveWorkflow;
        this.draftStorage = draftStorage;
        this.paletteWorkflow = paletteWorkflow;
        this.placementPreviews = placementPreviews;
        this.canvasMapSender = canvasMapSender;
        this.layerDisplayUpdater = layerDisplayUpdater;
        this.editingArtworkResolver = editingArtworkResolver;
        this.editingArtworkSetter = editingArtworkSetter;
        this.freeModeChecker = freeModeChecker;
        this.toolGiver = toolGiver;
        this.pixelsPerBlock = pixelsPerBlock;
        this.mapSize = mapSize;
        this.drawScale = drawScale;
        this.backgroundColor = backgroundColor;
        this.blockSizeClamp = blockSizeClamp;
        this.edits = new StationEditWorkflowService(plugin, this, stations, placementPreviews, blockSizeClamp);
    }

    public void editStation(Player player, String stationId) {
        edits.enter(player, stationId);
    }

    public boolean isEditingStation(UUID playerId) {
        return edits.isEditing(playerId);
    }

    public boolean hasStation(String stationId) {
        return stations.station(stationId).isPresent();
    }

    public List<String> stationIds() {
        return stations.stations().stream().map(ManualStation::id).toList();
    }

    public boolean handleEditSlotChange(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        if (!edits.isEditing(player.getUniqueId())) {
            return false;
        }
        if (edits.onSlotChange(player, event.getPreviousSlot(), event.getNewSlot())) {
            event.setCancelled(true);
        }
        return true;
    }

    public void loadAndSpawn() {
        stations.load();
        spawnBlankCanvases();
    }

    public boolean isFreeMode(Player player) {
        return freeModeChecker.test(player);
    }

    public boolean isUsingStation(UUID playerId) {
        return stations.occupiedBy(playerId).isPresent();
    }

    public boolean handleCanvasFrameClick(Player player, UUID frameId) {
        if (isFreeMode(player)) {
            return false;
        }
        PlayerCanvas clicked = canvasLifecycle.canvasByFrame(frameId);
        if (clicked == null) {
            return false;
        }
        for (ManualStation station : stations.stations()) {
            if (stations.blankOwnerId(station.id()).equals(clicked.ownerId())) {
                startStation(player, station);
                return true;
            }
        }
        return false;
    }

    public boolean handleControlAction(Player player, PaintMenuService.MenuAction action) {
        if (isFreeMode(player)) {
            return false;
        }
        Optional<ManualStation> station = stations.occupiedBy(player.getUniqueId());
        if (station.isEmpty()) {
            return false;
        }
        if (action == PaintMenuService.MenuAction.SAVE) {
            pendingControlRemoveConfirms.remove(player.getUniqueId());
            artworkSaveWorkflow.beginNameInput(player);
            return true;
        }
        if (action == PaintMenuService.MenuAction.DRAFT_SAVE) {
            pendingControlRemoveConfirms.remove(player.getUniqueId());
            saveDraftAndEnd(player, station.get());
            return true;
        }
        if (action == PaintMenuService.MenuAction.REMOVE || action == PaintMenuService.MenuAction.CANCEL) {
            if (!pendingControlRemoveConfirms.remove(player.getUniqueId())) {
                pendingControlRemoveConfirms.add(player.getUniqueId());
                showStationControlPanel(player, station.get(), true);
                player.sendMessage(ChatColor.YELLOW + "캔버스를 삭제하려면 한 번 더 눌러 주세요.");
                return true;
            }
            if (!deleteDraft(player, station.get())) {
                return true;
            }
            endStation(player, station.get(), true, true);
            player.sendMessage(ChatColor.YELLOW + "수동 캔버스 작업을 종료했습니다.");
            return true;
        }
        return false;
    }

    public void onCanvasSaved(Player player) {
        if (isFreeMode(player)) {
            return;
        }
        stations.occupiedBy(player.getUniqueId()).ifPresent(station -> {
            deleteDraftAfterArtworkSave(player, station);
            endStation(player, station, false, true);
        });
    }

    public void clearControlRemoveConfirm(Player player) {
        if (!pendingControlRemoveConfirms.remove(player.getUniqueId())) {
            return;
        }
        stations.occupiedBy(player.getUniqueId()).ifPresent(station -> showStationControlPanel(player, station, false));
    }

    public void onQuit(Player player) {
        endPlacement(player, false);
        if (isFreeMode(player)) {
            return;
        }
        stations.occupiedBy(player.getUniqueId()).ifPresent(station -> {
            saveOrClearDraftOnQuit(player, station);
            endStation(player, station, true, true);
        });
    }

    public void spawnBlankCanvases() {
        for (ManualStation station : stations.stations()) {
            if (station.canvas() != null && !station.occupied()) {
                spawnBlankCanvas(station);
            }
        }
    }

    public void setCanvasSlot(Player player, String stationId, int width, int height) {
        if (isStationInUse(player, stationId)) {
            return;
        }
        startPlacement(
                player,
                new ManualStationPlacementSession(
                        PlacementType.CANVAS,
                        stationId,
                        blockSizeClamp.applyAsInt(width),
                        blockSizeClamp.applyAsInt(height),
                        StationPanelSlot.Layout.HORIZONTAL,
                        List.of(),
                        null,
                        null,
                        System.currentTimeMillis()
                ),
                "수동 캔버스를 설치할 공간을 바라보고 우클릭을 눌러 저장하세요. (좌클릭: 취소)"
        );
    }

    public void setGallerySlot(Player player, String stationId) {
        if (isStationInUse(player, stationId)) {
            return;
        }
        startPlacement(
                player,
                new ManualStationPlacementSession(
                        PlacementType.GALLERY,
                        stationId,
                        MANUAL_GALLERY_BLOCK_WIDTH,
                        MANUAL_GALLERY_BLOCK_HEIGHT,
                        StationPanelSlot.Layout.HORIZONTAL,
                        List.of(),
                        null,
                        null,
                        System.currentTimeMillis()
                ),
                "수동 갤러리 위치를 바라보고 우클릭을 눌러 저장하세요. (좌클릭: 취소)"
        );
    }

    public void setControlSlot(Player player, String stationId, StationPanelSlot.Layout layout) {
        if (isStationInUse(player, stationId)) {
            return;
        }
        StationPanelSlot.Layout normalizedLayout = layout == null ? StationPanelSlot.Layout.HORIZONTAL : layout;
        startPlacement(
                player,
                new ManualStationPlacementSession(
                        PlacementType.CONTROL,
                        stationId,
                        normalizedLayout == StationPanelSlot.Layout.VERTICAL ? 1 : 3,
                        normalizedLayout == StationPanelSlot.Layout.VERTICAL ? 3 : 1,
                        normalizedLayout,
                        List.of(),
                        null,
                        null,
                        System.currentTimeMillis()
                ),
                "수동 조작판을 붙일 벽을 바라보고 우클릭을 눌러 저장하세요. (좌클릭: 취소)"
        );
    }

    public void setPaletteSlot(Player player, String stationId) {
        if (isStationInUse(player, stationId)) {
            return;
        }
        startPlacement(
                player,
                new ManualStationPlacementSession(
                        PlacementType.PALETTE,
                        stationId,
                        PALETTE_BLOCK_WIDTH,
                        PALETTE_BLOCK_HEIGHT,
                        StationPanelSlot.Layout.HORIZONTAL,
                        List.of(),
                        null,
                        null,
                        System.currentTimeMillis()
                ),
                "수동 팔레트를 설치할 공간을 바라보고 우클릭을 눌러 저장하세요. (좌클릭: 취소)"
        );
    }

    public boolean isPlacementActive(UUID playerId) {
        return placementSessions.contains(playerId) || edits.isEditing(playerId);
    }

    public boolean handlePlacementInteract(Player player, Action action) {
        if (edits.isEditing(player.getUniqueId())) {
            edits.onClick(player, action);
            return true;
        }
        ManualStationPlacementSession session = placementSessions.get(player.getUniqueId());
        if (session == null) {
            return false;
        }
        if (!session.isArmed(System.currentTimeMillis())) {
            return true;
        }
        if (action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK) {
            endPlacement(player, true);
            return true;
        }
        if (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK) {
            confirmPlacement(player);
            return true;
        }
        return false;
    }

    public boolean handlePlacementSwing(Player player) {
        if (edits.isEditing(player.getUniqueId())) {
            return true;
        }
        ManualStationPlacementSession session = placementSessions.get(player.getUniqueId());
        if (session == null) {
            return false;
        }
        if (!session.isArmed(System.currentTimeMillis())) {
            return true;
        }
        endPlacement(player, true);
        return true;
    }

    public void updatePlacementPreviews() {
        edits.tick();
        if (placementSessions.isEmpty()) {
            return;
        }
        for (UUID playerId : placementSessions.playerIds()) {
            Player player = plugin.getServer().getPlayer(playerId);
            if (player == null || !player.isOnline()) {
                removePlacementSession(playerId);
                continue;
            }
            updatePlacementPreview(player);
        }
    }

    public void clearPlacementPreviews() {
        for (ManualStationPlacementSession session : placementSessions.sessions()) {
            removePlacementDisplays(session);
        }
        edits.clearAll();
        placementSessions.clearSessions();
    }

    public void endPlacement(Player player, boolean sendCancelMessage) {
        if (edits.isEditing(player.getUniqueId())) {
            // 좌클릭 취소는 편집 모드에서 쓰지 않는다. 나가는 것은 9번 칸으로만 한다.
            if (!sendCancelMessage) {
                edits.leave(player);
            }
            return;
        }
        if (finishPlacement(player) && sendCancelMessage) {
            player.sendMessage(ChatColor.YELLOW + "수동 자리 위치 저장을 취소했습니다.");
        }
    }

    private void startPlacement(Player player, ManualStationPlacementSession session, String message) {
        endOtherModes(player);
        endPlacement(player, false);
        placementSessions.put(player.getUniqueId(), session);
        givePlacementTool(player);
        updatePlacementPreview(player);
        player.sendMessage(ChatColor.YELLOW + message);
    }

    public void ensurePlacementTool(Player player) {
        if (edits.isEditing(player.getUniqueId())) {
            edits.giveTools(player);
            return;
        }
        if (!vault().holds(player.getUniqueId(), InventoryVault.Layer.STATION_PLACEMENT)) {
            return;
        }
        player.getInventory().setItem(toolSlot, placementTool());
        player.getInventory().setHeldItemSlot(toolSlot);
        player.updateInventory();
    }

    private boolean confirmPlacement(Player player) {
        UUID playerId = player.getUniqueId();
        ManualStationPlacementSession session = placementSessions.get(playerId);
        if (session == null) {
            return false;
        }

        updatePlacementPreview(player);
        session = placementSessions.get(playerId);
        ArtworkPlacementCandidate candidate = session == null ? null : session.lastCandidate();
        if (session == null || candidate == null || !candidate.valid()) {
            player.sendMessage(ChatColor.RED + "이 위치에는 수동 자리 요소를 설치할 수 없습니다.");
            return true;
        }

        try {
            ManualStation station = savePart(session, candidate);
            if (session.type() == PlacementType.CANVAS) {
                player.sendMessage(ChatColor.GREEN + "수동 캔버스 위치를 저장했습니다. " + ChatColor.WHITE + station.id());
            } else if (session.type() == PlacementType.GALLERY) {
                player.sendMessage(ChatColor.GREEN + "수동 갤러리 위치를 저장했습니다. " + ChatColor.WHITE + station.id());
            } else if (session.type() == PlacementType.CONTROL) {
                player.sendMessage(ChatColor.GREEN + "수동 조작판 위치를 저장했습니다. " + ChatColor.WHITE + station.id());
            } else {
                player.sendMessage(ChatColor.GREEN + "수동 팔레트 위치를 저장했습니다. " + ChatColor.WHITE + station.id());
            }
            finishPlacement(player);
        } catch (IOException e) {
            player.sendMessage(ChatColor.RED + "수동 자리 위치 저장에 실패했습니다.");
        }
        return true;
    }

    private ManualStation savePart(ManualStationPlacementSession session, ArtworkPlacementCandidate candidate) throws IOException {
        return switch (session.type()) {
            case CANVAS -> {
                ManualStation station = stations.putCanvas(session.stationId(), StationCanvasSlot.from(
                        candidate.origin().getLocation(),
                        candidate.facing(),
                        candidate.right(),
                        session.width(),
                        session.height()
                ));
                removeBlankCanvas(station.id());
                rememberReplacedBlocks(station.canvas());
                spawnBlankCanvas(station);
                yield station;
            }
            case GALLERY -> stations.putGallery(session.stationId(), session.panelSlot());
            case CONTROL -> stations.putControl(session.stationId(), session.panelSlot());
            case PALETTE -> stations.putPalette(session.stationId(), new StationPaletteSlot(
                    candidate.world().getUID(),
                    candidate.origin().getX(),
                    candidate.origin().getY(),
                    candidate.origin().getZ(),
                    candidate.facing(),
                    candidate.right(),
                    candidate.snappedToSurface()
            ));
        };
    }

    /** 빈 캔버스를 걷고, 이번에 켜진 동안 캔버스로 바뀐 블록은 원래 블록으로 되돌린다. */
    private void removeBlankCanvas(String stationId) {
        PlayerCanvas removed = takeBlankCanvas(stationId, true);
        if (removed == null) {
            return;
        }
        for (BlockKey key : removed.blocks()) {
            BlockData original = replacedBlocks.remove(key);
            World world = original == null ? null : plugin.getServer().getWorld(key.worldId());
            if (world == null) {
                continue;
            }
            Block block = world.getBlockAt(key.x(), key.y(), key.z());
            if (block.getType().isAir() || block.getType() == Material.BLACK_CONCRETE) {
                block.setBlockData(original, false);
            }
        }
    }

    /** 지도까지 반납해야 다음에 다른 크기로 세울 때 그 크기만큼 새로 빌린다. */
    private PlayerCanvas takeBlankCanvas(String stationId, boolean clearBlocks) {
        UUID blankOwnerId = stations.blankOwnerId(stationId);
        PlayerCanvas removed = canvasLifecycle.remove(blankOwnerId, clearBlocks);
        canvasMapRenderer.releaseCanvas(blankOwnerId);
        return removed;
    }

    private void rememberReplacedBlocks(StationCanvasSlot slot) {
        Location origin = stations.canvasLocation(slot);
        if (origin == null) {
            return;
        }
        for (int y = 0; y < slot.height(); y++) {
            for (int x = 0; x < slot.width(); x++) {
                Block block = origin.getBlock().getRelative(slot.right(), x).getRelative(BlockFace.UP, y);
                replacedBlocks.put(BlockKey.from(block), block.getBlockData());
            }
        }
    }

    void showEditPreview(
            Player player,
            PlacementType type,
            String stationId,
            int canvasWidth,
            int canvasHeight,
            StationPanelSlot.Layout layout
    ) {
        clearEditPreview(player);
        boolean vertical = layout == StationPanelSlot.Layout.VERTICAL;
        int width = switch (type) {
            case CANVAS -> canvasWidth;
            case GALLERY -> MANUAL_GALLERY_BLOCK_WIDTH;
            case CONTROL -> vertical ? 1 : 3;
            case PALETTE -> PALETTE_BLOCK_WIDTH;
        };
        int height = switch (type) {
            case CANVAS -> canvasHeight;
            case GALLERY -> MANUAL_GALLERY_BLOCK_HEIGHT;
            case CONTROL -> vertical ? 3 : 1;
            case PALETTE -> PALETTE_BLOCK_HEIGHT;
        };
        placementSessions.put(player.getUniqueId(), new ManualStationPlacementSession(
                type, stationId, width, height, layout, List.of(), null, null, System.currentTimeMillis()));
        updatePlacementPreview(player);
    }

    void clearEditPreview(Player player) {
        removePlacementDisplays(placementSessions.remove(player.getUniqueId()));
    }

    boolean placeEditPart(Player player) {
        updatePlacementPreview(player);
        ManualStationPlacementSession session = placementSessions.get(player.getUniqueId());
        ArtworkPlacementCandidate candidate = session == null ? null : session.lastCandidate();
        if (candidate == null || !candidate.valid()) {
            player.sendMessage(ChatColor.RED + "여기에는 놓을 수 없습니다.");
            return false;
        }
        try {
            savePart(session, candidate);
            return true;
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save manual station " + session.stationId() + ": " + e.getMessage());
            player.sendMessage(ChatColor.RED + "수동 자리 위치 저장에 실패했습니다.");
            return false;
        }
    }

    BlockFace rightOf(BlockFace facing) {
        return paintWindows.rightOf(facing);
    }

    private void givePlacementTool(Player player) {
        vault().take(player, InventoryVault.Layer.STATION_PLACEMENT);
        ensurePlacementTool(player);
    }

    InventoryVault vault() {
        return plugin.application().runtime().panel().inventoryVault;
    }

    /** 놓기나 전시 제거를 하던 중이면 끝낸다. */
    void endOtherModes(Player player) {
        plugin.application().runtime().panel().inventoryToolWorkflow.endPlacementModes(player);
    }

    private boolean finishPlacement(Player player) {
        UUID playerId = player.getUniqueId();
        ManualStationPlacementSession session = placementSessions.remove(playerId);
        removePlacementDisplays(session);
        vault().giveBack(player, InventoryVault.Layer.STATION_PLACEMENT);
        return session != null;
    }

    private ItemStack placementTool() {
        ItemStack item = new ItemStack(Material.BREEZE_ROD);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.AQUA + "수동 자리 설치/취소");
        meta.getPersistentDataContainer().set(previewActionKey, PersistentDataType.STRING, previewAction);
        item.setItemMeta(meta);
        return item;
    }

    private void updatePlacementPreview(Player player) {
        UUID playerId = player.getUniqueId();
        ManualStationPlacementSession session = placementSessions.get(playerId);
        if (session == null) {
            return;
        }

        CandidateWithPanel candidate = placementCandidate(player, session);
        ArtworkPlacementCandidate placement = candidate == null ? null : candidate.candidate();
        StationPanelSlot panelSlot = candidate == null ? null : candidate.panelSlot();
        if ((placement == null && session.lastCandidate() == null)
                || (placement != null && placement.equals(session.lastCandidate()))) {
            return;
        }

        removePlacementDisplays(session);
        PlacementPreviewService previews = placementPreviews.get();
        List<UUID> displayIds = placement == null || previews == null
                ? List.of()
                : previews.spawnDisplays(playerId, placement, session.width(), session.height(),
                        edits.isEditing(playerId) ? EDIT_PREVIEW_SURFACE_OFFSET : PREVIEW_SURFACE_OFFSET);
        placementSessions.put(playerId, session.withPreview(displayIds, placement, panelSlot));
    }

    private CandidateWithPanel placementCandidate(Player player, ManualStationPlacementSession session) {
        return switch (session.type()) {
            case CANVAS -> canvasPlacementCandidate(player, session);
            case GALLERY -> galleryPlacementCandidate(player);
            case CONTROL -> controlPlacementCandidate(player, session.layout());
            case PALETTE -> palettePlacementCandidate(player);
        };
    }

    private CandidateWithPanel canvasPlacementCandidate(Player player, ManualStationPlacementSession session) {
        PlacementPreviewService previews = placementPreviews.get();
        if (previews == null) {
            return null;
        }
        ArtworkPlacementCandidate candidate = previews.canvasCandidate(
                player, session.width(), session.height(), 10, ownBlankBlocks(session.stationId())::contains);
        return new CandidateWithPanel(candidate, null);
    }

    private Set<BlockKey> ownBlankBlocks(String stationId) {
        PlayerCanvas blank = canvasLifecycle.canvas(stations.blankOwnerId(stationId));
        return blank == null ? Set.of() : new HashSet<>(blank.blocks());
    }

    private CandidateWithPanel galleryPlacementCandidate(Player player) {
        Block target = player.getTargetBlockExact(10);
        if (target == null) {
            return null;
        }
        BlockFace facing = paintWindows.cardinalFace(player);
        BlockFace front = facing.getOppositeFace();
        BlockFace right = paintWindows.rightOf(facing);
        Vector lowerLeft = target.getRelative(front).getLocation().toVector()
                .add(new Vector(0.5D, 0.5D, 0.5D));
        Vector center = lowerLeft
                .add(new Vector(right.getModX(), right.getModY(), right.getModZ()).multiply(MANUAL_GALLERY_CENTER_OFFSET))
                .add(new Vector(0.0D, MANUAL_GALLERY_CENTER_OFFSET, 0.0D));
        Location anchor = new Location(player.getWorld(), center.getX(), center.getY(), center.getZ());
        anchor.setYaw(player.getLocation().getYaw());
        anchor.setPitch(0.0F);
        ArtworkPlacementCandidate candidate = new ArtworkPlacementCandidate(
                player.getWorld(),
                target,
                facing,
                right,
                BlockFace.UP,
                true,
                true
        );
        return new CandidateWithPanel(candidate, StationPanelSlot.from(anchor, facing));
    }

    private CandidateWithPanel palettePlacementCandidate(Player player) {
        if (paletteWorkflow == null) {
            return null;
        }
        return new CandidateWithPanel(paletteWorkflow.placementCandidate(player), null);
    }

    private CandidateWithPanel controlPlacementCandidate(Player player, StationPanelSlot.Layout layout) {
        RayTraceResult hit = player.rayTraceBlocks(10.0D);
        if (hit == null || hit.getHitBlock() == null || hit.getHitBlockFace() == null) {
            return null;
        }
        BlockFace front = hit.getHitBlockFace();
        BlockFace facing = front.getOppositeFace();
        if (facing.getModY() != 0) {
            return null;
        }
        Vector center = hit.getHitBlock().getRelative(front).getLocation().toVector()
                .add(new Vector(0.5D, 0.5D, 0.5D));
        Location anchor = new Location(player.getWorld(), center.getX(), center.getY(), center.getZ());
        anchor.setYaw(player.getLocation().getYaw());
        anchor.setPitch(0.0F);
        // 조작판은 저장된 점을 가운데로 세 칸이 선다. 미리보기도 같은 자리에서 시작한다.
        BlockFace right = paintWindows.rightOf(facing);
        Block previewOrigin = layout == StationPanelSlot.Layout.VERTICAL
                ? hit.getHitBlock().getRelative(BlockFace.DOWN)
                : hit.getHitBlock().getRelative(right.getOppositeFace());
        ArtworkPlacementCandidate candidate = new ArtworkPlacementCandidate(
                player.getWorld(),
                previewOrigin,
                facing,
                right,
                BlockFace.UP,
                true,
                true
        );
        return new CandidateWithPanel(candidate, StationPanelSlot.from(anchor, facing, layout));
    }

    private boolean removePlacementSession(UUID playerId) {
        ManualStationPlacementSession session = placementSessions.remove(playerId);
        removePlacementDisplays(session);
        return session != null;
    }

    private void removePlacementDisplays(ManualStationPlacementSession session) {
        if (session == null) {
            return;
        }
        PlacementPreviewService previews = placementPreviews.get();
        if (previews != null) {
            previews.removeDisplays(session.displayIds());
        }
    }

    boolean isStationInUse(Player player, String stationId) {
        Optional<ManualStation> station = stations.station(stationId);
        if (station.isEmpty() || !station.get().occupied()) {
            return false;
        }
        player.sendMessage(ChatColor.RED + "사용 중인 수동 캔버스의 위치는 변경할 수 없습니다.");
        return true;
    }

    public void listStations(Player player) {
        if (stations.stations().isEmpty()) {
            player.sendMessage(ChatColor.YELLOW + "등록된 수동 자리가 없습니다.");
            return;
        }
        for (ManualStation station : stations.stations()) {
            player.sendMessage(ChatColor.GRAY + station.id()
                    + " canvas=" + yesNo(station.canvas() != null)
                    + " gallery=" + yesNo(station.gallery() != null)
                    + " control=" + yesNo(station.control() != null)
                    + " palette=" + yesNo(station.palette() != null)
                    + " occupied=" + yesNo(station.occupied()));
        }
    }

    public void removeStation(Player player, String stationId) {
        stations.station(stationId).ifPresent(station -> {
            if (station.canvas() != null) {
                removeBlankCanvas(station.id());
            }
        });
        try {
            if (stations.remove(stationId)) {
                edits.onStationRemoved(stationId);
                player.sendMessage(ChatColor.YELLOW + "수동 자리를 삭제했습니다. " + stationId);
            } else {
                player.sendMessage(ChatColor.RED + "해당 수동 자리가 없습니다. " + stationId);
            }
        } catch (IOException e) {
            player.sendMessage(ChatColor.RED + "수동 자리 삭제에 실패했습니다.");
        }
    }

    /** 손 팔레트를 쓰는 사람에게는 자리의 판을 세우지 않는다. */
    private boolean usesBoard(Player player) {
        return plugin.paintService().paletteMode(player.getUniqueId()) == PaintPaletteMode.BOARD;
    }

    /** 자리에 앉은 채로 팔레트 모드를 바꿨을 때 지정된 판을 세우거나 치운다. */
    public void onPaletteModeChanged(Player player) {
        ManualStation station = stations.occupiedBy(player.getUniqueId()).orElse(null);
        if (station == null || paletteWorkflow == null) {
            return;
        }
        paletteWorkflow.removeBoard(player.getUniqueId());
        ArtworkPlacementCandidate candidate = stationPaletteCandidate(station.palette());
        if (usesBoard(player) && (candidate == null || !paletteWorkflow.openBoardAt(player, candidate))) {
            player.sendMessage(ChatColor.RED + "지정된 위치에 수동 팔레트를 열 수 없습니다.");
        }
    }

    private void startStation(Player player, ManualStation station) {
        if (!station.ready()) {
            player.sendMessage(ChatColor.RED + "이 자리는 캔버스, 갤러리, 조작판, 팔레트 위치가 모두 필요합니다.");
            return;
        }
        if (edits.isStationEdited(station.id())) {
            player.sendMessage(ChatColor.RED + "관리자가 위치를 편집하고 있는 캔버스입니다.");
            return;
        }
        if (station.occupied()) {
            player.sendMessage(ChatColor.RED + "이미 다른 유저가 사용 중인 캔버스입니다.");
            return;
        }
        if (canvasWorkflow.hasCanvas(player.getUniqueId())) {
            player.sendMessage(ChatColor.RED + "이미 캔버스가 있습니다. 먼저 기존 캔버스를 제거해 주세요.");
            return;
        }

        Location origin = stations.canvasLocation(station.canvas());
        if (origin == null) {
            player.sendMessage(ChatColor.RED + "캔버스 월드를 찾을 수 없습니다.");
            return;
        }
        ArtworkPlacementCandidate paletteCandidate = stationPaletteCandidate(station.palette());
        if (paletteCandidate == null) {
            player.sendMessage(ChatColor.RED + "팔레트 월드를 찾을 수 없습니다.");
            return;
        }
        takeBlankCanvas(station.id(), false);
        canvasWorkflow.create(
                player.getUniqueId(),
                origin,
                station.canvas().facing(),
                station.canvas().right(),
                station.canvas().width(),
                station.canvas().height()
        );
        boolean draftRestored;
        try {
            draftRestored = restoreDraft(player, station);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not load manual station draft for " + player.getName()
                    + " at " + station.id() + ": " + e.getMessage());
            canvasWorkflow.remove(player.getUniqueId());
            spawnBlankCanvas(station);
            player.sendMessage(ChatColor.RED + "임시저장 그림을 불러오지 못했습니다. 캔버스 크기와 콘솔 로그를 확인해 주세요.");
            return;
        }
        if (usesBoard(player) && (paletteWorkflow == null || !paletteWorkflow.openBoardAt(player, paletteCandidate))) {
            canvasWorkflow.remove(player.getUniqueId());
            spawnBlankCanvas(station);
            player.sendMessage(ChatColor.RED + "지정된 위치에 수동 팔레트를 열 수 없습니다.");
            return;
        }
        stations.occupy(station.id(), player.getUniqueId());
        pendingControlRemoveConfirms.remove(player.getUniqueId());
        if (paintPanelModes != null) {
            paintPanelModes.applyInteractionRangeOnly(player);
        }
        toolGiver.accept(player);
        showStationUi(player, station);
        player.sendMessage(ChatColor.GREEN + "수동 캔버스를 사용합니다.");
        if (draftRestored) {
            player.sendMessage(ChatColor.GREEN + "임시저장된 그림을 불러왔습니다.");
        }
    }

    private boolean restoreDraft(Player player, ManualStation station) throws IOException {
        PlayerCanvas canvas = canvasLifecycle.canvas(player.getUniqueId());
        if (canvas == null) {
            throw new IOException("Created manual canvas is missing");
        }
        Optional<ManualStationDraftStorageService.Draft> stored = draftStorage.load(
                station.id(),
                player.getUniqueId(),
                canvas.pixelCanvas().width(),
                canvas.pixelCanvas().height()
        );
        if (stored.isEmpty()) {
            return false;
        }

        ManualStationDraftStorageService.Draft draft = stored.get();
        canvas.pixelCanvas().restore(draft.snapshot());
        canvas.undoSnapshots().clear();
        canvas.redoSnapshots().clear();
        canvas.resetSentTileVersions();
        if (draft.editingArtworkId() != null) {
            editingArtworkSetter.accept(player.getUniqueId(), draft.editingArtworkId());
        }
        canvasMapSender.accept(canvas);
        layerDisplayUpdater.accept(canvas);
        return true;
    }

    private void saveDraftAndEnd(Player player, ManualStation station) {
        PlayerCanvas canvas = canvasLifecycle.canvas(player.getUniqueId());
        if (canvas == null) {
            player.sendMessage(ChatColor.RED + "임시저장할 캔버스를 찾을 수 없습니다.");
            return;
        }
        if (!canvas.pixelCanvas().hasPaintedPixels()) {
            player.sendMessage(ChatColor.RED + "빈 캔버스는 임시저장할 수 없습니다.");
            return;
        }

        try {
            draftStorage.save(
                    station.id(),
                    player.getUniqueId(),
                    canvas.pixelCanvas().width(),
                    canvas.pixelCanvas().height(),
                    canvas.pixelCanvas().layerSnapshot(),
                    editingArtworkResolver.apply(player.getUniqueId())
            );
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save manual station draft for " + player.getName()
                    + " at " + station.id() + ": " + e.getMessage());
            player.sendMessage(ChatColor.RED + "그림 임시저장에 실패했습니다. 작업은 그대로 유지됩니다.");
            return;
        }

        endStation(player, station, true, true);
        player.sendMessage(ChatColor.GREEN + "그림을 임시저장하고 작업을 종료했습니다.");
    }

    private void saveOrClearDraftOnQuit(Player player, ManualStation station) {
        PlayerCanvas canvas = canvasLifecycle.canvas(player.getUniqueId());
        if (canvas == null) {
            return;
        }
        try {
            if (canvas.pixelCanvas().hasPaintedPixels()) {
                draftStorage.save(
                        station.id(),
                        player.getUniqueId(),
                        canvas.pixelCanvas().width(),
                        canvas.pixelCanvas().height(),
                        canvas.pixelCanvas().layerSnapshot(),
                        editingArtworkResolver.apply(player.getUniqueId())
                );
            } else {
                draftStorage.delete(station.id(), player.getUniqueId());
            }
        } catch (IOException e) {
            plugin.getLogger().warning("Could not update manual station draft on quit for " + player.getName()
                    + " at " + station.id() + ": " + e.getMessage());
        }
    }

    private boolean deleteDraft(Player player, ManualStation station) {
        try {
            draftStorage.delete(station.id(), player.getUniqueId());
            return true;
        } catch (IOException e) {
            plugin.getLogger().warning("Could not delete manual station draft for " + player.getName()
                    + " at " + station.id() + ": " + e.getMessage());
            player.sendMessage(ChatColor.RED + "임시저장 데이터를 삭제하지 못해 작업 종료를 취소했습니다.");
            return false;
        }
    }

    private void deleteDraftAfterArtworkSave(Player player, ManualStation station) {
        try {
            draftStorage.delete(station.id(), player.getUniqueId());
        } catch (IOException e) {
            plugin.getLogger().warning("Could not delete manual station draft after artwork save for "
                    + player.getName() + " at " + station.id() + ": " + e.getMessage());
            player.sendMessage(ChatColor.RED + "완성 그림은 저장됐지만 이전 임시저장 데이터를 삭제하지 못했습니다.");
        }
    }

    private void endStation(Player player, ManualStation station, boolean removeCanvas, boolean restoreBlank) {
        pendingControlRemoveConfirms.remove(player.getUniqueId());
        if (removeCanvas && canvasWorkflow.hasCanvas(player.getUniqueId())) {
            canvasWorkflow.remove(player.getUniqueId());
        }
        if (paletteWorkflow != null) {
            paletteWorkflow.removeBoard(player.getUniqueId());
        }
        if (artworkGalleryWorkflow != null) {
            artworkGalleryWorkflow.end(player);
        }
        if (paintPanels != null) {
            paintPanels.clear(player.getUniqueId());
        }
        if (paintPanelModes != null && paintPanelModes.contains(player.getUniqueId())) {
            paintPanelModes.end(player);
        } else if (paintPanelModes != null) {
            paintPanelModes.restoreInteractionRangeOnly(player);
        }
        stations.release(station.id());
        if (restoreBlank) {
            stations.station(station.id()).ifPresent(this::spawnBlankCanvas);
        }
    }

    public boolean reshowStation(Player player) {
        ManualStation station = stations.occupiedBy(player.getUniqueId()).orElse(null);
        if (station == null) {
            return false;
        }
        if (paintPanelModes != null && paintPanelModes.contains(player.getUniqueId())) {
            paintPanelModes.end(player);
            paintPanelModes.applyInteractionRangeOnly(player);
        }
        showStationUi(player, station);
        return true;
    }

    private void showStationUi(Player player, ManualStation station) {
        Location galleryLocation = stations.panelLocation(station.gallery());
        if (galleryLocation != null && artworkGalleryWorkflow != null) {
            artworkGalleryWorkflow.startManualStationGallery(player, galleryLocation, station.gallery().facing());
        }
        Location controlLocation = stations.panelLocation(station.control());
        if (controlLocation != null && paintPanels != null) {
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (stations.occupiedBy(player.getUniqueId()).isPresent()) {
                    showStationControlPanel(player, station, pendingControlRemoveConfirms.contains(player.getUniqueId()));
                }
            });
        }
    }

    private void showStationControlPanel(Player player, ManualStation station, boolean confirmRemove) {
        Location controlLocation = stations.panelLocation(station.control());
        if (controlLocation == null || paintPanels == null) {
            return;
        }
        paintPanels.showManualControlPanel(
                player.getUniqueId(),
                controlLocation,
                station.control().facing(),
                station.control().vertical(),
                confirmRemove
        );
    }

    private ArtworkPlacementCandidate stationPaletteCandidate(StationPaletteSlot slot) {
        if (slot == null) {
            return null;
        }
        World world = plugin.getServer().getWorld(slot.worldId());
        if (world == null) {
            return null;
        }
        return new ArtworkPlacementCandidate(
                world,
                world.getBlockAt(slot.x(), slot.y(), slot.z()),
                slot.facing(),
                slot.right(),
                BlockFace.UP,
                true,
                slot.wallBacked()
        );
    }

    private void spawnBlankCanvas(ManualStation station) {
        // 서버가 꺼지는 중에는 다시 세우지 않는다. 다음에 켜질 때 세운다.
        if (!plugin.isEnabled()) {
            return;
        }
        StationCanvasSlot slot = station.canvas();
        if (slot == null) {
            return;
        }
        UUID blankOwnerId = stations.blankOwnerId(station.id());
        if (canvasLifecycle.hasCanvas(blankOwnerId)) {
            return;
        }
        Location origin = stations.canvasLocation(slot);
        if (origin == null) {
            return;
        }
        World world = origin.getWorld();
        if (world == null) {
            return;
        }
        PixelCanvas pixelCanvas = new PixelCanvas(
                slot.width() * pixelsPerBlock,
                slot.height() * pixelsPerBlock,
                slot.width(),
                slot.height(),
                mapSize,
                drawScale,
                0,
                0,
                backgroundColor
        );
        canvasLifecycle.create(blankOwnerId, pixelCanvas, origin, slot.facing(), slot.right(), canvasMapRenderer::createMapItem);
    }

    private String yesNo(boolean value) {
        return value ? "Y" : "N";
    }

    enum PlacementType {
        CANVAS,
        GALLERY,
        CONTROL,
        PALETTE
    }

    private record CandidateWithPanel(ArtworkPlacementCandidate candidate, StationPanelSlot panelSlot) {
    }

    private record ManualStationPlacementSession(
            PlacementType type,
            String stationId,
            int width,
            int height,
            StationPanelSlot.Layout layout,
            List<UUID> displayIds,
            ArtworkPlacementCandidate lastCandidate,
            StationPanelSlot panelSlot,
            long armedAtMillis
    ) {
        ManualStationPlacementSession withPreview(
                List<UUID> displayIds,
                ArtworkPlacementCandidate candidate,
                StationPanelSlot panelSlot
        ) {
            return new ManualStationPlacementSession(type, stationId, width, height, layout, displayIds, candidate, panelSlot, armedAtMillis);
        }

        boolean isArmed(long now) {
            return now >= armedAtMillis + PLACEMENT_ARM_DELAY_MILLIS;
        }
    }
}
