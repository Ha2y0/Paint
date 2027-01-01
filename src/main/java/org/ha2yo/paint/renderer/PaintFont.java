package org.ha2yo.paint.renderer;

import java.awt.Font;
import java.awt.FontFormatException;
import java.io.IOException;
import java.io.InputStream;

/** 판에 쓰는 글꼴. 서버에 한글 글꼴이 없어도 보이게 플러그인에 든 글꼴을 쓴다. */
public final class PaintFont {
    private static final Font OWN = load();

    private PaintFont() {
    }

    /** 든 글꼴에 없는 글자가 더 많으면 서버의 글꼴로 그린다. */
    public static Font of(String text, int style, int size) {
        Font server = new Font(Font.DIALOG, style, size);
        return OWN == null || shown(OWN, text) < shown(server, text) ? server : OWN.deriveFont((float) size);
    }

    private static long shown(Font font, String text) {
        return text.codePoints().filter(font::canDisplay).count();
    }

    private static Font load() {
        try (InputStream file = PaintFont.class.getResourceAsStream("/font/Pretendard-SemiBold.ttf")) {
            return file == null ? null : Font.createFont(Font.TRUETYPE_FONT, file);
        } catch (IOException | FontFormatException | RuntimeException e) {
            return null;
        }
    }
}
