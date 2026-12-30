package com.pearhub.loader;

import java.io.File;
import java.util.*;
import net.minecraft.launchwrapper.*;

final class OptiFineChain {
    private static final String JAR = "OptiFine_1.7.10_HD_U_E7.jar";

    private static boolean isOptiFineJarName(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.equalsIgnoreCase(JAR)
                || (lower.contains("optifine") && lower.contains("1.7.10") && lower.endsWith(".jar"));
    }

    private static File scanForOptiFine(File dir) {
        if (dir == null || !dir.isDirectory()) {
            return null;
        }
        File[] files = dir.listFiles();
        if (files == null) {
            return null;
        }
        for (File f : files) {
            if (f.isFile() && isOptiFineJarName(f.getName())) {
                return f;
            }
        }
        return null;
    }

    private static File locate(File root) {
        String prop = System.getProperty("pearhub.optifine.jar", "");
        if (prop != null && !prop.trim().isEmpty()) {
            File configured = new File(prop);
            if (configured.isFile()) {
                return configured;
            }
        }
        String cp = System.getProperty("java.class.path", "");
        for (String path : cp.split(File.pathSeparator)) {
            if (path.isEmpty()) {
                continue;
            }
            File file = new File(path);
            if (file.isFile() && isOptiFineJarName(file.getName())) {
                return file;
            }
        }
        for (String folder : new String[] { "mods/", "pearhub/", "" }) {
            File file = new File(root, folder + JAR);
            if (file.isFile()) {
                return file;
            }
        }
        for (String folder : new String[] { "mods", "pearhub" }) {
            File scanned = scanForOptiFine(new File(root, folder));
            if (scanned != null) {
                return scanned;
            }
        }
        return null;
    }

    static void install(LaunchClassLoader loader, File root, File assets, String version, List<String> args) {
        for (IClassTransformer t : loader.getTransformers()) {
            if (t.getClass().getName().startsWith("optifine.")) {
                System.out.println("[PearHub] OptiFine transformer already registered.");
                return;
            }
        }
        try {
            File file = locate(root);
            if (file == null) {
                System.out.println("[PearHub] OptiFine not found (optional); running vanilla render pipeline.");
                return;
            }
            java.net.URL url = file.toURI().toURL();
            boolean present = false;
            for (java.net.URL existing : loader.getSources()) {
                if (existing != null && existing.toURI().equals(url.toURI())) {
                    present = true;
                    break;
                }
            }
            if (!present) {
                loader.addURL(url);
            }
            loader.addTransformerExclusion("optifine.");
            ITweaker tweak = (ITweaker) Class.forName("optifine.OptiFineTweaker", true, loader).newInstance();
            tweak.acceptOptions(new ArrayList<String>(args), root, assets, version);
            tweak.injectIntoClassLoader(loader);
            System.out.println("[PearHub] OptiFine chained: " + file.getAbsolutePath());
        } catch (Exception | LinkageError e) {
            System.out.println("[PearHub] Optional OptiFine initialization failed: " + e);
        }
    }
}
