package com.pearhub.hud.modules;

import com.pearhub.core.config.ModuleConfig;
import com.pearhub.hud.HUDManager;
import com.pearhub.hud.HUDModule;

/**
 * Displays real-time frames per second.
 */
public class FPSModule extends HUDModule {

    public FPSModule() {
        super("fps", "FPS", "Muestra los FPS actuales en tiempo real", 8.0f, 8.0f, true);
    }

    private String formatText(ModuleConfig cfg) {
        int fps = HUDManager.getInstance().getCurrentFps();
        boolean showLabel = cfg.getExtraBool("showLabel", true);
        String body = showLabel ? (fps + " FPS") : String.valueOf(fps);
        return applyBrackets(cfg, body);
    }

    @Override
    public float getBaseWidth() {
        ModuleConfig cfg = getConfig();
        float pad = getPadding(cfg, 6.0f);
        return Math.max(36.0f, textWidth(formatText(cfg)) + pad * 2.0f);
    }

    @Override
    public float getBaseHeight() {
        float padY = Math.max(2.0f, getPadding(getConfig(), 5.0f) - 1.0f);
        return textHeight() + padY * 2.0f;
    }

    @Override
    protected void renderContent(ModuleConfig cfg, boolean editMode) {
        String text = formatText(cfg);
        float w = getBaseWidth();
        float padY = Math.max(2.0f, getPadding(cfg, 5.0f) - 1.0f);
        float tx = (w - textWidth(text)) * 0.5f;
        drawModuleText(cfg, text, tx, padY, resolveTextColor(cfg));
    }
}
