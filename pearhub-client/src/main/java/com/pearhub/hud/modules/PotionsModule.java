package com.pearhub.hud.modules;

import com.pearhub.core.config.ModuleConfig;
import com.pearhub.hud.HUDModule;
import com.pearhub.ui.UiDrawHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Displays active potion effects with 18x18 vanilla icons, name/level, and remaining mm:ss duration.
 */
public class PotionsModule extends HUDModule {

    private static final float ICON_SIZE = 18.0f;
    private static final float ROW_HEIGHT = 22.0f;

    private float cachedWidth = 108.0f;
    private float cachedHeight = 54.0f;

    public PotionsModule() {
        super("potions", "Pociones", "Muestra efectos activos con icono, nivel y duracion", 8.0f, 328.0f, true);
    }

    @Override
    protected void applyDefaults(ModuleConfig cfg) {
        super.applyDefaults(cfg);
        cfg.setExtra("showIcon", "true");
        cfg.setExtra("showLabel", "true");
        cfg.setExtra("showDuration", "true");
    }

    @Override
    public boolean supportsLabelToggle() {
        return false;
    }

    @Override
    public boolean supportsBrackets() {
        return false;
    }

    @Override
    protected boolean drawsDefaultFrame() {
        return false;
    }

    @Override
    public float getBaseWidth() {
        return cachedWidth;
    }

    @Override
    public float getBaseHeight() {
        return cachedHeight;
    }

    @SuppressWarnings("unchecked")
    private List<PotionEffect> collectEffects(boolean editMode) {
        List<PotionEffect> list = new ArrayList<PotionEffect>();
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && mc.thePlayer != null) {
            Collection<PotionEffect> active = mc.thePlayer.getActivePotionEffects();
            if (active != null) {
                list.addAll(active);
            }
        }
        if (list.isEmpty() && editMode) {
            list.add(new PotionEffect(Potion.moveSpeed.id, 3600, 1));
            list.add(new PotionEffect(Potion.fireResistance.id, 6400, 0));
        }
        return list;
    }

    @Override
    protected void renderContent(ModuleConfig cfg, boolean editMode) {
        List<PotionEffect> effects = collectEffects(editMode);
        if (effects.isEmpty()) {
            return;
        }

        float pad = getPadding(cfg, 5.0f);
        boolean showIcon = cfg.getExtraBool("showIcon", true);
        boolean showLabel = cfg.getExtraBool("showLabel", true);
        boolean showDuration = cfg.getExtraBool("showDuration", true);

        float maxTextW = (showLabel || showDuration) ? 36.0f : 0.0f;
        String[] titles = new String[effects.size()];
        String[] durations = new String[effects.size()];

        for (int i = 0; i < effects.size(); i++) {
            PotionEffect effect = effects.get(i);
            Potion potion = resolvePotion(effect.getPotionID());
            String name = potion != null ? I18n.format(potion.getName()) : ("Effect #" + effect.getPotionID());
            String roman = toRoman(effect.getAmplifier() + 1);
            titles[i] = roman.isEmpty() ? name : (name + " " + roman);
            durations[i] = Potion.getDurationString(effect);

            if (showLabel) {
                maxTextW = Math.max(maxTextW, textWidth(titles[i]));
            }
            if (showDuration) {
                maxTextW = Math.max(maxTextW, textWidth(durations[i]));
            }
        }

        float textOffset = showIcon ? (ICON_SIZE + 5.0f) : 0.0f;
        float w = pad * 2.0f + textOffset + maxTextW;
        float rowH = showIcon ? ROW_HEIGHT : (showLabel && showDuration ? textHeight() * 2.0f + 4.0f : textHeight() + 4.0f);
        float h = pad * 2.0f + effects.size() * rowH;
        cachedWidth = Math.max(24.0f, w);
        cachedHeight = h;

        if (cfg.showBackground) {
            UiDrawHelper.drawRoundedRect(0.0f, 0.0f, cachedWidth, h, 3.0f, cfg.backgroundColor);
        }

        Minecraft mc = Minecraft.getMinecraft();
        float y = pad;
        float fh = textHeight();
        int fg = resolveTextColor(cfg);

        for (int i = 0; i < effects.size(); i++) {
            PotionEffect effect = effects.get(i);
            Potion potion = resolvePotion(effect.getPotionID());

            if (showIcon && potion != null && potion.hasStatusIcon() && mc != null && mc.getTextureManager() != null) {
                drawPotionIcon(mc, pad, y + 2.0f, potion.getStatusIconIndex());
            }

            float textX = pad + textOffset;
            if (showLabel && showDuration) {
                drawModuleText(cfg, titles[i], textX, y + 1.0f, fg);
                int timeColor = effect.getDuration() < 200 ? 0xFFEB5757 : 0xFF9BA89B;
                drawModuleText(cfg, durations[i], textX, y + fh + 2.0f, timeColor);
            } else if (showLabel) {
                drawModuleText(cfg, titles[i], textX, y + (rowH - fh) * 0.5f, fg);
            } else if (showDuration) {
                int timeColor = effect.getDuration() < 200 ? 0xFFEB5757 : fg;
                drawModuleText(cfg, durations[i], textX, y + (rowH - fh) * 0.5f, timeColor);
            }
            y += rowH;
        }

        if (cfg.showBorder) {
            UiDrawHelper.drawRoundedBorder(0.0f, 0.0f, cachedWidth, h, 3.0f,
                    Math.max(1.0f, cfg.borderThickness), cfg.borderColor);
        }
    }

    private Potion resolvePotion(int id) {
        if (id >= 0 && id < Potion.potionTypes.length) {
            return Potion.potionTypes[id];
        }
        return null;
    }

    private void drawPotionIcon(Minecraft mc, float x, float y, int iconIndex) {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT | GL11.GL_TEXTURE_BIT);
        try {
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);

            if (!UiDrawHelper.safeBindTexture(mc, UiDrawHelper.INVENTORY_TEXTURE)) {
                return;
            }
            float u = (iconIndex % 8) * 18.0f;
            float v = 198.0f + (iconIndex / 8) * 18.0f;
            UiDrawHelper.drawTexturedRect(x, y, u, v, 18.0f, 18.0f, 256.0f, 256.0f);
        } finally {
            GL11.glColor4f(1.0f, 1.0f, 1.0f, 1.0f);
            GL11.glPopAttrib();
        }
    }

    private String toRoman(int level) {
        switch (level) {
            case 1: return "I";
            case 2: return "II";
            case 3: return "III";
            case 4: return "IV";
            case 5: return "V";
            default: return level > 5 ? String.valueOf(level) : "";
        }
    }
}
