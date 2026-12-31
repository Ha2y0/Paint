package org.ha2yo.paint.renderer;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;

import static org.ha2yo.paint.renderer.GalleryBoardPainter.DARK;
import static org.ha2yo.paint.renderer.GalleryBoardPainter.SOFT_ON_DARK;
import static org.ha2yo.paint.renderer.GalleryBoardPainter.WHITE;
import static org.ha2yo.paint.renderer.GalleryBoardPainter.drawBin;
import static org.ha2yo.paint.renderer.GalleryBoardPainter.drawLines;
import static org.ha2yo.paint.renderer.GalleryBoardPainter.graphics;

/** /paint 메뉴와 자리 조작판. 어두운 판에 아이콘과 이름을 늘 같이 보인다. 결과는 버튼 하나에 한 칸. */
public final class MenuBoardPainter {
    private static final int SIZE = 128;
    private static final Color ARMED = new Color(220, 0, 0);

    private MenuBoardPainter() {
    }

    public static BufferedImage[] mainMenu(boolean confirmRemove) {
        return new BufferedImage[]{
                button(Icon.NEW, "새 캔버스", false),
                button(Icon.SAVE, "저장", false),
                button(Icon.PICTURES, "내 그림", false),
                button(Icon.UNHANG, "전시 제거", false),
                button(Icon.BIN, confirmRemove ? "한 번 더" : "캔버스 삭제", confirmRemove),
                button(Icon.CLOSE, "닫기", false)
        };
    }

    public static BufferedImage[] station(boolean confirmRemove) {
        return new BufferedImage[]{
                button(Icon.SAVE, "저장", false),
                button(Icon.CLOCK, "임시저장", false),
                button(Icon.CLOSE, confirmRemove ? "한 번 더" : "지우고 끝내기", confirmRemove)
        };
    }

    /** 숫자는 빼기 칸과 더하기 칸의 가운데에 걸친다. */
    public static BufferedImage[] canvasSize(int width, int height) {
        BufferedImage[] across = stepper("가로", width);
        BufferedImage[] down = stepper("세로", height);
        return new BufferedImage[]{across[0], across[1], down[0], down[1],
                button(Icon.CHECK, "만들기", false), button(Icon.BACK, "뒤로", false)};
    }

    private static BufferedImage[] stepper(String name, int value) {
        BufferedImage both = new BufferedImage(SIZE * 2, SIZE, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = board(both, DARK);
        drawLines(graphics, 3.5F, 28, 64, 52, 64);
        drawLines(graphics, 3.5F, 204, 64, 228, 64);
        drawLines(graphics, 3.5F, 216, 52, 216, 76);
        drawCentered(graphics, String.valueOf(value), SIZE, 76, 46);
        graphics.setColor(SOFT_ON_DARK);
        drawCentered(graphics, name, SIZE, 34, 20);
        graphics.dispose();
        return new BufferedImage[]{both.getSubimage(0, 0, SIZE, SIZE), both.getSubimage(SIZE, 0, SIZE, SIZE)};
    }

    private static BufferedImage button(Icon icon, String name, boolean armed) {
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = board(image, armed ? ARMED : DARK);
        drawIcon(graphics, icon, SIZE / 2, 50);
        drawCentered(graphics, name, SIZE / 2, 98, 21);
        graphics.dispose();
        return image;
    }

    private static Graphics2D board(BufferedImage image, Color color) {
        Graphics2D graphics = graphics(image);
        graphics.setColor(color);
        graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
        graphics.setColor(WHITE);
        return graphics;
    }

    /** 칸보다 긴 이름은 들어갈 때까지 줄인다. */
    private static void drawCentered(Graphics2D graphics, String text, int center, int middle, int size) {
        java.awt.Font font = new java.awt.Font(java.awt.Font.DIALOG, java.awt.Font.BOLD, size);
        while (size > 12 && graphics.getFontMetrics(font).stringWidth(text) > SIZE - 10) {
            font = font.deriveFont((float) --size);
        }
        graphics.setFont(font);
        java.awt.FontMetrics metrics = graphics.getFontMetrics();
        graphics.drawString(text, center - metrics.stringWidth(text) / 2, GalleryBoardPainter.baseline(metrics, middle));
    }

    private static void drawIcon(Graphics2D graphics, Icon icon, int x, int y) {
        float line = 3.5F;
        switch (icon) {
            case NEW -> {
                drawLines(graphics, line, x + 4, y + 16, x - 13, y + 16, x - 13, y - 16, x + 13, y - 16, x + 13, y + 1);
                drawLines(graphics, line, x + 13, y + 8, x + 13, y + 22);
                drawLines(graphics, line, x + 6, y + 15, x + 20, y + 15);
            }
            case SAVE -> {
                drawLines(graphics, line, x, y - 17, x, y + 6);
                drawLines(graphics, line, x - 9, y - 3, x, y + 6, x + 9, y - 3);
                drawLines(graphics, line, x - 16, y + 7, x - 16, y + 16, x + 16, y + 16, x + 16, y + 7);
            }
            case PICTURES -> {
                graphics.setStroke(new BasicStroke(line));
                for (int index = 0; index < 4; index++) {
                    graphics.draw(new RoundRectangle2D.Double(x - 15 + index % 2 * 17, y - 15 + index / 2 * 17, 13, 13, 3, 3));
                }
            }
            case UNHANG -> {
                drawLines(graphics, 3.0F, x - 8, y - 9, x, y - 17, x + 8, y - 9);
                drawLines(graphics, line, x - 16, y - 8, x + 16, y - 8, x + 16, y + 15, x - 16, y + 15, x - 16, y - 8);
                drawLines(graphics, 3.0F, x - 6, y - 2, x + 6, y + 9);
                drawLines(graphics, 3.0F, x + 6, y - 2, x - 6, y + 9);
            }
            case BIN -> drawBin(graphics, x, y);
            case CLOSE -> {
                drawLines(graphics, line, x - 13, y - 13, x + 13, y + 13);
                drawLines(graphics, line, x + 13, y - 13, x - 13, y + 13);
            }
            case CLOCK -> {
                graphics.setStroke(new BasicStroke(line));
                graphics.draw(new Ellipse2D.Double(x - 16, y - 16, 32, 32));
                drawLines(graphics, line, x, y - 9, x, y, x + 7, y + 4);
            }
            case CHECK -> drawLines(graphics, line, x - 15, y + 1, x - 4, y + 12, x + 15, y - 11);
            case BACK -> drawLines(graphics, line, x + 6, y - 15, x - 8, y, x + 6, y + 15);
        }
    }

    private enum Icon {
        NEW, SAVE, PICTURES, UNHANG, BIN, CLOSE, CLOCK, CHECK, BACK
    }
}
