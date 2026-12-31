package org.ha2yo.paint.workflow;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.ha2yo.paint.model.tool.Tool;
import org.ha2yo.paint.service.InventoryVault;
import org.ha2yo.paint.service.PaintPanelModeService;
import org.ha2yo.paint.service.ToolItemService;

import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

public final class InventoryToolWorkflowService {
    private final InventoryVault vault;
    private final ToolItemService toolItems;
    private final PaintPanelModeService paintPanelModes;
    private final Supplier<PlacementModeWorkflowService> placementModeWorkflow;
    private final Map<UUID, Tool> selectedTools;
    private final Map<UUID, Boolean> advancedToolModes;
    private final Map<UUID, Integer> rememberedBasicToolSlots;
    private final Map<UUID, Integer> rememberedAdvancedToolSlots;

    public InventoryToolWorkflowService(
            InventoryVault vault,
            ToolItemService toolItems,
            PaintPanelModeService paintPanelModes,
            Supplier<PlacementModeWorkflowService> placementModeWorkflow,
            Map<UUID, Tool> selectedTools,
            Map<UUID, Boolean> advancedToolModes,
            Map<UUID, Integer> rememberedBasicToolSlots,
            Map<UUID, Integer> rememberedAdvancedToolSlots
    ) {
        this.vault = vault;
        this.toolItems = toolItems;
        this.paintPanelModes = paintPanelModes;
        this.placementModeWorkflow = placementModeWorkflow;
        this.selectedTools = selectedTools;
        this.advancedToolModes = advancedToolModes;
        this.rememberedBasicToolSlots = rememberedBasicToolSlots;
        this.rememberedAdvancedToolSlots = rememberedAdvancedToolSlots;
    }

    public void giveTools(Player player) {
        UUID playerId = player.getUniqueId();
        boolean advanced = advancedToolModes.getOrDefault(playerId, false);
        vault.take(player, InventoryVault.Layer.TOOLS);
        toolItems.giveToolItems(player, selectedTools, advanced, rememberedToolSlot(playerId, advanced, player.getInventory().getHeldItemSlot()));
    }

    /** 도구를 다시 채운다. 맡아 둔 인벤토리가 없을 때 채우면 플레이어의 핫바를 지우게 되므로 남은 도구만 치운다. */
    public void refreshTools(Player player, Map<UUID, Tool> selectedTools, boolean advanced, int heldSlot) {
        if (vault.holds(player.getUniqueId(), InventoryVault.Layer.TOOLS)) {
            toolItems.giveToolItems(player, selectedTools, advanced, heldSlot);
        } else {
            vault.clearStray(player);
        }
    }

    public void restoreInventory(Player player) {
        vault.giveBack(player, InventoryVault.Layer.TOOLS);
    }

    public void clearStrayPaintTools(Player player) {
        if (!vault.holdsAny(player.getUniqueId())) {
            vault.clearStray(player);
            return;
        }
        boolean changed = false;
        for (int slot = 0; slot < player.getInventory().getSize(); slot++) {
            ItemStack item = player.getInventory().getItem(slot);
            if (!toolItems.isPixelPainterTool(item)) {
                continue;
            }
            player.getInventory().setItem(slot, null);
            changed = true;
        }
        if (toolItems.isPixelPainterTool(player.getItemOnCursor())) {
            player.setItemOnCursor(null);
            changed = true;
        }
        if (changed) {
            player.updateInventory();
        }
    }

    public boolean hasActiveToolOverrideMode(UUID playerId) {
        return isPaintPanelModeActive(playerId)
                || isArtworkPlacementModeActive(playerId)
                || isCanvasPlacementModeActive(playerId)
                || isExhibitRemovalModeActive(playerId);
    }

    public boolean isPaintPanelModeActive(UUID playerId) {
        return paintPanelModes != null && paintPanelModes.contains(playerId);
    }

    public boolean isArtworkPlacementModeActive(UUID playerId) {
        PlacementModeWorkflowService workflow = placementModeWorkflow.get();
        return workflow != null && workflow.isArtworkActive(playerId);
    }

    public boolean isCanvasPlacementModeActive(UUID playerId) {
        PlacementModeWorkflowService workflow = placementModeWorkflow.get();
        return workflow != null && workflow.isCanvasActive(playerId);
    }

    public boolean isExhibitRemovalModeActive(UUID playerId) {
        PlacementModeWorkflowService workflow = placementModeWorkflow.get();
        return workflow != null && workflow.isExhibitRemovalActive(playerId);
    }

    public void startPaintPanelModeIfNeeded(Player player) {
        if (paintPanelModes != null) {
            if (!isPaintPanelModeActive(player.getUniqueId())) {
                endPlacementModes(player);
            }
            paintPanelModes.startIfNeeded(player);
        }
    }

    /** 놓기/치우기 중에 메뉴를 열면 먼저 끝내 원래 인벤토리를 돌려준다. 두 작업이 겹쳐 클릭이 엉키지 않게 한다. */
    public void endPlacementModes(Player player) {
        PlacementModeWorkflowService workflow = placementModeWorkflow.get();
        if (workflow == null) {
            return;
        }
        UUID playerId = player.getUniqueId();
        if (isCanvasPlacementModeActive(playerId)) {
            workflow.endCanvas(player, false);
        }
        if (isArtworkPlacementModeActive(playerId)) {
            workflow.endArtwork(player, false);
        }
        if (isExhibitRemovalModeActive(playerId)) {
            workflow.endExhibitRemoval(player, false);
        }
    }

    public void ensurePaintPanelTool(Player player) {
        if (paintPanelModes != null) {
            paintPanelModes.ensureTool(player);
        }
    }

    public void endPaintPanelMode(Player player, boolean restoreInventory) {
        if (paintPanelModes != null) {
            paintPanelModes.end(player);
        }
    }

    public void ensureArtworkPlacementTool(Player player) {
        PlacementModeWorkflowService workflow = placementModeWorkflow.get();
        if (workflow != null) {
            workflow.ensureArtworkTool(player);
        }
    }

    public void ensureCanvasPlacementTool(Player player) {
        PlacementModeWorkflowService workflow = placementModeWorkflow.get();
        if (workflow != null) {
            workflow.ensureCanvasTool(player);
        }
    }

    public void ensureExhibitRemovalTool(Player player) {
        PlacementModeWorkflowService workflow = placementModeWorkflow.get();
        if (workflow != null) {
            workflow.ensureExhibitRemovalTool(player);
        }
    }

    public void rememberToolSlot(UUID playerId, boolean advanced, int slot) {
        if (Tool.fromSlot(slot, advanced) == null) {
            return;
        }
        if (advanced) {
            rememberedAdvancedToolSlots.put(playerId, slot);
            return;
        }
        rememberedBasicToolSlots.put(playerId, slot);
    }

    public int rememberedToolSlot(UUID playerId, boolean advanced, int fallbackSlot) {
        Map<UUID, Integer> slots = advanced ? rememberedAdvancedToolSlots : rememberedBasicToolSlots;
        Integer slot = slots.get(playerId);
        if (slot != null && Tool.fromSlot(slot, advanced) != null) {
            return slot;
        }
        if (Tool.fromSlot(fallbackSlot, advanced) != null) {
            return fallbackSlot;
        }
        return Tool.defaultTool(advanced).slot();
    }
}
