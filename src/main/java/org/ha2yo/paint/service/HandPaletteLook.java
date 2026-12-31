package org.ha2yo.paint.service;

import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.ha2yo.paint.api.PaintHandPalette;

import java.util.ArrayList;
import java.util.List;

/** 추가 칸이 없는 Paint의 기본 손 팔레트 그림(tools/hand_palette.py). */
final class HandPaletteLook implements PaintHandPalette.Extra {
    private static final int EMPTY = 0x34373F;

    @Override
    public float width() {
        return 0.0F;
    }

    @Override
    public ItemStack board(int hue, int color, List<PaintHandPalette.Used> recent) {
        List<Color> tints = new ArrayList<>();
        tints.add(Color.fromRGB(hue));
        tints.add(Color.fromRGB(color));
        for (int one = 0; one < 9; one++) {
            tints.add(Color.fromRGB(one < recent.size() ? recent.get(one).color() : EMPTY));
        }
        return item("hand_palette", tints);
    }

    @Override
    public ItemStack mark() {
        return item("hand_palette_mark", List.of());
    }

    @Override
    public ItemStack size(int size) {
        return item("hand_palette_size_" + size, List.of());
    }

    @Override
    public List<PaintHandPalette.Mark> marks() {
        return List.of();
    }

    @Override
    public String zone(float x, float y) {
        return null;
    }

    @Override
    public boolean press(String zone, float x, float y, boolean fresh) {
        return false;
    }

    @Override
    public int note() {
        return 0;
    }

    @Override
    public void note(int note) {
    }

    private static ItemStack item(String model, List<Color> tints) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setItemModel(new NamespacedKey("paint", model));
        var data = meta.getCustomModelDataComponent();
        data.setColors(tints);
        meta.setCustomModelDataComponent(data);
        item.setItemMeta(meta);
        return item;
    }
}
