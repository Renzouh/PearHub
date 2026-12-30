package com.pearhub.core.config;

import java.util.*;

public class PearHubProfile {
    public String name="default", theme="dark";
    public boolean snapToGrid=true;
    public int gridSize=4;
    public Map<String,ModuleConfig> modules=new LinkedHashMap<>();
    public List<CustomTextConfig> customTexts=new ArrayList<>();
    public CrosshairConfig crosshair=new CrosshairConfig();
    public FontConfig font=new FontConfig();
    public FpsNetworkConfig fpsNetwork=new FpsNetworkConfig();
    public PearHubProfile(){
        place("fps",8,8); place("cps",8,28); place("keystrokes",8,50);
        place("ping",100,8); place("coords",100,28); place("armor",100,52);
        place("potions",100,148); place("scoreboard",250,50); place("togglesprint",8,155);
        place("reach",8,178); place("combo",8,200); place("direction",185,8);
    }
    private void place(String id,int x,int y){
        ModuleConfig m=getOrCreateModule(id);
        m.x=x; m.y=y;
    }
    public ModuleConfig getOrCreateModule(String id){ return modules.computeIfAbsent(id,k->new ModuleConfig()); }
}
