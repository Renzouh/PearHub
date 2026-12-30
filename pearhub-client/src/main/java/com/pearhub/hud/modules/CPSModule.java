package com.pearhub.hud.modules;

import com.pearhub.core.config.ModuleConfig;
import com.pearhub.hud.HUDManager;
import com.pearhub.hud.HUDModule;

/**
 * Displays Left and Right mouse clicks per second using a 1-second sliding window.
 */
public class CPSModule extends HUDModule {

    public CPSModule() {
        super("cps", "CPS", "Contador de clics por segundo (LMB / RMB)", 8.0f, 30.0f, true);
    }

    @Override
    protected void applyDefaults(ModuleConfig cfg) {
        super.applyDefaults(cfg);
        cfg.setExtra("showRightClick", "true");
    }

    private String formatText(ModuleConfig cfg) {
        int lmb = HUDManager.getInstance().getLeftCps();
        int rmb = HUDManager.getInstance().getRightCps();
        boolean showRight = cfg.getExtraBool("showRightClick", true);
        boolean showLabel = cfg.getExtraBool("showLabel", true);
        String body = showRight ? (lmb + " | " + rmb) : String.valueOf(lmb);
        if (showLabel) {
            body = body + " CPS";
        }
        return applyBrackets(cfg, body);
    }

    @Override
    public float getBaseWidth() {
        ModuleConfig cfg = getConfig();
        float pad = getPadding(cfg, 6.0f);
        return Math.max(40.0f, textWidth(formatText(cfg)) + pad * 2.0f);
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
