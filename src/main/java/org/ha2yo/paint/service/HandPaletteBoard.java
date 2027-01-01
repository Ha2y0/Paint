package org.ha2yo.paint.service;

import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.ha2yo.paint.PaintApplication;
import org.ha2yo.paint.api.PaintHandPalette;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/** 본인에게만 보이는 작은 색상판. 플레이어에 태워서 따라다니고, 좁은 곳에서는 더 가깝고 작게 떠서 같은 크기로 보인다. */
final class HandPaletteBoard implements PaintHandPalette {
    private static final String TAG = "paint_hand_palette";
    /** 추가 칸이 없는 판의 크기(픽셀)와, 한 블록 앞에서 128픽셀의 너비(블록). */
    private static final float BASE_WIDTH = 128.0F;
    private static final float H = 72.0F;
    private static final float WIDE = 1.25F;
    private static final double FAR = 0.9D;
    private static final float STRIP = 13.0F / 30.0F;
    private static final float STRIP_X = 4.2F;
    private static final float STRIP_Y = 56.0F;
    private static final int RECENT = 9;
    private static final int FIRST = 4;
    /** 판을 바라보는 것으로 치는 가장자리 밖 여유(픽셀)와, 벗어나도 봐주는 시간(틱). */
    private static final float EDGE = 10.0F;
    private static final int GRACE = 10;

    private final Plugin plugin;
    private final Player player;
    private final Extra extra;
    private final IntSupplier color;
    private final IntConsumer choose;
    private final IntSupplier size;
    private final IntConsumer resize;
    private final float w;
    private final List<ItemDisplay> shown = new ArrayList<>();
    private final List<Used> recent = new ArrayList<>();
    private final Quaternionf turn = new Quaternionf();
    private Vector middle;
    private Vector stood;
    private double height;
    private double off;
    private String zone;
    private float hue;
    private float full;
    private float light;
    private int now = -1;
    private int drawnNote;
    private int drawnSize;
    private long clicked;
    private int presses;
    private int press;
    private int away;

    HandPaletteBoard(Plugin plugin, Player player, Extra extra, IntSupplier color, IntConsumer choose, IntSupplier size, IntConsumer resize) {
        this.plugin = plugin;
        this.player = player;
        this.extra = extra;
        this.color = color;
        this.choose = choose;
        this.size = size;
        this.resize = resize;
        this.w = BASE_WIDTH + extra.width();
    }

    @Override
    public int brushSize() {
        return size.getAsInt();
    }

    @Override
    public void remember(int used) {
        Used one = new Used(used, extra.note());
        if (!recent.isEmpty() && recent.getFirst().equals(one)) {
            return;
        }
        recent.remove(one);
        recent.addFirst(one);
        if (recent.size() > RECENT) {
            recent.removeLast();
        }
        now = -1;
    }

    /** 블록에 한 번 클릭하면 이벤트가 두 번 올 수 있다. 판이 떠 있지 않으면 false. */
    boolean click() {
        if (shown.isEmpty()) {
            return false;
        }
        long time = System.currentTimeMillis();
        if (time - clicked > 40L) {
            presses++;
        }
        clicked = time;
        return true;
    }

    boolean covers() {
        return !shown.isEmpty() && away < GRACE;
    }

    @Override
    public void tick(Room room) {
        Location eye = player.getEyeLocation();
        Vector way = eye.getDirection();
        boolean on = !shown.isEmpty();
        for (ItemDisplay display : shown) {
            on = on && display.isValid() && player.equals(display.getVehicle());
        }
        // 판에서 시선을 크게 돌리면 다시 눈앞으로 온다.
        if (!on || way.dot(middle) < 0.6D) {
            close();
            open(eye, way);
        }
        boolean changed = now != color.getAsInt() || drawnNote != extra.note() || drawnSize != size.getAsInt();
        if (now != color.getAsInt()) {
            take(color.getAsInt());
        }
        if (stood == null || height != player.getHeight() || stood.distanceSquared(eye.toVector()) > 1.0E-6D) {
            measure(eye, room);
            changed = true;
        }
        boolean pressed = player.isHandRaised() || System.currentTimeMillis() - clicked < 150L;
        if (!pressed || press != presses) {
            zone = null;
        }
        press = presses;
        float[] at = aim(way);
        boolean over = at != null && at[0] >= -EDGE && at[1] >= -EDGE && at[0] < w + EDGE && at[1] < H + EDGE;
        away = over || zone != null ? 0 : away + 1;
        if (pressed && touch(way)) {
            changed = true;
        }
        if (now != color.getAsInt()) {
            choose.accept(now);
        }
        if (changed) {
            show();
        }
    }

    private void measure(Location eye, Room room) {
        stood = eye.toVector();
        height = player.getHeight();
        off = FAR;
        float half = w / BASE_WIDTH * WIDE / 2.0F;
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                Vector3f to = turn.transform(new Vector3f(x * half, y * half * H / w, -1.0F));
                double each = to.length();
                double far = room.far(Vector.fromJOML(to.normalize()), FAR * each * 1.1D);
                off = Math.min(off, far / each * 0.9D);
            }
        }
        off = Math.max(0.12D, off);
    }

    private void open(Location eye, Vector way) {
        middle = way.clone();
        turn.identity().rotateY((float) Math.toRadians(180.0D - eye.getYaw())).rotateX((float) Math.toRadians(-eye.getPitch()));
        Location at = player.getLocation();
        at.setYaw(0.0F);
        at.setPitch(0.0F);
        // 0 판, 1 색 자리, 2 밝기 자리, 3 붓 크기, 그 뒤는 게임의 표시.
        for (int one = 0; one < FIRST + extra.marks().size(); one++) {
            ItemDisplay shownOne = at.getWorld().spawn(at, ItemDisplay.class, display -> {
                display.setPersistent(false);
                display.setVisibleByDefault(false);
                display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                display.setBillboard(Display.Billboard.FIXED);
                display.setBrightness(new Display.Brightness(15, 15));
                display.addScoreboardTag(TAG);
            });
            if (one != 0 && one != 3) {
                shownOne.setItemStack(extra.mark());
            }
            player.addPassenger(shownOne);
            shown.add(shownOne);
        }
        stood = null;
        now = -1;
        away = 0;
        shown.forEach(display -> player.showEntity(plugin, display));
    }

    @Override
    public void close() {
        zone = null;
        shown.forEach(ItemDisplay::remove);
        shown.clear();
    }

    private void take(int next) {
        now = next;
        float[] hsb = Color.RGBtoHSB(next >> 16 & 255, next >> 8 & 255, next & 255, null);
        if (hsb[1] > 0.01F && hsb[2] > 0.01F) {
            hue = hsb[0];
        }
        full = hsb[2] > 0.01F ? hsb[1] : full;
        light = hsb[2];
    }

    private String zone(float x, float y) {
        if (x < 0.0F || y < 0.0F || x >= w || y >= H) {
            return "none";
        }
        String own = extra.zone(x, y);
        if (own != null) {
            return own;
        }
        if (y >= 54.0F) {
            return "size";
        }
        return x < 86.0F ? "field" : x < 98.0F ? "bar" : x >= 98.0F + extra.width() && y >= 23.0F ? "recent" : "none";
    }

    /** 시선이 닿는 판의 픽셀 자리. 판이 등 뒤에 있으면 null. */
    private float[] aim(Vector way) {
        Vector3f to = new Quaternionf(turn).conjugate().transform(way.toVector3f());
        if (to.z > -0.05F) {
            return null;
        }
        return new float[] {w / 2.0F + to.x / -to.z / WIDE * BASE_WIDTH, H / 2.0F - to.y / -to.z / WIDE * BASE_WIDTH};
    }

    /** 바라보는 칸을 고른다. 누르고 있는 동안은 처음 누른 칸에 머문다. */
    private boolean touch(Vector way) {
        float[] aim = aim(way);
        if (aim == null) {
            return false;
        }
        float x = aim[0];
        float y = aim[1];
        boolean fresh = zone == null;
        if (fresh) {
            zone = zone(x, y);
        }
        switch (zone) {
            case "field" -> {
                hue = Math.clamp((x - 4.0F) / 80.0F, 0.0F, 0.9999F);
                full = 1.0F - Math.clamp((y - 4.0F) / 48.0F, 0.0F, 1.0F);
                light = light < 0.05F ? 1.0F : light;
            }
            case "bar" -> light = 1.0F - Math.clamp((y - 4.0F) / 48.0F, 0.0F, 1.0F);
            case "recent" -> {
                int one = Math.clamp((int) ((y - 23.0F) / 10.0F), 0, 2) * 3
                        + Math.clamp((int) ((x - 99.5F - extra.width()) / 8.5F), 0, 2);
                if (one >= recent.size()) {
                    return false;
                }
                Used used = recent.get(one);
                if (used.color() == now && used.note() == extra.note()) {
                    return false;
                }
                extra.note(used.note());
                take(used.color());
                return true;
            }
            case "size" -> {
                int before = size.getAsInt();
                float at = (x - STRIP_X) / STRIP + 5.0F;
                int next = at >= 10 && at < 42 ? before - 3 : at >= 48 && at < 80 ? before - 1
                        : at >= 90 && at < 200 ? PaintApplication.DEFAULT_BRUSH_RADIUS
                        : at >= 206 && at < 238 ? before + 1 : at >= 244 && at < 276 ? before + 3 : before;
                next = Math.clamp(next, 1, PaintApplication.MAX_BRUSH_RADIUS);
                if (!fresh || next == before) {
                    return false;
                }
                resize.accept(next);
                return true;
            }
            case "none" -> {
                return false;
            }
            default -> {
                return extra.press(zone, x, y, fresh);
            }
        }
        int next = Color.HSBtoRGB(hue, full, light) & 0xFFFFFF;
        boolean other = next != now;
        now = next;
        return other;
    }

    private void show() {
        drawnNote = extra.note();
        drawnSize = size.getAsInt();
        shown.get(0).setItemStack(extra.board(Color.HSBtoRGB(hue, full, 1.0F) & 0xFFFFFF, now, List.copyOf(recent)));
        put(0, w / 2.0F, H / 2.0F, 1.0F, 1.0F, 0.0F);
        put(1, 4.0F + hue * 80.0F, 4.0F + (1.0F - full) * 48.0F, 5.0F, 5.0F, 0.004F);
        put(2, 92.0F, 4.0F + (1.0F - light) * 48.0F, 11.0F, 4.0F, 0.004F);
        shown.get(3).setItemStack(extra.size(drawnSize));
        put(3, STRIP_X + (145.0F - 5.0F) * STRIP, STRIP_Y + 15.0F * STRIP, 110.0F * STRIP, 22.0F * STRIP, 0.004F);
        List<Mark> marks = extra.marks();
        for (int one = 0; one < Math.min(marks.size(), shown.size() - FIRST); one++) {
            Mark mark = marks.get(one);
            put(FIRST + one, mark.x(), mark.y(), mark.width(), mark.height(), 0.004F);
        }
    }

    /** 판의 픽셀 자리에 놓는다. 표시 그림은 한 블록 크기이고, 판 그림은 한 블록이 64픽셀이다. */
    private void put(int one, float x, float y, float wide, float high, float up) {
        float pixel = (float) off * WIDE / BASE_WIDTH;
        Vector3f at = turn.transform(new Vector3f((x - w / 2.0F) * pixel, (H / 2.0F - y) * pixel, (float) off * (up - 1.0F)));
        at.y += (float) (player.getEyeHeight() - height);
        Vector3f scale = one == 0 ? new Vector3f(pixel * 64.0F) : new Vector3f(wide * pixel, high * pixel, pixel);
        shown.get(one).setTransformation(lit(at, turn, scale));
    }

    /**
     * 팩의 판 모델은 50도 누워 있어서 클라이언트가 위를 향한 면으로 친다(tools/hand_palette.py). 판은 시선을 마주 보게 세우되,
     * 깊이 방향을 기울여 그 면의 방향이 늘 하늘 쪽에 남게 한다. 그래야 어디를 보고 들어도 그늘이 지지 않는다.
     */
    static Transformation lit(Vector3f at, Quaternionf turn, Vector3f scale) {
        double cos = Math.cos(Math.toRadians(50.0D));
        double sin = Math.sin(Math.toRadians(50.0D));
        // 하늘 쪽을 판의 위와 앞으로 나눈 값. 거의 수직으로 보면 판의 위가 누우므로 60도까지만 맞춘다.
        double up = turn.transform(new Vector3f(0.0F, 1.0F, 0.0F)).y;
        double front = turn.transform(new Vector3f(0.0F, 0.0F, 1.0F)).y;
        if (up < 0.5D) {
            up = 0.5D;
            front = Math.copySign(Math.sqrt(0.75D), front);
        }
        double slide = scale.y * sin / cos - scale.z * front / up;
        // 판의 위아래와 깊이만 기운다. 클라이언트가 나누면 작은 표시가 틀어져서 회전, 크기, 회전으로 직접 나눈다.
        double yy = scale.y * cos + slide * sin;
        double yz = scale.z * sin;
        double zy = -scale.y * sin + slide * cos;
        double zz = scale.z * cos;
        double even = Math.hypot(yy + zz, yz - zy) / 2.0D;
        double odd = Math.hypot(yy - zz, yz + zy) / 2.0D;
        double one = Math.atan2(yz + zy, yy - zz);
        double two = Math.atan2(yz - zy, yy + zz);
        return new Transformation(at, new Quaternionf(turn).rotateX((float) ((two + one) / 2.0D)),
                new Vector3f(scale.x, (float) (even + odd), (float) (even - odd)),
                new Quaternionf().rotateX((float) ((two - one) / 2.0D)));
    }
}
