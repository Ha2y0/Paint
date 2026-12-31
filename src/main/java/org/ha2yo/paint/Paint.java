package org.ha2yo.paint;

import org.bukkit.plugin.java.JavaPlugin;
import org.ha2yo.paint.api.PaintService;

public final class Paint extends JavaPlugin {
    private PaintApplication application;

    private org.ha2yo.paint.service.HandPaletteService handPalettes;

    public org.ha2yo.paint.service.HandPaletteService handPalettes() { return handPalettes; }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        application = new PaintApplication(this);
        application.enable();
        handPalettes = new org.ha2yo.paint.service.HandPaletteService(this, application.paintService(), application.runtime().core().toolKey,
                application.runtime().drawing().brushRadii,
                application::handPaletteYields,
                org.ha2yo.paint.api.PaintPaletteMode.HAND);
        ((org.ha2yo.paint.runtime.DefaultPaintService) application.paintService()).handPalettes(handPalettes);
        handPalettes.start();
    }

    @Override
    public void onDisable() {
        if (application == null) {
            return;
        }

        if (handPalettes != null) {
            handPalettes.stop();
            handPalettes = null;
        }
        application.disable();
        application = null;
    }

    public PaintApplication application() { return application; }

    public PaintService paintService() {
        return application == null ? null : application.paintService();
    }
}