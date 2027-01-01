package org.ha2yo.paint.renderer;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.util.List;

/** 갤러리와 같은 모양의 레이어 판. 맨 윗줄이 맨 위 레이어다. 눌리는 자리도 여기서 정한다. */
public final class LayerBoardPainter {
    public static final int COLUMNS = 3;
    /** 제목 줄과 아래 조작 줄. */
    public static final int EXTRA_ROWS = 2;
    public static final int THUMBNAIL = 104;

    private static final Color INK = GalleryBoardPainter.WHITE;
    private static final Color SOFT = GalleryBoardPainter.SOFT_ON_DARK;
    private static final Color OFF = GalleryBoardPainter.SOFT_ON_LIGHT;
    private static final int SLIDER_LEFT = 20;
    private static final int SLIDER_RIGHT = 276;
    private static final int SLIDER_Y = 34;
    private static final int SLIDER_BOTTOM = 62;

    public enum Spot { CLOSE, ADD, SELECT, EYE, OPACITY, UP, DOWN, DELETE }

    /** layer는 위에서부터 센 번호, percent는 진하기 막대를 눌렀을 때만 쓴다. */
    public record Hit(Spot spot, int layer, int percent) {
    }

    public record Row(String name, int opacityPercent, boolean visible, BufferedImage thumbnail) {
    }

    private final int size;

    public LayerBoardPainter(int size) {
        this.size = size;
    }

    /** x, y는 펼친 판의 왼쪽 위에서 잰 칸 단위 거리. dragging이면 막대 밖으로 벗어나도 막대로 본다. */
    public static Hit hit(double x, double y, int layers, int active, boolean dragging) {
        int row = (int) Math.floor(y);
        double pixelX = x * 128.0D;
        boolean inside = x >= 0.0D && x < COLUMNS;
        if (row == layers + 1) {
            if (dragging || (inside && (y - row) * 128.0D < SLIDER_BOTTOM)) {
                double ratio = (pixelX - SLIDER_LEFT) / (SLIDER_RIGHT - SLIDER_LEFT);
                return new Hit(Spot.OPACITY, active, (int) Math.round(Math.clamp(ratio, 0.0D, 1.0D) * 100.0D));
            }
            if (!inside) {
                return null;
            }
            return new Hit(x < 1.0D ? Spot.UP : x < 2.0D ? Spot.DOWN : Spot.DELETE, active, -1);
        }
        if (!inside || row < 0 || row > layers) {
            return null;
        }
        if (row == 0) {
            return new Hit(x < 2.0D ? Spot.CLOSE : Spot.ADD, -1, -1);
        }
        return new Hit(x < 2.0D ? Spot.SELECT : Spot.EYE, row - 1, -1);
    }

    public BufferedImage closed() {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = GalleryBoardPainter.graphics(image);
        graphics.setColor(GalleryBoardPainter.DARK);
        graphics.fillRect(0, 0, size, size);
        graphics.setColor(INK);
        int x = size / 2;
        GalleryBoardPainter.drawLines(graphics, 3.5F, x, 26, x + 28, 41, x, 56, x - 28, 41, x, 26);
        GalleryBoardPainter.drawLines(graphics, 3.5F, x - 28, 53, x, 68, x + 28, 53);
        GalleryBoardPainter.drawLines(graphics, 3.5F, x - 28, 65, x, 80, x + 28, 65);
        graphics.setFont(PaintFont.of("레이어", Font.BOLD, 22));
        FontMetrics metrics = graphics.getFontMetrics();
        graphics.drawString("레이어", x - metrics.stringWidth("레이어") / 2, GalleryBoardPainter.baseline(metrics, 104));
        graphics.dispose();
        return image;
    }

    public BufferedImage open(List<Row> rows, int active, boolean canAdd) {
        BufferedImage image = new BufferedImage(size * COLUMNS, size * (rows.size() + EXTRA_ROWS), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = GalleryBoardPainter.graphics(image);
        graphics.setColor(GalleryBoardPainter.DARK);
        graphics.fillRect(0, 0, image.getWidth(), image.getHeight());

        int right = size * 2 + size / 2;
        int middle = size / 2;
        graphics.setColor(INK);
        GalleryBoardPainter.drawLines(graphics, 3.5F, 32, middle - 13, 19, middle, 32, middle + 13);
        GalleryBoardPainter.drawText(graphics, "레이어", 50, middle, 36, 24, size * 2 - 60);
        graphics.setColor(canAdd ? INK : OFF);
        GalleryBoardPainter.drawLines(graphics, 3.5F, right - 15, middle, right + 15, middle);
        GalleryBoardPainter.drawLines(graphics, 3.5F, right, middle - 15, right, middle + 15);

        for (int index = 0; index < rows.size(); index++) {
            drawRow(graphics, rows.get(index), (index + 1) * size, index == active);
        }

        int top = (rows.size() + 1) * size;
        int percent = rows.get(active).opacityPercent();
        int knob = SLIDER_LEFT + (SLIDER_RIGHT - SLIDER_LEFT) * percent / 100;
        int line = top + SLIDER_Y;
        graphics.setColor(OFF);
        GalleryBoardPainter.drawLines(graphics, 5.0F, SLIDER_LEFT, line, SLIDER_RIGHT, line);
        graphics.setColor(INK);
        GalleryBoardPainter.drawLines(graphics, 5.0F, SLIDER_LEFT, line, knob, line);
        graphics.fill(new Ellipse2D.Double(knob - 12, line - 12, 24, 24));
        GalleryBoardPainter.drawText(graphics, percent + "%", 304, line, 22, 18, 76);

        int buttons = top + 92;
        graphics.setColor(active > 0 ? INK : OFF);
        GalleryBoardPainter.drawLines(graphics, 3.5F, middle - 14, buttons + 7, middle, buttons - 8, middle + 14, buttons + 7);
        graphics.setColor(active < rows.size() - 1 ? INK : OFF);
        int down = size + middle;
        GalleryBoardPainter.drawLines(graphics, 3.5F, down - 14, buttons - 7, down, buttons + 8, down + 14, buttons - 7);
        graphics.setColor(rows.size() > 1 ? INK : OFF);
        GalleryBoardPainter.drawBin(graphics, right, buttons);
        graphics.dispose();
        return image;
    }

    private void drawRow(Graphics2D graphics, Row row, int top, boolean active) {
        if (active) {
            graphics.setColor(INK);
            graphics.setStroke(new BasicStroke(3.0F));
            graphics.drawRect(4, top + 4, size * COLUMNS - 8, size - 8);
        }
        BufferedImage picture = row.thumbnail();
        graphics.drawImage(picture, 12 + (THUMBNAIL - picture.getWidth()) / 2, top + 12 + (THUMBNAIL - picture.getHeight()) / 2, null);
        graphics.setColor(row.visible() ? INK : SOFT);
        GalleryBoardPainter.drawText(graphics, row.name(), 130, top + 48, 28, 20, 154);
        graphics.setColor(SOFT);
        GalleryBoardPainter.drawText(graphics, row.visible() ? row.opacityPercent() + "%" : "꺼짐", 130, top + 84, 22, 18, 154);

        int x = size * 2 + size / 2 + 12;
        int y = top + size / 2;
        graphics.setColor(row.visible() ? INK : OFF);
        graphics.setStroke(new BasicStroke(3.5F, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        graphics.draw(new Arc2D.Double(x - 24, y - 13, 48, 48, 32, 116, Arc2D.OPEN));
        graphics.draw(new Arc2D.Double(x - 24, y - 35, 48, 48, 212, 116, Arc2D.OPEN));
        graphics.fill(new Ellipse2D.Double(x - 6, y - 6, 12, 12));
        if (!row.visible()) {
            GalleryBoardPainter.drawLines(graphics, 3.5F, x - 17, y + 17, x + 17, y - 17);
        }
    }
}
