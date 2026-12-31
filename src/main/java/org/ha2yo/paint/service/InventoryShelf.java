package org.ha2yo.paint.service;

import org.bukkit.inventory.ItemStack;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/** 맡은 인벤토리를 held-inventories 폴더에 한 사람당 한 파일로 남긴다. */
public final class InventoryShelf implements InventoryVault.Shelf {
    private final File folder;
    private final Logger logger;

    public InventoryShelf(File folder, Logger logger) {
        this.folder = folder;
        this.logger = logger;
    }

    @Override
    public InventoryVault.Kept load(UUID playerId) {
        Path file = file(playerId);
        if (!Files.exists(file)) {
            return null;
        }
        try (DataInputStream in = new DataInputStream(Files.newInputStream(file))) {
            int heldSlot = in.readInt();
            ItemStack[] all = ItemStack.deserializeItemsFromBytes(in.readAllBytes());
            logger.info("Returning kept inventory of " + playerId);
            return new InventoryVault.Kept(Arrays.copyOf(all, all.length - 1), all[all.length - 1], heldSlot);
        } catch (IOException | RuntimeException e) {
            logger.log(Level.SEVERE, "Could not read kept inventory, file is left in place: " + file, e);
            try {
                Files.move(file, file.resolveSibling(file.getFileName() + ".broken-" + System.currentTimeMillis()));
            } catch (IOException ignored) {
                // 그대로 두고 다음에 다시 읽어 본다.
            }
            return null;
        }
    }

    @Override
    public void save(UUID playerId, InventoryVault.Kept kept) {
        Path file = file(playerId);
        try {
            ItemStack[] all = Arrays.copyOf(kept.items(), kept.items().length + 1);
            all[all.length - 1] = kept.cursor();
            for (int slot = 0; slot < all.length; slot++) {
                if (all[slot] == null) {
                    all[slot] = ItemStack.empty();
                }
            }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(kept.heldSlot());
            out.write(ItemStack.serializeItemsAsBytes(all));
            Files.createDirectories(folder.toPath());
            Path part = file.resolveSibling(file.getFileName() + ".part");
            Files.write(part, bytes.toByteArray());
            Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException e) {
            logger.log(Level.SEVERE, "Could not write kept inventory of " + playerId, e);
        }
    }

    @Override
    public void delete(UUID playerId) {
        try {
            Files.deleteIfExists(file(playerId));
        } catch (IOException e) {
            logger.log(Level.WARNING, "Could not delete kept inventory of " + playerId, e);
        }
    }

    private Path file(UUID playerId) {
        return new File(folder, playerId + ".dat").toPath();
    }
}
