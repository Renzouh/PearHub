package com.pearhub.hud;

import com.pearhub.core.PearHub;
import com.pearhub.core.config.ModuleConfig;
import com.pearhub.core.config.PearHubProfile;
import com.pearhub.font.FontManager;
import com.pearhub.ui.UiDrawHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import org.lwjgl.opengl.GL11;

import java.awt.Color;
import java.util.Locale;

/**
 * Base class for all PearHub HUD modules. Reads and writes its persistent state from
 * PearHubProfile.modules using its canonical key, and supports background, scaling,
 * and an optional continuous border around the full module rectangle.
 */
public abstract class HUDModule {

    protected final String id;
    protected final String displayName;
    protected final String description;
    protected final float defaultX;
    protected final float defaultY;
    protected final boolean defaultEnabled;

    protected HUDModule(String id, String displayName, String description, float defaultX, float defaultY, boolean defaultEnabled) {
        this.id = id;
        this.displayName = displayName;
        this.description = description;
        this.defaultX = defaultX;
        this.defaultY = defaultY;
        this.defaultEnabled = defaultEnabled;
    }

    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getDescription() {
        return description;
    }

    public ModuleConfig getConfig() {
        PearHub hub = PearHub.getInstance();
        if (hub != null && hub.getProfileManager() != null) {
            PearHubProfile profile = hub.getProfileManager().getActiveProfile();
            if (profile != null) {
                boolean existed = profile.modules != null && profile.modules.containsKey(id);
                ModuleConfig cfg = profile.getOrCreateModule(id);
                if (!existed) {
                    applyDefaults(cfg);
                }
                if (cfg.scale <= 0.0f) {
                    cfg.scale = 1.0f;
                }
                if (cfg.borderThickness <= 0.0f) {
                    cfg.borderThickness = 1.0f;
                }
                return cfg;
            }
        }
        ModuleConfig fallback = new ModuleConfig();
        applyDefaults(fallback);
        return fallback;
    }

    protected void applyDefaults(ModuleConfig cfg) {
        cfg.enabled = defaultEnabled;
        cfg.x = defaultX;
        cfg.y = defaultY;
        cfg.scale = 1.0f;
        cfg.textColor = 0xFFF4F7F4;
        cfg.backgroundColor = 0xAA0E110E;
        cfg.showBackground = true;
        cfg.showBorder = false;
        cfg.borderColor = 0xFF76C945;
        cfg.borderThickness = 1.0f;
        cfg.setExtra("chroma", "false");
        cfg.setExtra("textShadow", "true");
        if (supportsBrackets()) {
            cfg.setExtra("brackets", "false");
        }
        if (supportsLabelToggle()) {
            cfg.setExtra("showLabel", "true");
        }
        if (supportsPadding()) {
            cfg.setExtra("padding", "5");
        }
        cfg.setExtra("font", FontManager.INHERIT_GLOBAL);
    }

    public boolean supportsLabelToggle() {
        return true;
    }

    public boolean supportsBrackets() {
        return true;
    }

    public boolean supportsPadding() {
        return true;
    }

    public String getBorderOptionLabel() {
        return "Borde";
    }

    public void resetToDefaults() {
        ModuleConfig cfg = getConfig();
        if (cfg.extras != null) {
            cfg.extras.clear();
        }
        applyDefaults(cfg);
    }

    public static int getChromaColor(long offsetMs) {
        float hue = ((System.currentTimeMillis() + offsetMs) % 4000L) / 4000.0f;
        return 0xFF000000 | (Color.HSBtoRGB(hue, 0.78f, 1.0f) & 0x00FFFFFF);
    }

    protected int resolveTextColor(ModuleConfig cfg) {
        if (cfg.getExtraBool("chroma", false)) {
            return getChromaColor(0L);
        }
        return cfg.textColor;
    }

    protected float getPadding(ModuleConfig cfg, float fallback) {
        String raw = cfg.getExtra("padding", null);
        if (raw == null || raw.trim().isEmpty()) {
            return fallback;
        }
        try {
            return Math.max(2.0f, Math.min(12.0f, Float.parseFloat(raw.trim())));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    protected boolean useTextShadow(ModuleConfig cfg) {
        return cfg.getExtraBool("textShadow", FontManager.getInstance().getActiveFontConfig().shadow);
    }

    protected String applyBrackets(ModuleConfig cfg, String text) {
        if (cfg.getExtraBool("brackets", false)) {
            return "[" + text + "]";
        }
        return text;
    }

    public String getModuleFont(ModuleConfig cfg) {
        if (cfg == null) {
            return FontManager.INHERIT_GLOBAL;
        }
        String raw = cfg.getExtra("font", FontManager.INHERIT_GLOBAL);
        return (raw == null || raw.trim().isEmpty()) ? FontManager.INHERIT_GLOBAL : raw.trim();
    }

    protected void drawModuleText(ModuleConfig cfg, String text, float x, float y, int color) {
        FontManager.getInstance().drawString(getModuleFont(cfg), text, x, y, color, useTextShadow(cfg));
    }

    protected void drawModuleCenteredText(ModuleConfig cfg, String text, float x, float y, int color) {
        FontManager.getInstance().drawCenteredString(getModuleFont(cfg), text, x, y, color, useTextShadow(cfg));
    }

    protected void drawModuleCenteredText(ModuleConfig cfg, String text, float x, float y, int color, boolean shadow) {
        FontManager.getInstance().drawCenteredString(getModuleFont(cfg), text, x, y, color, shadow);
    }

    public boolean isEnabled() {
        return getConfig().enabled;
    }

    public void setEnabled(boolean enabled) {
        getConfig().enabled = enabled;
    }

    private float[] resolveScreenBounds() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && mc.displayWidth > 0 && mc.displayHeight > 0) {
            ScaledResolution sr = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
            return new float[] { sr.getScaledWidth(), sr.getScaledHeight() };
        }
        return null;
    }

    private Float parseAnchor(ModuleConfig cfg, String key) {
        if (cfg == null || cfg.extras == null) {
            return null;
        }
        String raw = cfg.extras.get(key);
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        try {
            float val = Float.parseFloat(raw.trim());
            if (Float.isNaN(val) || Float.isInfinite(val)) {
                return null;
            }
            return Math.max(0.0f, Math.min(1.0f, val));
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public float getX() {
        ModuleConfig cfg = getConfig();
        float[] bounds = resolveScreenBounds();
        if (bounds == null) {
            return cfg.x;
        }
        float availW = Math.max(0.0f, bounds[0] - getScaledWidth());
        Float anchorX = parseAnchor(cfg, "anchorX");
        if (anchorX != null) {
            return anchorX.floatValue() * availW;
        }
        return Math.max(0.0f, Math.min(availW, cfg.x));
    }

    public float getY() {
        ModuleConfig cfg = getConfig();
        float[] bounds = resolveScreenBounds();
        if (bounds == null) {
            return cfg.y;
        }
        float availH = Math.max(0.0f, bounds[1] - getScaledHeight());
        Float anchorY = parseAnchor(cfg, "anchorY");
        if (anchorY != null) {
            return anchorY.floatValue() * availH;
        }
        return Math.max(0.0f, Math.min(availH, cfg.y));
    }

    public void setPosition(float x, float y) {
        ModuleConfig cfg = getConfig();
        cfg.x = x;
        cfg.y = y;
        float[] bounds = resolveScreenBounds();
        if (bounds != null) {
            float availW = bounds[0] - getScaledWidth();
            float availH = bounds[1] - getScaledHeight();
            float ax = availW > 1.0f ? Math.max(0.0f, Math.min(1.0f, x / availW)) : 0.0f;
            float ay = availH > 1.0f ? Math.max(0.0f, Math.min(1.0f, y / availH)) : 0.0f;
            cfg.setExtra("anchorX", String.format(Locale.ROOT, "%.4f", ax));
            cfg.setExtra("anchorY", String.format(Locale.ROOT, "%.4f", ay));
        }
    }

    public float getScale() {
        float s = getConfig().scale;
        return s <= 0.0f ? 1.0f : Math.max(0.5f, Math.min(3.0f, s));
    }

    public void setScale(float scale) {
        getConfig().scale = Math.max(0.5f, Math.min(3.0f, scale));
    }

    public abstract float getBaseWidth();

    public abstract float getBaseHeight();

    public float getScaledWidth() {
        return getBaseWidth() * getScale();
    }

    public float getScaledHeight() {
        return getBaseHeight() * getScale();
    }

    /**
     * When true, render() automatically draws the background and continuous border around
     * (0, 0, getBaseWidth(), getBaseHeight()). Modules with dynamic/conditional layouts
     * (e.g. Keystrokes, Scoreboard, Potions) can override to false and call drawModuleFrame().
     */
    protected boolean drawsDefaultFrame() {
        return true;
    }

    /**
     * When true, the module renders borders on its individual elements (e.g. per key in Keystrokes)
     * instead of an enclosing outer rectangle border.
     */
    protected boolean usesPerElementBorder() {
        return false;
    }

    public final void render(boolean editMode) {
        ModuleConfig cfg = getConfig();
        if (!editMode && !cfg.enabled) {
            return;
        }
        float scale = getScale();

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(getX(), getY(), 0.0f);
            GL11.glScalef(scale, scale, 1.0f);

            if (drawsDefaultFrame()) {
                float w = getBaseWidth();
                float h = getBaseHeight();
                if (cfg.showBackground) {
                    UiDrawHelper.drawRoundedRect(0.0f, 0.0f, w, h, 3.0f, cfg.backgroundColor);
                }
                renderContent(cfg, editMode);
                if (cfg.showBorder && !usesPerElementBorder()) {
                    UiDrawHelper.drawRoundedBorder(0.0f, 0.0f, w, h, 3.0f,
                            Math.max(1.0f, cfg.borderThickness), cfg.borderColor);
                }
            } else {
                renderContent(cfg, editMode);
            }
        } finally {
            GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    protected void drawContinuousFrame(ModuleConfig cfg, float w, float h, boolean drawBg) {
        if (drawBg && cfg.showBackground) {
            UiDrawHelper.drawRoundedRect(0.0f, 0.0f, w, h, 3.0f, cfg.backgroundColor);
        }
        if (cfg.showBorder && !usesPerElementBorder()) {
            UiDrawHelper.drawRoundedBorder(0.0f, 0.0f, w, h, 3.0f,
                    Math.max(1.0f, cfg.borderThickness), cfg.borderColor);
        }
    }

    protected abstract void renderContent(ModuleConfig cfg, boolean editMode);

    protected void drawText(String text, float x, float y, int color) {
        ModuleConfig cfg = getConfig();
        FontManager.getInstance().drawString(getModuleFont(cfg), text, x, y, color, useTextShadow(cfg));
    }

    protected float textWidth(String text) {
        return textWidth(getConfig(), text);
    }

    protected float textWidth(ModuleConfig cfg, String text) {
        return FontManager.getInstance().getStringWidth(getModuleFont(cfg), text);
    }

    protected float textHeight() {
        return textHeight(getConfig());
    }

    protected float textHeight(ModuleConfig cfg) {
        return FontManager.getInstance().getFontHeight(getModuleFont(cfg));
    }

    public void onClientTick() {
        // Optional hook for stateful modules (e.g. ToggleSprint)
    }
}
