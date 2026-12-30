package com.pearhub.hud.modules;

import com.pearhub.core.config.ModuleConfig;
import com.pearhub.hud.HUDModule;
import com.pearhub.ui.UiDrawHelper;
import net.minecraft.client.Minecraft;

/**
 * Displays player facing direction as either a scrolling horizontal compass bar
 * or a compact text pill with optional degree readout.
 */
public class DirectionHUDModule extends HUDModule {

    private static final float BAR_WIDTH = 128.0f;
    private static final float PX_PER_DEGREE = 0.78f;

    private static final String[] DIRECTIONS = new String[] {
            "S", "SW", "W", "NW", "N", "NE", "E", "SE"
    };

    public DirectionHUDModule() {
        super("direction", "Direction HUD", "Brujula superior o direccion cardinal con grados", 185.0f, 8.0f, true);
    }

    @Override
    protected void applyDefaults(ModuleConfig cfg) {
        super.applyDefaults(cfg);
        cfg.setExtra("style", "bar"); // "bar" | "text"
        cfg.setExtra("showDegrees", "true");
    }

    private float readNormalizedYaw() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null) {
            return 180.0f; // North preview
        }
        return ((mc.thePlayer.rotationYaw % 360.0f) + 360.0f) % 360.0f;
    }

    private String getCardinalLabel(float yaw) {
        int idx = Math.round(yaw / 45.0f) % 8;
        return DIRECTIONS[idx];
    }

    private boolean isBarStyle(ModuleConfig cfg) {
        return !"text".equalsIgnoreCase(cfg.getExtra("style", "bar"));
    }

    @Override
    public boolean supportsLabelToggle() {
        return !isBarStyle(getConfig());
    }

    @Override
    public boolean supportsBrackets() {
        return !isBarStyle(getConfig());
    }

    private String formatTextMode(ModuleConfig cfg, float yaw) {
        String dir = getCardinalLabel(yaw);
        boolean showLabel = cfg.getExtraBool("showLabel", true);
        boolean showDeg = cfg.getExtraBool("showDegrees", true);
        String body = dir + (showDeg ? (" (" + Math.round(yaw) + "\u00b0)") : "");
        if (showLabel) {
            body = "Facing: " + body;
        }
        return applyBrackets(cfg, body);
    }

    @Override
    public float getBaseWidth() {
        ModuleConfig cfg = getConfig();
        if (isBarStyle(cfg)) {
            return BAR_WIDTH;
        }
        float pad = getPadding(cfg, 6.0f);
        return Math.max(40.0f, textWidth(cfg, formatTextMode(cfg, readNormalizedYaw())) + pad * 2.0f);
    }

    @Override
    public float getBaseHeight() {
        ModuleConfig cfg = getConfig();
        float padY = Math.max(2.0f, getPadding(cfg, 5.0f) - 1.0f);
        float fh = textHeight(cfg);
        if (isBarStyle(cfg)) {
            boolean showDeg = cfg.getExtraBool("showDegrees", true);
            return padY + fh + 4.0f + (showDeg ? (fh * 0.75f + 2.0f) : 0.0f) + Math.max(2.0f, padY - 1.0f);
        }
        return fh + padY * 2.0f;
    }

    @Override
    protected void renderContent(ModuleConfig cfg, boolean editMode) {
        float yaw = readNormalizedYaw();
        int fg = resolveTextColor(cfg);
        boolean shadow = useTextShadow(cfg);
        boolean showDeg = cfg.getExtraBool("showDegrees", true);

        if (!isBarStyle(cfg)) {
            String text = formatTextMode(cfg, yaw);
            float w = getBaseWidth();
            float padY = Math.max(2.0f, getPadding(cfg, 5.0f) - 1.0f);
            float tx = (w - textWidth(cfg, text)) * 0.5f;
            drawModuleText(cfg, text, tx, padY, fg);
            return;
        }

        float w = BAR_WIDTH;
        float centerX = w * 0.5f;
        float padX = 8.0f;
        float padY = Math.max(2.0f, getPadding(cfg, 5.0f) - 1.0f);
        float fh = textHeight(cfg);
        float halfSpan = centerX - padX;
        int accent = cfg.getExtraBool("chroma", false) ? getChromaColor(0L) : 0xFF76C945;

        // Center top indicator tick
        UiDrawHelper.drawRect(centerX - 0.5f, 1.0f, 1.0f, 3.0f, accent);

        // Draw tick dots every 15 degrees and direction labels every 45 degrees inside the bar bounds
        for (int deg = 0; deg < 360; deg += 15) {
            float diff = ((deg - yaw + 540.0f) % 360.0f) - 180.0f;
            float mx = centerX + diff * PX_PER_DEGREE;
            if (mx < padX || mx > w - padX) {
                continue;
            }
            float edgeRatio = Math.abs(mx - centerX) / Math.max(1.0f, halfSpan);
            float fade = Math.max(0.2f, Math.min(1.0f, 1.25f - edgeRatio));
            int alpha = Math.round(fade * 255.0f);

            if (deg % 45 == 0) {
                String label = DIRECTIONS[deg / 45];
                boolean cardinal = (deg % 90 == 0);
                int baseColor = cardinal ? accent : fg;
                drawModuleCenteredText(cfg, label, mx, padY + 2.0f,
                        UiDrawHelper.withAlpha(baseColor, alpha), shadow && fade > 0.55f);
            } else {
                UiDrawHelper.drawRect(mx - 0.5f, padY + 2.0f + fh * 0.45f, 1.0f, 2.5f,
                        UiDrawHelper.withAlpha(fg, Math.round(alpha * 0.45f)));
            }
        }

        if (showDeg) {
            String readout = getCardinalLabel(yaw) + " " + Math.round(yaw) + "\u00b0";
            org.lwjgl.opengl.GL11.glPushMatrix();
            float subScale = 0.72f;
            float subY = padY + fh + 4.0f;
            org.lwjgl.opengl.GL11.glTranslatef(centerX, subY, 0.0f);
            org.lwjgl.opengl.GL11.glScalef(subScale, subScale, 1.0f);
            drawModuleCenteredText(cfg, readout, 0.0f, 0.0f, fg, shadow);
            org.lwjgl.opengl.GL11.glPopMatrix();
        }
    }
}
