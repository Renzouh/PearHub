package com.pearhub.hud.modules;

import com.pearhub.core.config.ModuleConfig;
import com.pearhub.hud.HUDModule;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;

/**
 * Counts consecutive melee hits landed on a target without taking damage or timing out.
 */
public class ComboDisplayModule extends HUDModule {

    private int combo = 0;
    private int lastTargetId = -1;
    private long lastHitCountedMs = 0L;
    private long lastAttackMs = 0L;
    private int prevHurtTime = 0;

    public ComboDisplayModule() {
        super("combo", "Combo Counter", "Cuenta golpes consecutivos en PvP sin recibir dano", 8.0f, 200.0f, true);
    }

    @Override
    protected void applyDefaults(ModuleConfig cfg) {
        super.applyDefaults(cfg);
        cfg.setExtra("timeoutSeconds", "4");
        cfg.setExtra("autoHide", "false");
    }

    @Override
    protected boolean drawsDefaultFrame() {
        return false;
    }

    public void onEntityAttack(Entity target) {
        if (!(target instanceof EntityLivingBase)) {
            return;
        }
        long now = System.currentTimeMillis();
        int entityId = target.getEntityId();
        if (entityId != lastTargetId) {
            combo = 1;
            lastTargetId = entityId;
            lastHitCountedMs = now;
        } else if ((now - lastHitCountedMs) >= 420L) {
            combo++;
            lastHitCountedMs = now;
        }
        lastAttackMs = now;
    }

    @Override
    public void onClientTick() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null) {
            combo = 0;
            lastTargetId = -1;
            prevHurtTime = 0;
            return;
        }

        int hurtTime = mc.thePlayer.hurtTime;
        if (hurtTime > 0 && prevHurtTime == 0) {
            combo = 0;
            lastTargetId = -1;
        }
        prevHurtTime = hurtTime;

        if (combo > 0) {
            int timeoutSec = Math.max(2, Math.min(10, getConfig().getExtraInt("timeoutSeconds", 4)));
            if ((System.currentTimeMillis() - lastAttackMs) > (timeoutSec * 1000L)) {
                combo = 0;
                lastTargetId = -1;
            }
        }
    }

    private String formatText(ModuleConfig cfg, boolean editMode) {
        int display = editMode ? 4 : combo;
        boolean showLabel = cfg.getExtraBool("showLabel", true);
        String body = showLabel ? (display + " Combo") : String.valueOf(display);
        return applyBrackets(cfg, body);
    }

    @Override
    public float getBaseWidth() {
        ModuleConfig cfg = getConfig();
        float pad = getPadding(cfg, 6.0f);
        return Math.max(40.0f, textWidth(cfg, formatText(cfg, false)) + pad * 2.0f);
    }

    @Override
    public float getBaseHeight() {
        ModuleConfig cfg = getConfig();
        float padY = Math.max(2.0f, getPadding(cfg, 5.0f) - 1.0f);
        return textHeight(cfg) + padY * 2.0f;
    }

    @Override
    protected void renderContent(ModuleConfig cfg, boolean editMode) {
        if (!editMode && cfg.getExtraBool("autoHide", false) && combo <= 0) {
            return;
        }
        String text = formatText(cfg, editMode);
        float w = getBaseWidth();
        float h = getBaseHeight();
        drawContinuousFrame(cfg, w, h, true);
        float padY = Math.max(2.0f, getPadding(cfg, 5.0f) - 1.0f);
        float tx = (w - textWidth(cfg, text)) * 0.5f;
        drawModuleText(cfg, text, tx, padY, resolveTextColor(cfg));
    }
}
