package com.pearhub.hud.modules;

import com.pearhub.core.config.ModuleConfig;
import com.pearhub.hud.HUDModule;
import net.minecraft.client.Minecraft;
import net.minecraft.util.MathHelper;
import net.minecraft.world.biome.BiomeGenBase;

/**
 * Displays player X, Y, Z coordinates (Minecraft 1.7.10 API) and optional current biome.
 */
public class CoordsModule extends HUDModule {

    private static final float LINE_GAP = 2.0f;

    public CoordsModule() {
        super("coords", "Coordenadas", "Muestra X, Y, Z y el bioma actual", 8.0f, 168.0f, true);
    }

    @Override
    protected void applyDefaults(ModuleConfig cfg) {
        super.applyDefaults(cfg);
        cfg.setExtra("showBiome", "true");
    }

    private String[] buildLines(ModuleConfig cfg) {
        Minecraft mc = Minecraft.getMinecraft();
        int x = 0;
        int y = 64;
        int z = 0;
        String biomeName = "Plains";

        if (mc != null && mc.thePlayer != null) {
            x = MathHelper.floor_double(mc.thePlayer.posX);
            double feetY = mc.thePlayer.boundingBox != null ? mc.thePlayer.boundingBox.minY : mc.thePlayer.posY;
            y = MathHelper.floor_double(feetY);
            z = MathHelper.floor_double(mc.thePlayer.posZ);
            if (mc.theWorld != null) {
                BiomeGenBase biome = mc.theWorld.getBiomeGenForCoords(x, z);
                if (biome != null && biome.biomeName != null) {
                    biomeName = biome.biomeName;
                }
            }
        }

        boolean showLabel = cfg.getExtraBool("showLabel", true);
        boolean showBiome = cfg.getExtraBool("showBiome", true);
        String lx = applyBrackets(cfg, showLabel ? ("X: " + x) : String.valueOf(x));
        String ly = applyBrackets(cfg, showLabel ? ("Y: " + y) : String.valueOf(y));
        String lz = applyBrackets(cfg, showLabel ? ("Z: " + z) : String.valueOf(z));
        if (showBiome) {
            String lb = applyBrackets(cfg, showLabel ? ("Bioma: " + biomeName) : biomeName);
            return new String[] { lx, ly, lz, lb };
        }
        return new String[] { lx, ly, lz };
    }

    @Override
    public float getBaseWidth() {
        ModuleConfig cfg = getConfig();
        float pad = getPadding(cfg, 6.0f);
        String[] lines = buildLines(cfg);
        float maxW = 44.0f;
        for (int i = 0; i < lines.length; i++) {
            float lw = textWidth(lines[i]);
            if (lw > maxW) {
                maxW = lw;
            }
        }
        return maxW + pad * 2.0f;
    }

    @Override
    public float getBaseHeight() {
        ModuleConfig cfg = getConfig();
        float padY = Math.max(2.0f, getPadding(cfg, 5.0f) - 1.0f);
        String[] lines = buildLines(cfg);
        float lh = textHeight();
        return padY * 2.0f + lines.length * lh + Math.max(0, lines.length - 1) * LINE_GAP;
    }

    @Override
    protected void renderContent(ModuleConfig cfg, boolean editMode) {
        String[] lines = buildLines(cfg);
        float pad = getPadding(cfg, 6.0f);
        float padY = Math.max(2.0f, getPadding(cfg, 5.0f) - 1.0f);
        float lh = textHeight();
        float y = padY;
        int color = resolveTextColor(cfg);
        for (int i = 0; i < lines.length; i++) {
            drawModuleText(cfg, lines[i], pad, y, color);
            y += lh + LINE_GAP;
        }
    }
}
