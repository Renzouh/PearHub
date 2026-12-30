package com.pearhub.loader;

import java.util.*;
import java.io.File;
import net.minecraft.launchwrapper.*;

public final class PearHubTweaker implements ITweaker {
    private final List<String> arguments=new ArrayList<>();
    private File root;
    private File assets;
    private String version;

    public void acceptOptions(List<String> args,File gameDir,File assetsDir,String profile){
        root=gameDir==null?new File("."):gameDir;
        assets=assetsDir==null?new File(root,"assets"):assetsDir;
        version=profile==null?"1.7.10":profile;
        arguments.clear();
        arguments.addAll(args);
        option("--gameDir",root.getAbsolutePath());
        option("--assetsDir",assets.getAbsolutePath());
        option("--version",version);
        option("--assetIndex","1.7.10");
    }
    private void option(String key,String value){
        for(String arg:arguments) if(arg.equals(key)||arg.startsWith(key+"=")) return;
        Collections.addAll(arguments,key,value);
    }
    public void injectIntoClassLoader(LaunchClassLoader loader){
        loader.addTransformerExclusion("com.pearhub.loader.");
        loader.addTransformerExclusion("org.objectweb.asm.");
        OptiFineChain.install(loader,root,assets,version,arguments);
        loader.registerTransformer("com.pearhub.loader.PearHubTransformer");
    }
    public String getLaunchTarget(){ return "net.minecraft.client.main.Main"; }
    public String[] getLaunchArguments(){ return arguments.toArray(new String[0]); }
}
