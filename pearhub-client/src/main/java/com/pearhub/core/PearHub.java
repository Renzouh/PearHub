package com.pearhub.core;

import com.pearhub.core.config.FpsNetworkConfig;
import com.pearhub.core.input.RawInputManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import org.lwjgl.input.Keyboard;
import java.io.File;

public class PearHub {
    public static final String MOD_ID="pearhub", MOD_NAME="PearHub", VERSION="1.0.0";
    private static PearHub instance;
    private static final FpsNetworkConfig defaults=new FpsNetworkConfig();
    private ProfileManager profiles;
    private final ThemeManager themes=new ThemeManager();
    private final RawInputManager input=new RawInputManager();
    private KeyBinding key;
    public static PearHub getInstance(){ return instance; }
    public static FpsNetworkConfig fps(){
        return instance==null || instance.profiles==null?defaults:instance.profiles.getActiveProfile().fpsNetwork;
    }
    public File getPearHubDir(){ return new File(Minecraft.getMinecraft().mcDataDir,"pearhub"); }
    public File getProfilesDir(){ return new File(getPearHubDir(),"profiles"); }
    public File getFontsDir(){ return new File(getPearHubDir(),"fonts"); }
    public File getCrosshairsDir(){ return new File(getPearHubDir(),"crosshairs"); }
    public ProfileManager getProfileManager(){ return profiles; }
    public ThemeManager getThemeManager(){ return themes; }
    public RawInputManager getRawInputManager(){ return input; }
    public KeyBinding getOpenGuiKey(){ return key; }

    public static synchronized void bootstrapClient(){
        if(instance!=null) return;
        instance=new PearHub();
        instance.initialize();
    }

    private void initialize(){
        getFontsDir().mkdirs();
        getProfilesDir().mkdirs();
        getCrosshairsDir().mkdirs();
        profiles=new ProfileManager(this);
        profiles.start();
        key=new KeyBinding("PearHub",Keyboard.KEY_RSHIFT,"PearHub");
        net.minecraft.client.settings.GameSettings settings=Minecraft.getMinecraft().gameSettings;
        KeyBinding[] old=settings.keyBindings;
        settings.keyBindings=java.util.Arrays.copyOf(old,old.length+1);
        settings.keyBindings[old.length]=key;
        try { Class.forName("com.pearhub.ui.PearHubUIBootstrap").getMethod("init").invoke(null); }
        catch(ClassNotFoundException e){ System.out.println("PearHub UI not installed"); }
        catch(ReflectiveOperationException e){ throw new IllegalStateException("PearHub UI initialization failed",e); }
    }
}
