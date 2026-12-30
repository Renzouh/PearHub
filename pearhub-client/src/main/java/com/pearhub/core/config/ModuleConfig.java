package com.pearhub.core.config;

import java.util.*;

public class ModuleConfig {
    public boolean enabled=true, showBackground=true, showBorder=false;
    public float x=10, y=10, scale=1, borderThickness=1;
    public int textColor=0xFFF4F7F4, backgroundColor=0x900E110E, borderColor=0xFF76C945;
    public Map<String,String> extras=new LinkedHashMap<>();
    public String getExtra(String key,String def){ return extras.getOrDefault(key,def); }
    public boolean getExtraBool(String key,boolean def){
        String v=extras.get(key);
        return "true".equalsIgnoreCase(v) || (!"false".equalsIgnoreCase(v) && def);
    }
    public int getExtraInt(String key,int def){
        try { return Integer.parseInt(extras.get(key)); }
        catch(NumberFormatException e){ return def; }
    }
    public void setExtra(String key,String value){ extras.put(key,value); }
}
