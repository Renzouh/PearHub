package com.pearhub.hud.modules;

import com.pearhub.core.PearHub;
import com.pearhub.core.config.CustomTextConfig;
import com.pearhub.core.config.PearHubProfile;
import com.pearhub.font.FontManager;
import com.pearhub.ui.UiDrawHelper;
import org.lwjgl.opengl.GL11;

import java.util.Collections;
import java.util.List;

/**
 * Renders all user-created CustomTextConfig widgets stored in PearHubProfile.customTexts,
 * supporting per-widget text, color, scale, background, and continuous border.
 */
public class CustomTextModule {

    private static final float PAD_X = 6.0f;
    private static final float PAD_Y = 4.0f;

    public List<CustomTextConfig> getWidgets() {
        PearHub hub = PearHub.getInstance();
        if (hub != null && hub.getProfileManager() != null) {
            PearHubProfile profile = hub.getProfileManager().getActiveProfile();
            if (profile != null && profile.customTexts != null) {
                return profile.customTexts;
            }
        }
        return Collections.emptyList();
    }

    public float getBaseWidth(CustomTextConfig widget) {
        String text = sanitizeText(widget);
        return Math.max(36.0f, FontManager.getInstance().getStringWidth(text) + PAD_X * 2.0f);
    }

    public float getBaseHeight(CustomTextConfig widget) {
        return FontManager.getInstance().getFontHeight() + PAD_Y * 2.0f;
    }

    public float getScaledWidth(CustomTextConfig widget) {
        return getBaseWidth(widget) * getSafeScale(widget);
    }

    public float getScaledHeight(CustomTextConfig widget) {
        return getBaseHeight(widget) * getSafeScale(widget);
    }

    public float getSafeScale(CustomTextConfig widget) {
        if (widget == null || widget.scale <= 0.0f) {
            return 1.0f;
        }
        return Math.max(0.5f, Math.min(3.0f, widget.scale));
    }

    public void renderAll(boolean editMode) {
        List<CustomTextConfig> widgets = getWidgets();
        for (int i = 0; i < widgets.size(); i++) {
            renderWidget(widgets.get(i), editMode);
        }
    }

    public void renderWidget(CustomTextConfig widget, boolean editMode) {
        if (widget == null || (!editMode && !widget.enabled)) {
            return;
        }
        String text = sanitizeText(widget);
        float scale = getSafeScale(widget);
        float w = getBaseWidth(widget);
        float h = getBaseHeight(widget);

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(widget.x, widget.y, 0.0f);
            GL11.glScalef(scale, scale, 1.0f);

            if (widget.showBackground) {
                UiDrawHelper.drawRoundedRect(0.0f, 0.0f, w, h, 3.0f, widget.backgroundColor);
            }
            FontManager.getInstance().drawString(text, PAD_X, PAD_Y, widget.textColor);
            if (widget.showBorder) {
                UiDrawHelper.drawRoundedBorder(0.0f, 0.0f, w, h, 3.0f, 1.0f, widget.borderColor);
            }
        } finally {
            GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private String sanitizeText(CustomTextConfig widget) {
        if (widget == null || widget.text == null || widget.text.isEmpty()) {
            return "Texto";
        }
        return widget.text;
    }
}
