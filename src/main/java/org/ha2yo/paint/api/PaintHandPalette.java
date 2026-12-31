package org.ha2yo.paint.api;

import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.List;

/** 손 팔레트 한 장. 색과 붓 크기는 Paint가 가진 값을 그대로 쓴다. */
public interface PaintHandPalette {
    /** 그 방향으로 막히는 것까지의 거리. 최대 most. */
    interface Room {
        double far(Vector way, double most);
    }

    /** 최근에 쓴 색. note는 게임이 색과 함께 기억하는 값이다. */
    record Used(int color, int note) {
    }

    /** 판 위의 사각 표시. 자리와 크기는 판의 픽셀이다. */
    record Mark(float x, float y, float width, float height) {
    }

    /** 게임이 끼워 넣는 칸. 밝기 막대(98픽셀까지)와 최근 색 사이가 width만큼 벌어진다. */
    interface Extra {
        float width();

        /** 판 그림. hue는 밝기 막대의 색이다. */
        ItemStack board(int hue, int color, List<Used> recent);

        ItemStack mark();

        ItemStack size(int size);

        List<Mark> marks();

        /** 게임의 칸이면 그 이름, 아니면 null. */
        String zone(float x, float y);

        /** 게임의 칸을 눌렀다. 판을 다시 그려야 하면 true. */
        boolean press(String zone, float x, float y, boolean fresh);

        int note();

        void note(int note);
    }

    int brushSize();

    /** 쓴 색을 최근 색 맨 앞에 둔다. */
    void remember(int color);

    /** 팔레트를 들고 있는 동안 매 틱 부른다. */
    void tick(Room room);

    void close();
}
