package com.pearhub.hud.modules;

import com.pearhub.core.config.ModuleConfig;
import com.pearhub.hud.HUDModule;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;

import java.util.Locale;

/**
 * Displays the distance (in blocks) of the player's last melee attack with configurable
 * decimal places, timeout reset, and optional auto-hide when idle.
 */
public class ReachDisplayModule extends HUDModule {

    private double lastReach = 0.0D;
    private long lastHitTimeMs = 0L;

    public ReachDisplayModule() {
        super("reach", "Reach Display", "Muestra la distancia del ultimo golpe en bloques", 8.0f, 178.0f, true);
    }

    @Override
    protected void applyDefaults(ModuleConfig cfg) {
        super.applyDefaults(cfg);
        cfg.setExtra("decimals", "2");
        cfg.setExtra("timeoutSeconds", "3");
        cfg.setExtra("autoHide", "false");
    }

    @Override
    protected boolean drawsDefaultFrame() {
        return false;
    }

    public void onEntityAttack(Entity target) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null) {
            return;
        }
        Vec3 eyes = mc.thePlayer.getPosition(1.0f);
        if (eyes == null) {
            return;
        }
        double dist = -1.0D;

        if (mc.objectMouseOver != null && mc.objectMouseOver.hitVec != null
                && (target == null || mc.objectMouseOver.entityHit == target)) {
            dist = eyes.distanceTo(mc.objectMouseOver.hitVec);
        } else if (target != null && target.boundingBox != null) {
            double border = target.getCollisionBorderSize();
            AxisAlignedBB bb = target.boundingBox.expand(border, border, border);
            double cx = clamp(eyes.xCoord, bb.minX, bb.maxX);
            double cy = clamp(eyes.yCoord, bb.minY, bb.maxY);
            double cz = clamp(eyes.zCoord, bb.minZ, bb.maxZ);
            double dx = eyes.xCoord - cx;
            double dy = eyes.yCoord - cy;
            double dz = eyes.zCoord - cz;
            dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        }

        if (dist >= 0.0D) {
            lastReach = Math.max(0.0D, Math.min(6.0D, dist));
            lastHitTimeMs = System.currentTimeMillis();
        }
    }

    private double clamp(double val, double min, double max) {
        return Math.max(min, Math.min(max, val));
    }

    private boolean isTimedOut(ModuleConfig cfg) {
        if (lastHitTimeMs <= 0L) {
            return true;
        }
        int timeoutSec = Math.max(1, Math.min(10, cfg.getExtraInt("timeoutSeconds", 3)));
        return (System.currentTimeMillis() - lastHitTimeMs) > (timeoutSec * 1000L);
    }

    private int getDecimals(ModuleConfig cfg) {
        return Math.max(1, Math.min(3, cfg.getExtraInt("decimals", 2)));
    }

    private String formatText(ModuleConfig cfg, boolean editMode) {
        double value;
        if (editMode) {
            value = 2.84D;
        } else if (isTimedOut(cfg)) {
            value = 0.0D;
        } else {
            value = lastReach;
        }
        int decimals = getDecimals(cfg);
        String num = String.format(Locale.ROOT, "%." + decimals + "f", value);
        boolean showLabel = cfg.getExtraBool("showLabel", true);
        String body = showLabel ? (num + " blocks") : num;
        return applyBrackets(cfg, body);
    }

    @Override
    public float getBaseWidth() {
        ModuleConfig cfg = getConfig();
        float pad = getPadding(cfg, 6.0f);
        String preview = formatText(cfg, false);
        String sample = formatText(cfg, true);
        float maxW = Math.max(textWidth(cfg, preview), textWidth(cfg, sample));
        return Math.max(42.0f, maxW + pad * 2.0f);
    }

    @Override
    public float getBaseHeight() {
        ModuleConfig cfg = getConfig();
        float padY = Math.max(2.0f, getPadding(cfg, 5.0f) - 1.0f);
        return textHeight(cfg) + padY * 2.0f;
    }

    @Override
    protected void renderContent(ModuleConfig cfg, boolean editMode) {
        if (!editMode && cfg.getExtraBool("autoHide", false) && isTimedOut(cfg)) {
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
