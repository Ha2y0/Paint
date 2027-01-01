package org.ha2yo.paint.service;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.util.Locale;

/** 팔레트, 갤러리, 레이어 판, 메뉴를 예전 모습으로 보일지. 서버 전체가 같이 쓰고, 다시 켜도 남는다. */
public enum LegacyLook {
    PALETTE,
    GALLERY,
    LAYER,
    MENU;

    private volatile boolean on;

    public static void load(Plugin plugin) {
        YamlConfiguration kept = YamlConfiguration.loadConfiguration(file(plugin));
        for (LegacyLook look : values()) {
            look.on = kept.getBoolean(look.word(), false);
        }
    }

    public static void save(Plugin plugin) {
        YamlConfiguration kept = new YamlConfiguration();
        for (LegacyLook look : values()) {
            kept.set(look.word(), look.on);
        }
        try {
            kept.save(file(plugin));
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save Paint legacy looks: " + e.getMessage());
        }
    }

    public boolean on() {
        return on;
    }

    public void set(boolean on) {
        this.on = on;
    }

    public String word() {
        return name().toLowerCase(Locale.ROOT);
    }

    private static File file(Plugin plugin) {
        return new File(plugin.getDataFolder(), "legacy.yml");
    }
}
