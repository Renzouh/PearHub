use crate::{
    config::{load_config, pearhub_home, LauncherConfig},
    Result,
};
use serde::Serialize;
use std::{
    fs,
    path::{Path, PathBuf},
};
use walkdir::WalkDir;

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
pub struct InstanceCheckResult {
    pub ready: bool,
    pub java8_path: Option<String>,
    java8_found: bool,
    vanilla_found: bool,
    libraries_found: bool,
    launch_wrapper_found: bool,
    pub optifine_found: bool,
    pub optifine_path: String,
    client_jar_found: bool,
    pub client_jar_path: String,
    instance_dir: String,
    pub missing_items: Vec<String>,
}

fn is_valid_java8(p: &Path) -> Option<PathBuf> {
    let bin = if p.is_dir() {
        p.join("bin/javaw.exe")
    } else {
        p.with_file_name("javaw.exe")
    };
    if !bin.is_file() {
        return None;
    }
    let home = bin.parent()?.parent()?;
    let release = fs::read_to_string(home.join("release")).ok()?;
    release
        .lines()
        .any(|l| l.starts_with("JAVA_VERSION=\"1.8."))
        .then_some(bin)
}

/// Strictly resolves ONLY the portable Eclipse Temurin JRE 8 under `<appData>/.pearhub/runtime/java8/`.
/// System Java installations (17/21/25) on PATH or JAVA_HOME are intentionally ignored.
pub fn find_portable_java() -> Option<PathBuf> {
    let home = pearhub_home().ok()?;
    let runtime_dir = home.join("runtime/java8");
    if let Some(direct) = is_valid_java8(&runtime_dir) {
        return Some(direct);
    }
    for entry in WalkDir::new(&runtime_dir).max_depth(3).into_iter().flatten() {
        if entry.file_name() == "javaw.exe" {
            if let Some(path) = is_valid_java8(entry.path()) {
                return Some(path);
            }
        }
    }
    None
}

pub fn minecraft(root: &Path) -> PathBuf {
    root.join("versions/1.7.10/1.7.10.jar")
}

pub fn natives(root: &Path) -> PathBuf {
    [root.join("natives"), root.join("versions/1.7.10/natives")]
        .into_iter()
        .find(|p| p.join("lwjgl64.dll").exists() || p.join("lwjgl.dll").exists())
        .unwrap_or_else(|| root.join("natives"))
}

fn jars(dir: PathBuf) -> Vec<PathBuf> {
    WalkDir::new(dir)
        .into_iter()
        .flatten()
        .filter(|e| e.file_type().is_file() && e.path().extension().is_some_and(|s| s == "jar"))
        .map(|e| e.into_path())
        .collect()
}

fn name(p: &Path) -> String {
    p.file_name()
        .unwrap_or_default()
        .to_string_lossy()
        .to_lowercase()
}

fn client_component(root: &Path, file: &str) -> PathBuf {
    ["mods", "pearhub", ""]
        .iter()
        .map(|folder| root.join(folder).join(file))
        .find(|p| p.is_file())
        .unwrap_or_else(|| root.join("mods").join(file))
}

fn optifine_component(root: &Path, file: &str) -> PathBuf {
    let mut candidates = vec![
        root.join("mods").join(file),
        root.join("pearhub").join(file),
        root.join(file),
    ];
    if let Ok(home) = pearhub_home() {
        candidates.push(home.join("mods").join(file));
    }
    if let Ok(exe) = std::env::current_exe() {
        if let Some(exe_dir) = exe.parent() {
            candidates.push(exe_dir.join("mods").join(file));
        }
    }
    if let Some(found) = candidates.into_iter().find(|p| p.is_file()) {
        return found;
    }

    let mut scan_dirs = vec![root.join("mods")];
    if let Ok(exe) = std::env::current_exe() {
        if let Some(exe_dir) = exe.parent() {
            scan_dirs.push(exe_dir.join("mods"));
        }
    }
    for dir in scan_dirs {
        if let Ok(entries) = fs::read_dir(&dir) {
            for entry in entries.flatten() {
                let p = entry.path();
                if p.is_file() {
                    let n = name(&p);
                    if n.contains("optifine") && n.contains("1.7.10") && n.ends_with(".jar") {
                        return p;
                    }
                }
            }
        }
    }

    root.join("mods").join(file)
}

pub fn libraries(root: &Path) -> Vec<PathBuf> {
    let mut paths = jars(root.join("libraries"));
    let has_lwjgl_294 = paths
        .iter()
        .any(|p| name(p) == "lwjgl-2.9.4-nightly-20150209.jar");
    let has_lwjgl_util_294 = paths
        .iter()
        .any(|p| name(p) == "lwjgl_util-2.9.4-nightly-20150209.jar");

    paths.retain(|p| {
        let n = name(p);
        if has_lwjgl_294 && n.starts_with("lwjgl-2.9.1") {
            return false;
        }
        if has_lwjgl_util_294 && n.starts_with("lwjgl_util-2.9.1") {
            return false;
        }
        !["-natives-", "-sources", "-javadoc"]
            .iter()
            .any(|s| n.contains(s))
            && [
                "launchwrapper-",
                "asm-",
                "lwjgl-",
                "lwjgl_util-",
                "jinput-",
                "jutils-",
                "netty-all-",
                "gson-",
                "guava-",
                "authlib-",
                "log4j-api-",
                "log4j-core-",
                "commons-",
                "jopt-simple-",
                "vecmath-",
                "trove4j-",
                "icu4j-",
                "codecjorbis-",
                "codecwav-",
                "libraryjavasound-",
                "librarylwjglopenal-",
                "soundsystem-",
                "httpclient-",
                "httpcore-",
                "realms-",
                "jna-",
                "platform-",
            ]
            .iter()
            .any(|prefix| n.starts_with(prefix))
    });
    paths.sort_by_key(|p| (!name(p).starts_with("asm-debug-all-"), p.clone()));
    paths
}

#[tauri::command]
pub fn check_instance_files() -> Result<InstanceCheckResult> {
    Ok(check(&load_config()?))
}

#[tauri::command]
pub fn import_optifine_jar() -> Result<InstanceCheckResult> {
    let cfg = load_config()?;
    #[cfg(windows)]
    {
        let script = concat!(
            "Add-Type -AssemblyName System.Windows.Forms; ",
            "$d = New-Object System.Windows.Forms.OpenFileDialog; ",
            "$d.Title = 'Seleccionar OptiFine 1.7.10 HD U E7 (.jar)'; ",
            "$d.Filter = 'OptiFine JAR (*.jar)|*.jar'; ",
            "if ($d.ShowDialog() -eq [System.Windows.Forms.DialogResult]::OK) { ",
            "Write-Output $d.FileName }"
        );
        let output = std::process::Command::new("powershell.exe")
            .args(["-NoProfile", "-STA", "-Command", script])
            .output()
            .map_err(|e| format!("No se pudo abrir el selector de archivo: {e}"))?;
        let selected = String::from_utf8_lossy(&output.stdout).trim().to_owned();
        if !selected.is_empty() {
            let src = PathBuf::from(&selected);
            if !src.is_file() {
                return Err("El archivo seleccionado no es válido".into());
            }
            if !name(&src).ends_with(".jar") {
                return Err("Selecciona un archivo .jar de OptiFine 1.7.10".into());
            }
            if !crate::bootstrap::is_valid_optifine_jar(&src) {
                return Err("El archivo no es un OptiFine 1.7.10 válido (falta optifine/OptiFineTweaker.class)".into());
            }
            let mods_dir = cfg.root().join("mods");
            fs::create_dir_all(&mods_dir).map_err(|e| e.to_string())?;
            let dest = mods_dir.join("OptiFine_1.7.10_HD_U_E7.jar");
            fs::copy(&src, &dest).map_err(|e| format!("No se pudo copiar OptiFine: {e}"))?;
        }
    }
    Ok(check(&cfg))
}

pub fn check(cfg: &LauncherConfig) -> InstanceCheckResult {
    let root = cfg.root();
    let java = find_portable_java();
    let opt = optifine_component(&root, "OptiFine_1.7.10_HD_U_E7.jar");
    let client = client_component(&root, "pearhub-client-1.0.0.jar");
    let libs = libraries(&root);
    let has = |prefix: &str| libs.iter().any(|p| name(p).starts_with(prefix));
    let launch_wrapper_found = has("launchwrapper-");
    let asm = has("asm-debug-all-")
        || has("asm-all-")
        || (has("asm-tree-")
            && libs.iter().any(|p| {
                name(p)
                    .strip_prefix("asm-")
                    .is_some_and(|v| v.starts_with(|c: char| c.is_ascii_digit()))
            }));
    let lwjgl = libs.iter().any(|p| name(p).starts_with("lwjgl-2"));
    let vanilla = minecraft(&root).is_file();
    let assets = root.join("assets/indexes/1.7.10.json").is_file();
    let native = ["lwjgl.dll", "lwjgl64.dll"]
        .iter()
        .any(|f| natives(&root).join(f).is_file());

    // OptiFine is strictly optional and MUST NOT be added to missing_items.
    let mut missing = Vec::new();
    for (ok, label) in [
        (java.is_some(), "Java 8 portable"),
        (client.is_file(), "mods/pearhub-client-1.0.0.jar"),
        (launch_wrapper_found, "libraries/LaunchWrapper"),
        (asm, "libraries/asm-debug-all-5.0.3.jar"),
        (lwjgl, "libraries/LWJGL 2"),
        (vanilla, "versions/1.7.10/1.7.10.jar"),
        (assets, "assets/indexes/1.7.10.json"),
        (native, "natives/lwjgl64.dll"),
    ] {
        if !ok {
            missing.push(label.to_owned());
        }
    }

    InstanceCheckResult {
        ready: missing.is_empty(),
        java8_found: java.is_some(),
        java8_path: java.map(|p| p.to_string_lossy().into_owned()),
        vanilla_found: vanilla && assets,
        libraries_found: asm && lwjgl && launch_wrapper_found && native,
        launch_wrapper_found,
        optifine_found: opt.is_file(),
        optifine_path: opt.to_string_lossy().into_owned(),
        client_jar_found: client.is_file(),
        client_jar_path: client.to_string_lossy().into_owned(),
        instance_dir: root.to_string_lossy().into_owned(),
        missing_items: missing,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn missing_client_points_to_mods_directory() {
        let root = Path::new("missing-instance");
        assert_eq!(
            client_component(root, "pearhub-client-1.0.0.jar"),
            root.join("mods/pearhub-client-1.0.0.jar")
        );
    }

    #[test]
    fn optifine_is_optional_and_not_missing() {
        let root = Path::new("missing-instance");
        let cfg = LauncherConfig {
            ram_mb: 2048,
            max_system_ram_mb: 8192,
            launch_action: "minimize".into(),
            language: "es".into(),
            theme: "dark".into(),
            java_path: String::new(),
            game_dir: root.to_string_lossy().into_owned(),
        };
        let result = check(&cfg);
        assert!(!result.optifine_found);
        assert!(!result
            .missing_items
            .iter()
            .any(|item| item.to_lowercase().contains("optifine")));
    }

    #[test]
    fn libraries_prefers_lwjgl_294_over_291() {
        let dir = tempfile::tempdir().unwrap();
        let l291 = dir.path().join("libraries/org/lwjgl/lwjgl/lwjgl/2.9.1");
        let l294 = dir.path().join("libraries/org/lwjgl/lwjgl/lwjgl/2.9.4-nightly-20150209");
        fs::create_dir_all(&l291).unwrap();
        fs::create_dir_all(&l294).unwrap();
        fs::write(l291.join("lwjgl-2.9.1.jar"), b"").unwrap();
        fs::write(l294.join("lwjgl-2.9.4-nightly-20150209.jar"), b"").unwrap();

        let resolved = libraries(dir.path());
        assert_eq!(resolved.len(), 1);
        assert!(name(&resolved[0]).contains("2.9.4-nightly-20150209"));
    }

    #[test]
    fn detects_optifine_in_run_mods_directory() {
        let dir = tempfile::tempdir().unwrap();
        let mods = dir.path().join("mods");
        fs::create_dir_all(&mods).unwrap();
        let opt_jar = mods.join("OptiFine_1.7.10_HD_U_E7.jar");
        fs::write(&opt_jar, b"jar").unwrap();

        let cfg = LauncherConfig {
            ram_mb: 2048,
            max_system_ram_mb: 8192,
            launch_action: "minimize".into(),
            language: "es".into(),
            theme: "dark".into(),
            java_path: String::new(),
            game_dir: dir.path().to_string_lossy().into_owned(),
        };
        let result = check(&cfg);
        assert!(result.optifine_found);
        assert_eq!(PathBuf::from(result.optifine_path), opt_jar);
    }
}
