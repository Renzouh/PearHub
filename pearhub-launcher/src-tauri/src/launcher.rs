use crate::{
    accounts::list_accounts,
    bootstrap,
    config::{err, load_config, write},
    instance, Result,
};
use serde::Serialize;
use std::process::{Command, Stdio};
use tauri::Manager;

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
pub struct LaunchResult {
    launched: bool,
    pid: Option<u32>,
    command_preview: String,
    action_applied: String,
}

#[tauri::command]
pub async fn launch_game(app: tauri::AppHandle) -> Result<LaunchResult> {
    let cfg = load_config()?;

    // Fast-fail before downloading gigabytes if no account is selected.
    let state = list_accounts()?;
    let selected = state.selected_account_id.ok_or("Selecciona una cuenta")?;
    let account = state
        .accounts
        .into_iter()
        .find(|a| a.id == selected)
        .ok_or("Cuenta inexistente")?;
    let account = crate::accounts::ensure_fresh_microsoft_account(account).await?;
    let is_microsoft = account.account_type == "microsoft";
    let token = if is_microsoft {
        account
            .access_token
            .filter(|t| !t.trim().is_empty())
            .ok_or("Inicia sesión en Microsoft")?
    } else {
        "0".to_owned()
    };
    let user_type = if is_microsoft { "mojang" } else { "legacy" };

    // Autonomous bootstrap: portable Temurin JRE 8, vanilla 1.7.10, libraries, natives, assets, PearHub JAR.
    bootstrap::ensure_ready(&app, &cfg).await?;
    bootstrap::emit_progress(&app, "launching", 100, 100);

    let check = instance::check(&cfg);
    if !check.ready {
        return Err(format!("Faltan: {}", check.missing_items.join(", ")));
    }
    let java = check.java8_path.ok_or("Java 8 portable no disponible")?;
    let root = cfg.root();

    let mut jars = vec![std::path::PathBuf::from(&check.client_jar_path)];
    if check.optifine_found {
        jars.push(std::path::PathBuf::from(&check.optifine_path));
    }
    jars.extend(instance::libraries(&root));
    jars.push(instance::minecraft(&root));
    let cp = std::env::join_paths(jars)
        .map_err(err)?
        .into_string()
        .map_err(|_| "Classpath inválido")?;

    let ram = cfg.ram_mb;
    let mut args: Vec<String> = vec![
        format!("-Xms{ram}M"),
        format!("-Xmx{ram}M"),
        "-XX:+UseG1GC".into(),
        "-XX:+ParallelRefProcEnabled".into(),
        "-XX:MaxGCPauseMillis=50".into(),
        "-XX:+UnlockExperimentalVMOptions".into(),
        "-XX:+DisableExplicitGC".into(),
        "-XX:+AlwaysPreTouch".into(),
        "-Djava.net.preferIPv4Stack=true".into(),
    ];
    if check.optifine_found {
        args.push(format!("-Dpearhub.optifine.jar={}", check.optifine_path));
    }
    args.extend([
        "-XX:G1NewSizePercent=30".into(),
        "-XX:G1MaxNewSizePercent=40".into(),
        "-XX:G1HeapRegionSize=8M".into(),
        "-XX:G1ReservePercent=20".into(),
        "-XX:G1HeapWastePercent=5".into(),
        "-XX:G1MixedGCCountTarget=4".into(),
        "-XX:InitiatingHeapOccupancyPercent=15".into(),
        "-XX:SurvivorRatio=32".into(),
        "-XX:+PerfDisableSharedMem".into(),
        "-XX:+UseStringDeduplication".into(),
        format!("-Djava.library.path={}", instance::natives(&root).display()),
        "-cp".into(),
        cp,
        "net.minecraft.launchwrapper.Launch".into(),
        "--tweakClass".into(),
        "com.pearhub.loader.PearHubTweaker".into(),
        "--version".into(),
        "1.7.10".into(),
        "--username".into(),
        account.username,
        "--uuid".into(),
        account.uuid.replace('-', ""),
        "--gameDir".into(),
        cfg.game_dir.clone(),
        "--assetsDir".into(),
        root.join("assets").to_string_lossy().into_owned(),
        "--assetIndex".into(),
        "1.7.10".into(),
        "--userProperties".into(),
        "{}".into(),
        "--userType".into(),
        user_type.into(),
        "--accessToken".into(),
    ]);

    let preview = std::iter::once(&java)
        .chain(args.iter())
        .map(|s| format!("\"{s}\""))
        .collect::<Vec<_>>()
        .join(" ")
        + " [redacted]";
    write(&cfg.storage().join("commandPreview.json"), &preview)?;
    args.push(token);

    let window = app
        .get_webview_window("main")
        .ok_or("Ventana principal no disponible")?;
    let mut command = Command::new(&java);
    #[cfg(windows)]
    {
        use std::os::windows::process::CommandExt;
        command.creation_flags(0x00000008 | 0x00000200);
    }
    let mut child = command
        .current_dir(root)
        .args(args)
        .stdin(Stdio::null())
        .stdout(Stdio::null())
        .stderr(Stdio::null())
        .spawn()
        .map_err(|e| format!("No se pudo ejecutar Java 8 portable: {e}"))?;
    let pid = child.id();
    let action = match cfg.launch_action.as_str() {
        "hide" => window.hide(),
        "close" => window.close(),
        _ => window.minimize(),
    };
    if cfg.launch_action == "hide" {
        std::thread::spawn(move || {
            let _ = child.wait();
            let _ = window.show();
            let _ = window.set_focus();
        });
    }
    Ok(LaunchResult {
        launched: true,
        pid: Some(pid),
        command_preview: preview,
        action_applied: if action.is_ok() {
            cfg.launch_action
        } else {
            "none".into()
        },
    })
}
