package org.ha2yo.paint.service;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.UUID;

/** 갤러리, 레이어 판, 메뉴를 예전 모양으로 볼지. 사람마다 고르고, 재접속해도 남는다. */
public enum LegacyLook {
    GALLERY,
    LAYER,
    MENU;

    public boolean on(Plugin plugin, UUID playerId) {
        Player player = plugin.getServer().getPlayer(playerId);
        return player != null && player.getPersistentDataContainer().has(key(plugin), PersistentDataType.BYTE);
    }

    public void set(Plugin plugin, Player player, boolean on) {
        if (on) {
            player.getPersistentDataContainer().set(key(plugin), PersistentDataType.BYTE, (byte) 1);
        } else {
            player.getPersistentDataContainer().remove(key(plugin));
        }
    }

    private NamespacedKey key(Plugin plugin) {
        return new NamespacedKey(plugin, "legacy_" + name().toLowerCase(java.util.Locale.ROOT));
    }
}
