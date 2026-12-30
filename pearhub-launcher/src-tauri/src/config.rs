use crate::Result;
use serde::{Deserialize, Serialize};
use std::{fs, path::{Path, PathBuf}, process::Command};

#[derive(Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LauncherConfig {
    pub ram_mb: u64,
    pub max_system_ram_mb: u64,
    pub launch_action: String,
    pub language: String,
    pub theme: String,
    pub java_path: String,
    pub game_dir: String,
}

impl LauncherConfig {
    pub fn root(&self) -> PathBuf { PathBuf::from(&self.game_dir) }
    pub fn storage(&self) -> PathBuf { self.root().join("pearhub") }
    fn validate(&mut self) -> Result<()> {
        if !self.root().is_absolute() { return Err("Se requiere una ruta absoluta".into()); }
        if !matches!(self.launch_action.as_str(), "minimize" | "hide" | "close")
            || !matches!(self.theme.as_str(), "dark" | "light")
            || !matches!(self.language.as_str(), "es" | "en") {
            return Err("Configuración inválida".into());
        }
        self.max_system_ram_mb = memory();
        self.ram_mb = self.ram_mb.clamp(1024, self.max_system_ram_mb);
        for folder in [
            "mods",
            "natives",
            "libraries",
            "versions/1.7.10",
            "assets/indexes",
            "assets/objects",
            "pearhub/fonts",
            "pearhub/profiles",
            "pearhub/crosshairs",
        ] {
            fs::create_dir_all(self.root().join(folder)).map_err(err)?;
        }
        Ok(())
    }
}

pub fn pearhub_home() -> Result<PathBuf> {
    Ok(dirs::data_dir()
        .ok_or("APPDATA no disponible")?
        .join(".pearhub"))
}

pub fn err(e: impl std::fmt::Display) -> String { e.to_string() }

fn memory() -> u64 {
    let mut sys = sysinfo::System::new();
    sys.refresh_memory();
    (sys.total_memory() / 1048576).max(1024)
}

pub fn write(path: &Path, value: &impl Serialize) -> Result<()> {
    let parent = path.parent().ok_or("Ruta inválida")?;
    fs::create_dir_all(parent).map_err(err)?;
    let mut tmp = tempfile::NamedTempFile::new_in(parent).map_err(err)?;
    serde_json::to_writer_pretty(&mut tmp, value).map_err(err)?;
    tmp.persist(path).map_err(err)?;
    Ok(())
}

// Only the game directory pointer lives outside <gameDir>/pearhub.
fn pointer() -> Result<PathBuf> {
    Ok(pearhub_home()?.join("gameDir.json"))
}

#[tauri::command]
pub fn load_config() -> Result<LauncherConfig> {
    let home = pearhub_home()?;
    let ptr = pointer()?;
    let root: PathBuf = if ptr.exists() {
        serde_json::from_slice(&fs::read(&ptr).map_err(err)?).map_err(err)?
    } else {
        home.join("run")
    };
    let path = root.join("pearhub/launcher_config.json");
    let max = memory();
    let mut cfg = LauncherConfig {
        ram_mb: if max >= 8192 { 4096 } else { 2048 },
        max_system_ram_mb: max, launch_action: "minimize".into(),
        language: "es".into(), theme: "dark".into(), java_path: String::new(),
        game_dir: root.to_string_lossy().into_owned(),
    };
    if path.exists() {
        let mut data = serde_json::to_value(&cfg).map_err(err)?;
        let fields: serde_json::Map<String,serde_json::Value> =
            serde_json::from_slice(&fs::read(&path).map_err(err)?).map_err(err)?;
        for (k,v) in fields { if k != "gameDir" { data[k] = v; } }
        cfg = serde_json::from_value(data).map_err(err)?;
    }
    cfg.validate()?;
    if !path.exists() { write(&path, &cfg)?; }
    Ok(cfg)
}

#[tauri::command]
pub fn save_config(mut config: LauncherConfig) -> Result<LauncherConfig> {
    config.validate()?;
    write(&config.storage().join("launcher_config.json"), &config)?;
    write(&pointer()?, &config.root())?;
    Ok(config)
}

#[tauri::command]
pub fn open_folder(folder: String) -> Result<()> {
    let c = load_config()?;
    let path = match folder.as_str() {
        "root" => c.root(),
        "mods" => c.root().join("mods"),
        "fonts" | "profiles" | "crosshairs" => c.storage().join(&folder),
        _ => return Err("Carpeta inválida".into()),
    };
    fs::create_dir_all(&path).map_err(err)?;
    Command::new("explorer.exe").arg(path).spawn().map_err(err)?;
    Ok(())
}
