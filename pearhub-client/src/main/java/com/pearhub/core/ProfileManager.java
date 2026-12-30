package com.pearhub.core;

import com.google.gson.*;
import com.pearhub.core.config.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;

public class ProfileManager {
    private final Gson gson=new GsonBuilder().setPrettyPrinting().create();
    private final PearHub hub;
    private final File profiles, sights, launcher, selected;
    private volatile PearHubProfile active=new PearHubProfile();

    ProfileManager(PearHub hub){
        this.hub=hub;
        profiles=hub.getProfilesDir();
        sights=hub.getCrosshairsDir();
        launcher=new File(hub.getPearHubDir(),"launcher_config.json");
        selected=new File(hub.getPearHubDir(),"active.json");
    }
    private File file(File dir,String name){
        if(name==null || !name.matches("[\\p{L}\\p{N}_-][\\p{L}\\p{N}_ -]{0,63}") ||
            name.matches("(?i)CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9]")) throw new IllegalArgumentException("Invalid name");
        File f=new File(dir,name+".json");
        if(Files.isSymbolicLink(f.toPath())) throw new IllegalArgumentException("Invalid link");
        return f;
    }
    private <T> T read(File f,Class<T> type){
        try(Reader r=Files.newBufferedReader(f.toPath(),UTF_8)){
            return Objects.requireNonNull(gson.fromJson(r,type),"Empty "+f);
        } catch(IOException e){ throw new UncheckedIOException(e); }
    }
    private void write(File f,Object obj){
        try {
            Path tmp=Files.createTempFile(f.getParentFile().toPath(),"pearhub",".tmp");
            try {
                Files.write(tmp,gson.toJson(obj).getBytes(UTF_8));
                Files.move(tmp,f.toPath(),StandardCopyOption.REPLACE_EXISTING);
            } finally { Files.deleteIfExists(tmp); }
        } catch(IOException e){ throw new UncheckedIOException(e); }
    }
    private List<String> names(File dir){
        List<String> result=new ArrayList<>();
        File[] files=dir.listFiles();
        if(files!=null) for(File f:files) if(f.isFile() && f.getName().endsWith(".json")){
            String name=f.getName().replaceFirst("[.]json$","");
            try { file(dir,name); result.add(name); } catch(IllegalArgumentException ignored){}
        }
        Collections.sort(result,String.CASE_INSENSITIVE_ORDER);
        return result;
    }
    void start(){
        if(!file(profiles,"default").exists()) write(file(profiles,"default"),active);
        String name=selected.exists()?read(selected,String.class):"default";
        String theme=null;
        if(launcher.isFile()){
            JsonElement t=read(launcher,JsonObject.class).get("theme");
            if(t!=null && t.isJsonPrimitive()) theme=t.getAsString();
        }
        activate(file(profiles,name).exists()?name:"default",theme);
    }
    void syncTheme(String value){
        if(!launcher.isFile()) return;
        JsonObject json=read(launcher,JsonObject.class);
        json.addProperty("theme",value);
        write(launcher,json);
    }
    public PearHubProfile getActiveProfile(){ return active; }
    public String getActiveProfileName(){ return active.name; }
    public List<String> listProfiles(){ return names(profiles); }
    public void saveActiveProfile(){ write(file(profiles,active.name),active); }
    public boolean loadProfile(String name){
        if(!file(profiles,name).isFile()) return false;
        saveActiveProfile();
        activate(name,null);
        return true;
    }
    private void activate(String name,String theme){
        PearHubProfile next=read(file(profiles,name),PearHubProfile.class);
        next.name=name;
        new PearHubProfile().modules.forEach(next.modules::putIfAbsent);
        active=next;
        write(selected,name);
        hub.getThemeManager().setTheme("light".equalsIgnoreCase(theme==null?next.theme:theme)?
            ThemeManager.Theme.LIGHT:ThemeManager.Theme.DARK);
        hub.getRawInputManager().setEnabled(next.fpsNetwork.rawInput);
        PearHubUIHooks.notifyProfileLoaded(next);
    }
    public boolean createProfile(String name){ return create(name,new PearHubProfile()); }
    private boolean create(String name,PearHubProfile p){
        File f=file(profiles,name);
        if(f.exists()) return false;
        p.name=name;
        write(f,p);
        return true;
    }
    public boolean duplicateProfile(String source,String target){
        saveActiveProfile();
        return create(target,read(file(profiles,source),PearHubProfile.class));
    }
    public boolean deleteProfile(String name){
        if("default".equalsIgnoreCase(name)) return false;
        if(active.name.equalsIgnoreCase(name)) loadProfile("default");
        return file(profiles,name).delete();
    }
    public List<String> listCrosshairPresets(){ return names(sights); }
    public CrosshairConfig loadCrosshairPreset(String name){
        File f=file(sights,name);
        return f.isFile()?read(f,CrosshairConfig.class):null;
    }
    public void saveCrosshairPreset(String name,CrosshairConfig cfg){ write(file(sights,name),cfg); }
    public boolean deleteCrosshairPreset(String name){ return file(sights,name).delete(); }
}
