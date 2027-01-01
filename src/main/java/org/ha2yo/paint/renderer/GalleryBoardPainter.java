package org.ha2yo.paint.renderer;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.List;

/**
 * 휴대폰 사진첩처럼 그리는 갤러리 판. 단색 바탕에 그림, 제목, 아이콘만 둔다.
 * 판 전체를 한 장으로 그린 뒤 지도 칸으로 자른다.
 */
public final class GalleryBoardPainter {
    public static final int COLUMNS = 6;
    public static final int ROWS = 6;
    public static final int ARTWORKS = COLUMNS * (ROWS - 2);

    // 지도에 그대로 있는 색만 쓴다. 다른 색은 지도로 바뀔 때 색조가 틀어진다.
    static final Color WHITE = new Color(255, 252, 245);
    static final Color DARK = new Color(25, 25, 25);
    static final Color SOFT_ON_DARK = new Color(153, 153, 153);
    static final Color SOFT_ON_LIGHT = new Color(112, 112, 112);
    private static final Color RED = new Color(220, 0, 0);
    private static final int GAP = 5;

    /** 판에 그릴 것. 그림 목록의 null은 빈칸이다. */
    public record Board(
            List<BufferedImage> artworks,
            int selected,
            String title,
            String detail,
            String query,
            String page,
            boolean closable,
            boolean deleteArmed,
            boolean light
    ) {
        public Board with(List<BufferedImage> pictures) {
            return new Board(pictures, selected, title, detail, query, page, closable, deleteArmed, light);
        }
    }

    private final int size;
    public GalleryBoardPainter(int size) {
        this.size = size;
    }

    /** 글꼴을 미리 읽는다. 처음 여는 사람이 기다리지 않게 다른 스레드에서 한 번 부른다. */
    public static void warmUp(int size) {
        new GalleryBoardPainter(size).paint(new Board(List.of(), -1, "그림", "날짜", "", "1 / 1", true, false, false));
    }

    public int thumbnailSize() {
        return size - GAP * 2;
    }

    /** 가운데를 정사각형으로 잘라 줄인다. 반씩 줄여 가늘게 그은 선이 끊기지 않게 한다. */
    public BufferedImage thumbnail(BufferedImage source) {
        int side = Math.min(source.getWidth(), source.getHeight());
        BufferedImage current = source.getSubimage((source.getWidth() - side) / 2, (source.getHeight() - side) / 2, side, side);
        int target = thumbnailSize();
        while (current.getWidth() / 2 >= target) {
            current = scale(current, current.getWidth() / 2, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        }
        return scale(current, target, current.getWidth() < target
                ? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR : RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    }

    /** 왼쪽 위부터 한 줄씩 COLUMNS * ROWS 칸. */
    public BufferedImage[] paint(Board board) {
        Color background = board.light() ? WHITE : DARK;
        Color ink = board.light() ? DARK : WHITE;
        Color soft = board.light() ? SOFT_ON_LIGHT : SOFT_ON_DARK;
        int middle = size / 2;
        int buttons = size * (ROWS - 1) + middle;
        BufferedImage image = new BufferedImage(size * COLUMNS, size * ROWS, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = graphics(image);
        graphics.setColor(background);
        graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
        for (int index = 0; index < Math.min(ARTWORKS, board.artworks().size()); index++) {
            BufferedImage picture = board.artworks().get(index);
            if (picture != null) {
                graphics.drawImage(picture, index % COLUMNS * size + GAP, (1 + index / COLUMNS) * size + GAP, null);
            }
        }
        if (board.selected() >= 0 && board.selected() < ARTWORKS) {
            // 그림은 그대로 두고 그림 사이 틈에 테두리를 두른다.
            int x = board.selected() % COLUMNS * size;
            int y = (1 + board.selected() / COLUMNS) * size;
            graphics.setColor(ink);
            graphics.fillRect(x, y, size, 3);
            graphics.fillRect(x, y + size - 3, size, 3);
            graphics.fillRect(x, y, 3, size);
            graphics.fillRect(x + size - 3, y, 3, size);
        }

        graphics.setColor(ink);
        drawText(graphics, board.title(), GAP + 2, 48, 36, 24, size * 3 - 20);
        graphics.setColor(soft);
        drawText(graphics, board.detail(), GAP + 3, 92, 22, 18, size * 3 - 20);
        graphics.setColor(ink);
        int searchColumn = searchColumn(board.closable());
        if (board.query() != null && !board.query().isBlank()) {
            int left = size * 3 + 10;
            int right = (searchColumn + 1) * size - 28;
            drawText(graphics, board.query().trim(), left + 4, middle, 26, 18, right - left - 60);
            drawLines(graphics, 2.5F, left, middle + 26, right, middle + 26);
        }
        drawSearchIcon(graphics, searchColumn * size + middle, middle);
        drawLines(graphics, 3.5F, 70, buttons - 15, 56, buttons, 70, buttons + 15);
        drawLines(graphics, 3.5F, size * 3 - 70, buttons - 15, size * 3 - 56, buttons, size * 3 - 70, buttons + 15);
        graphics.setFont(PaintFont.of(board.page(), Font.PLAIN, 26));
        FontMetrics metrics = graphics.getFontMetrics();
        graphics.drawString(board.page(), (size * 3 - metrics.stringWidth(board.page())) / 2, baseline(metrics, buttons));
        drawPencil(graphics, (COLUMNS - 2) * size + middle, buttons);
        if (board.closable()) {
            int close = (COLUMNS - 1) * size + middle;
            drawLines(graphics, 3.5F, close - 13, middle - 13, close + 13, middle + 13);
            drawLines(graphics, 3.5F, close + 13, middle - 13, close - 13, middle + 13);
            drawExhibit(graphics, (COLUMNS - 3) * size + middle, buttons);
        }
        int bin = (COLUMNS - 1) * size + middle;
        if (board.deleteArmed()) {
            graphics.setColor(RED);
            graphics.fill(new Ellipse2D.Double(bin - 36, buttons - 36, 72, 72));
            graphics.setColor(WHITE);
        }
        drawBin(graphics, bin, buttons);
        graphics.dispose();

        BufferedImage[] tiles = new BufferedImage[COLUMNS * ROWS];
        for (int index = 0; index < tiles.length; index++) {
            tiles[index] = image.getSubimage(index % COLUMNS * size, index / COLUMNS * size, size, size);
        }
        return tiles;
    }

    public static int searchColumn(boolean closable) {
        return closable ? COLUMNS - 2 : COLUMNS - 1;
    }

    static void drawText(Graphics2D graphics, String text, int x, int middle, int maxSize, int minSize, int room) {
        int fontSize = maxSize;
        graphics.setFont(PaintFont.of(text, Font.BOLD, fontSize));
        while (fontSize > minSize && graphics.getFontMetrics().stringWidth(text) > room) {
            graphics.setFont(PaintFont.of(text, Font.BOLD, --fontSize));
        }
        FontMetrics metrics = graphics.getFontMetrics();
        String shown = text;
        while (shown.length() > 1 && metrics.stringWidth(shown) > room) {
            shown = shown.substring(0, shown.length() - (shown.endsWith("…") ? 2 : 1)).stripTrailing() + "…";
        }
        graphics.drawString(shown, x, baseline(metrics, middle));
    }

    static int baseline(FontMetrics metrics, int middle) {
        return middle + (metrics.getAscent() - metrics.getDescent()) / 2;
    }

    static void drawLines(Graphics2D graphics, float thickness, double... points) {
        Path2D path = new Path2D.Double();
        path.moveTo(points[0], points[1]);
        for (int index = 2; index < points.length; index += 2) {
            path.lineTo(points[index], points[index + 1]);
        }
        graphics.setStroke(new BasicStroke(thickness, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        graphics.draw(path);
    }

    private static void drawSearchIcon(Graphics2D graphics, int x, int y) {
        graphics.setStroke(new BasicStroke(3.5F));
        graphics.draw(new Ellipse2D.Double(x - 15, y - 15, 22, 22));
        drawLines(graphics, 3.5F, x + 5, y + 5, x + 15, y + 15);
    }

    private static void drawPencil(Graphics2D graphics, int x, int y) {
        drawLines(graphics, 3.5F, x - 16, y + 16, x - 13, y + 5, x + 7, y - 15, x + 15, y - 7, x - 5, y + 13, x - 16, y + 16);
        drawLines(graphics, 3.5F, x + 1, y - 9, x + 9, y - 1);
    }

    static void drawBin(Graphics2D graphics, int x, int y) {
        drawLines(graphics, 3.5F, x - 16, y - 10, x + 16, y - 10);
        drawLines(graphics, 3.5F, x - 6, y - 11, x - 6, y - 16, x + 6, y - 16, x + 6, y - 11);
        drawLines(graphics, 3.5F, x - 12, y - 9, x - 11, y + 16, x + 11, y + 16, x + 12, y - 9);
        drawLines(graphics, 3.0F, x - 4, y - 3, x - 4, y + 9);
        drawLines(graphics, 3.0F, x + 4, y - 3, x + 4, y + 9);
    }

    /** 벽에 걸린 액자. */
    private static void drawExhibit(Graphics2D graphics, int x, int y) {
        drawLines(graphics, 3.0F, x - 8, y - 9, x, y - 17, x + 8, y - 9);
        drawLines(graphics, 3.5F, x - 16, y - 8, x + 16, y - 8, x + 16, y + 15, x - 16, y + 15, x - 16, y - 8);
        drawLines(graphics, 3.0F, x - 10, y + 9, x - 3, y + 1, x + 2, y + 6, x + 6, y + 2, x + 11, y + 9);
    }

    private static BufferedImage scale(BufferedImage source, int side, Object interpolation) {
        BufferedImage image = new BufferedImage(side, side, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(WHITE);
        graphics.fillRect(0, 0, side, side);
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, interpolation);
        graphics.drawImage(source, 0, 0, side, side, null);
        graphics.dispose();
        return image;
    }

    static Graphics2D graphics(BufferedImage image) {
        Graphics2D graphics = image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        return graphics;
    }
}
