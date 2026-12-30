package com.pearhub.core;

import java.util.Locale;

public class ThemeManager {
    public enum Theme { DARK, LIGHT }
    private Theme theme=Theme.DARK;
    public Theme getTheme(){ return theme; }
    public boolean isDark(){ return theme==Theme.DARK; }
    public void toggleTheme(){ setTheme(isDark()?Theme.LIGHT:Theme.DARK); }
    public void setTheme(Theme next){
        ProfileManager pm=PearHub.getInstance().getProfileManager();
        String value=next.name().toLowerCase(Locale.ROOT);
        boolean changed=theme!=next;
        theme=next;
        pm.getActiveProfile().theme=value;
        pm.saveActiveProfile();
        pm.syncTheme(value);
        if(changed) PearHubUIHooks.notifyThemeChanged(next);
    }
    public int getAccent(){ return isDark()?0xFF76C945:0xFF76C945; }
    public int getAccentHover(){ return isDark()?0xFF5CE65C:0xFF5CE65C; }
    public int getBackground(){ return isDark()?0xFF0E110E:0xFFF6F8F5; }
    public int getSurface(){ return isDark()?0xFF161B16:0xFFFFFFFF; }
    public int getSurfaceElevated(){ return isDark()?0xFF1E251E:0xFFEDF2EB; }
    public int getBorder(){ return isDark()?0xFF2A332A:0xFFDCE3DA; }
    public int getTextPrimary(){ return isDark()?0xFFF4F7F4:0xFF121512; }
    public int getTextMuted(){ return isDark()?0xFF9BA89B:0xFF5C695C; }
    public int getOverlayBackdrop(){ return isDark()?0xA0000000:0x66000000; }
}
