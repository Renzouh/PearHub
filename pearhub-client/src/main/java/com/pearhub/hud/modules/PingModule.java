package com.pearhub.hud.modules;

import com.pearhub.core.config.ModuleConfig;
import com.pearhub.hud.HUDModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiPlayerInfo;
import net.minecraft.client.network.NetHandlerPlayClient;

import java.util.List;

/**
 * Displays the player's current network latency (ms) from Minecraft 1.7.10's tablist player info.
 */
public class PingModule extends HUDModule {

    public PingModule() {
        super("ping", "Ping", "Muestra la latencia real del servidor en ms", 8.0f, 146.0f, true);
    }

    private int readPing() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null || mc.isSingleplayer()) {
            return 0;
        }
        NetHandlerPlayClient net = mc.getNetHandler();
        if (net == null || net.playerInfoList == null) {
            return 0;
        }
        String selfName = mc.thePlayer.getCommandSenderName();
        @SuppressWarnings("unchecked")
        List<GuiPlayerInfo> list = net.playerInfoList;
        for (int i = 0; i < list.size(); i++) {
            GuiPlayerInfo info = list.get(i);
            if (info != null && selfName != null && selfName.equalsIgnoreCase(info.name)) {
                return Math.max(0, info.responseTime);
            }
        }
        return 0;
    }

    private String formatText(ModuleConfig cfg) {
        int ping = readPing();
        boolean showLabel = cfg.getExtraBool("showLabel", true);
        String body = showLabel ? (ping + " ms") : String.valueOf(ping);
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
