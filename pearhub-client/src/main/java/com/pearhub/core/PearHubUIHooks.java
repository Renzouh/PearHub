package com.pearhub.core;

import com.pearhub.core.config.PearHubProfile;

public final class PearHubUIHooks {
    public interface ClientUIBridge {
        void openMainScreen();
        void openHudEditor();
        void openCrosshairPainter();
        void onProfileLoaded(PearHubProfile profile);
        void onThemeChanged(ThemeManager.Theme theme);
    }
    private static ClientUIBridge ui;
    public static void register(ClientUIBridge bridge){ ui=bridge; }
    public static ClientUIBridge getBridge(){ return ui; }
    public static void openMainScreen(){ if(ui!=null) ui.openMainScreen(); }
    public static void openHudEditor(){ if(ui!=null) ui.openHudEditor(); }
    public static void openCrosshairPainter(){ if(ui!=null) ui.openCrosshairPainter(); }
    public static void notifyProfileLoaded(PearHubProfile p){ if(ui!=null) ui.onProfileLoaded(p); }
    public static void notifyThemeChanged(ThemeManager.Theme t){ if(ui!=null) ui.onThemeChanged(t); }

    public interface ClientEventListener {
        void onClientTick();
        void onRenderFrame();
        void onMouseButton(int button, boolean pressed);
        void onKeyInput(int keyCode, boolean pressed);
        void onEntityAttack(net.minecraft.entity.Entity target);
        void onRenderOverlayPre(float partialTicks);
        void onRenderOverlayPost(float partialTicks);
        boolean shouldCancelVanillaCrosshair();
    }
    private static ClientEventListener listener;
    public static void registerEventListener(ClientEventListener value){ listener=value; }
    public static ClientEventListener getEventListener(){ return listener; }
    public static void dispatchClientTick(){ if(listener!=null) listener.onClientTick(); }
    public static void dispatchRenderFrame(){ if(listener!=null) listener.onRenderFrame(); }
    public static void dispatchMouseButton(int button, boolean pressed){ if(listener!=null) listener.onMouseButton(button, pressed); }
    public static void dispatchKeyInput(int keyCode, boolean pressed){ if(listener!=null) listener.onKeyInput(keyCode, pressed); }
    public static void dispatchEntityAttack(net.minecraft.entity.Entity target){ if(listener!=null) listener.onEntityAttack(target); }
    public static void dispatchRenderOverlayPre(float partialTicks){ if(listener!=null) listener.onRenderOverlayPre(partialTicks); }
    public static void dispatchRenderOverlayPost(float partialTicks){ if(listener!=null) listener.onRenderOverlayPost(partialTicks); }
    public static boolean shouldCancelVanillaCrosshair(){
        return listener!=null && listener.shouldCancelVanillaCrosshair();
    }
}
