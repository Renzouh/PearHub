use crate::{
    config::{err, load_config, pearhub_home, write},
    Result,
};
use reqwest::Client;
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};
use std::{
    fs,
    path::{Path, PathBuf},
    process::Command,
    sync::{
        atomic::{AtomicU64, Ordering},
        Mutex,
    },
    time::{Duration, SystemTime, UNIX_EPOCH},
};
use tauri::{AppHandle, Emitter};

/// Azure AD Application (client) ID configured for Microsoft OAuth 2.0 Device Code flow.
/// Priority: `PEARHUB_MS_CLIENT_ID` env var > `%APPDATA%\.pearhub\microsoft_client_id.txt` > `AZURE_CLIENT_ID` > `DEFAULT_MS_CLIENT_ID`.
pub const AZURE_CLIENT_ID: &str = "";
pub const DEFAULT_MS_CLIENT_ID: &str = "fcb7558c-d416-4c10-b50e-27cfccb0171c";

const MS_CLIENT_ID_ENV: &str = "PEARHUB_MS_CLIENT_ID";
const MS_CLIENT_ID_FILE: &str = "microsoft_client_id.txt";
const MS_AUTH_EVENT: &str = "ms-auth-status";
const MS_DEVICECODE_URL: &str = "https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode";
const MS_TOKEN_URL: &str = "https://login.microsoftonline.com/consumers/oauth2/v2.0/token";
const XBL_AUTH_URL: &str = "https://user.auth.xboxlive.com/user/authenticate";
const XSTS_AUTH_URL: &str = "https://xsts.auth.xboxlive.com/xsts/authorize";
const MC_LOGIN_URL: &str = "https://api.minecraftservices.com/authentication/login_with_xbox";
const MC_PROFILE_URL: &str = "https://api.minecraftservices.com/minecraft/profile";
const MS_SCOPE: &str = "XboxLive.signin offline_access";

static LOCK: Mutex<()> = Mutex::new(());
static AUTH_GEN: AtomicU64 = AtomicU64::new(0);

#[derive(Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Account {
    pub id: String,
    pub username: String,
    pub uuid: String,
    pub account_type: String,
    pub access_token: Option<String>,
    refresh_token: Option<String>,
    expires_at: Option<u64>,
}

#[derive(Clone, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct AccountsState {
    pub selected_account_id: Option<String>,
    pub accounts: Vec<Account>,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
pub struct MicrosoftAuthInfo {
    pub status: String,
    pub verification_uri: Option<String>,
    pub user_code: Option<String>,
    pub expires_in: Option<u64>,
    pub message: String,
}

#[derive(Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct MicrosoftAuthConfig {
    pub configured: bool,
    pub source: String,
    pub config_file_path: String,
    pub env_var_name: String,
}

#[derive(Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct MicrosoftAuthStatusEvent {
    pub status: String,
    pub message: String,
    pub accounts_state: Option<AccountsState>,
}

#[derive(Deserialize)]
struct DeviceCodeResponse {
    device_code: String,
    user_code: String,
    verification_uri: String,
    expires_in: u64,
    #[serde(default = "default_interval")]
    interval: u64,
}

fn default_interval() -> u64 {
    5
}

#[derive(Deserialize)]
struct TokenResponse {
    access_token: String,
    refresh_token: Option<String>,
}

fn default_mc_expires() -> u64 {
    86400
}

#[derive(Deserialize)]
struct TokenErrorResponse {
    error: Option<String>,
    error_description: Option<String>,
}

#[derive(Deserialize)]
struct XboxTokenResponse {
    #[serde(rename = "Token")]
    token: String,
    #[serde(rename = "DisplayClaims")]
    display_claims: XboxDisplayClaims,
}

#[derive(Deserialize)]
struct XboxDisplayClaims {
    xui: Vec<XboxXui>,
}

#[derive(Deserialize)]
struct XboxXui {
    uhs: String,
}

#[derive(Deserialize)]
struct MinecraftLoginResponse {
    access_token: String,
    #[serde(default = "default_mc_expires")]
    expires_in: u64,
}

#[derive(Deserialize)]
struct MinecraftProfileResponse {
    id: String,
    name: String,
}

#[derive(Deserialize)]
struct MinecraftServiceErrorResponse {
    error: Option<String>,
    #[serde(rename = "errorMessage")]
    error_message: Option<String>,
    path: Option<String>,
}

fn format_mc_services_error(status: u16, body: &str) -> String {
    if let Ok(parsed) = serde_json::from_str::<MinecraftServiceErrorResponse>(body) {
        let error = parsed.error.as_deref().map(str::trim).filter(|s| !s.is_empty());
        let path = parsed.path.as_deref().map(str::trim).filter(|s| !s.is_empty());
        let message = parsed
            .error_message
            .as_deref()
            .map(str::trim)
            .filter(|s| !s.is_empty());
        if error.is_some() || path.is_some() || message.is_some() {
            let mut out = format!("HTTP {status}");
            if let Some(e) = error {
                out.push_str(&format!(" ({e})"));
            }
            if let Some(p) = path {
                out.push_str(&format!(" [{p}]"));
            }
            if let Some(m) = message {
                out.push_str(&format!(": {m}"));
            }
            return out;
        }
    }
    let trimmed = body.trim();
    if trimmed.is_empty() {
        format!("HTTP {status}")
    } else {
        let snippet: String = trimmed.chars().take(400).collect();
        format!("HTTP {status}: {snippet}")
    }
}

fn now_unix_secs() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_secs())
        .unwrap_or(0)
}

fn microsoft_client_id_path() -> Result<PathBuf> {
    Ok(pearhub_home()?.join(MS_CLIENT_ID_FILE))
}

fn read_client_id_file(path: &Path) -> Option<String> {
    let contents = fs::read_to_string(path).ok()?;
    for line in contents.lines() {
        let trimmed = line.trim();
        if trimmed.is_empty() || trimmed.starts_with('#') {
            continue;
        }
        return Some(trimmed.to_owned());
    }
    None
}

fn resolve_client_id_from(
    env_val: Option<&str>,
    file_path: Option<&Path>,
    builtin: &str,
    default_id: &str,
) -> Option<(String, &'static str)> {
    if let Some(env_id) = env_val {
        let trimmed = env_id.trim();
        if !trimmed.is_empty() {
            return Some((trimmed.to_owned(), "env"));
        }
    }
    if let Some(path) = file_path {
        if let Some(file_id) = read_client_id_file(path) {
            return Some((file_id, "file"));
        }
    }
    let fallback = builtin.trim();
    if !fallback.is_empty() {
        return Some((fallback.to_owned(), "builtin"));
    }
    let default_trimmed = default_id.trim();
    if !default_trimmed.is_empty() {
        Some((default_trimmed.to_owned(), "default"))
    } else {
        None
    }
}

fn resolve_client_id() -> Option<(String, &'static str)> {
    let env_val = std::env::var(MS_CLIENT_ID_ENV).ok();
    let file_path = microsoft_client_id_path().ok();
    resolve_client_id_from(
        env_val.as_deref(),
        file_path.as_deref(),
        AZURE_CLIENT_ID,
        DEFAULT_MS_CLIENT_ID,
    )
}

fn copy_to_clipboard(text: &str) -> bool {
    #[cfg(windows)]
    {
        use std::io::Write;
        use std::os::windows::process::CommandExt;
        use std::process::Stdio;
        let Ok(mut child) = Command::new("clip.exe")
            .creation_flags(0x08000000)
            .stdin(Stdio::piped())
            .stdout(Stdio::null())
            .stderr(Stdio::null())
            .spawn()
        else {
            return false;
        };
        if let Some(mut stdin) = child.stdin.take() {
            if stdin.write_all(text.as_bytes()).is_err() {
                return false;
            }
        } else {
            return false;
        }
        child.wait().map(|s| s.success()).unwrap_or(false)
    }
    #[cfg(not(windows))]
    {
        let _ = text;
        false
    }
}

#[tauri::command]
pub fn get_microsoft_auth_config() -> Result<MicrosoftAuthConfig> {
    let path = microsoft_client_id_path()?;
    let source = resolve_client_id()
        .map(|(_, src)| src)
        .unwrap_or("none");
    Ok(MicrosoftAuthConfig {
        configured: source != "none",
        source: source.to_owned(),
        config_file_path: path.to_string_lossy().into_owned(),
        env_var_name: MS_CLIENT_ID_ENV.to_owned(),
    })
}

#[tauri::command]
pub fn open_microsoft_config() -> Result<String> {
    let path = microsoft_client_id_path()?;
    if let Some(parent) = path.parent() {
        fs::create_dir_all(parent).map_err(err)?;
    }
    if !path.exists() {
        let template = "\
# PearHub - Microsoft Azure AD Application (client) ID
# 1. Crea una app en Azure Portal (App registrations -> Personal Microsoft accounts).
# 2. Habilita 'Allow public client flows' en Authentication.
# 3. Pega el Application (client) ID debajo (sin '#').
# Alternativa: define la variable de entorno PEARHUB_MS_CLIENT_ID.
";
        fs::write(&path, template).map_err(err)?;
    }
    #[cfg(windows)]
    {
        Command::new("explorer.exe")
            .arg(format!("/select,{}", path.display()))
            .spawn()
            .map_err(|e| format!("No se pudo abrir el archivo de configuracion: {e}"))?;
    }
    #[cfg(not(windows))]
    {
        if let Some(parent) = path.parent() {
            Command::new("xdg-open")
                .arg(parent)
                .spawn()
                .map_err(|e| format!("No se pudo abrir la carpeta de configuracion: {e}"))?;
        }
    }
    Ok(path.to_string_lossy().into_owned())
}

fn build_unconfigured_info(config_path: &str) -> MicrosoftAuthInfo {
    MicrosoftAuthInfo {
        status: "configuration_required".into(),
        verification_uri: None,
        user_code: None,
        expires_in: None,
        message: format!(
            "Falta configurar un Client ID de Azure AD. Define {MS_CLIENT_ID_ENV} o pega el Client ID en {config_path}."
        ),
    }
}

fn format_oauth_error(status: u16, body: &str) -> String {
    if let Ok(parsed) = serde_json::from_str::<TokenErrorResponse>(body) {
        let code = parsed.error.as_deref().map(str::trim).filter(|s| !s.is_empty());
        let desc = parsed
            .error_description
            .as_deref()
            .map(str::trim)
            .filter(|s| !s.is_empty());
        match (code, desc) {
            (Some(c), Some(d)) => return format!("HTTP {status} ({c}): {d}"),
            (Some(c), None) => return format!("HTTP {status} ({c})"),
            (None, Some(d)) => return format!("HTTP {status}: {d}"),
            (None, None) => {}
        }
    }
    let trimmed = body.trim();
    if trimmed.is_empty() {
        format!("HTTP {status}")
    } else {
        let snippet: String = trimmed.chars().take(240).collect();
        format!("HTTP {status}: {snippet}")
    }
}

fn parse_device_code_response(body: &[u8]) -> Result<DeviceCodeResponse> {
    let mut device: DeviceCodeResponse = serde_json::from_slice(body)
        .map_err(|e| format!("Respuesta devicecode inválida de Microsoft: {e}"))?;
    device.device_code = device.device_code.trim().to_owned();
    device.user_code = device.user_code.trim().to_owned();
    device.verification_uri = device.verification_uri.trim().to_owned();
    if device.device_code.is_empty() {
        return Err("Microsoft no devolvió un device_code válido.".into());
    }
    if device.user_code.is_empty() {
        return Err("Microsoft no devolvió un user_code válido.".into());
    }
    if device.verification_uri.is_empty() || !is_allowed_external_url(&device.verification_uri) {
        return Err("Microsoft devolvió una URL de verificación inválida o no permitida.".into());
    }
    Ok(device)
}

fn encode_form_value(input: &str) -> String {
    let mut out = String::with_capacity(input.len());
    for byte in input.bytes() {
        match byte {
            b'A'..=b'Z' | b'a'..=b'z' | b'0'..=b'9' | b'-' | b'_' | b'.' | b'~' => {
                out.push(byte as char);
            }
            b' ' => out.push('+'),
            _ => out.push_str(&format!("%{byte:02X}")),
        }
    }
    out
}

fn build_form_body(pairs: &[(&str, &str)]) -> String {
    pairs
        .iter()
        .map(|(k, v)| format!("{}={}", encode_form_value(k), encode_form_value(v)))
        .collect::<Vec<_>>()
        .join("&")
}

fn http_client() -> Result<Client> {
    Client::builder()
        .user_agent("PearHub-Launcher/1.0.0")
        .connect_timeout(Duration::from_secs(15))
        .timeout(Duration::from_secs(30))
        .build()
        .map_err(|e| format!("Error iniciando cliente HTTP OAuth: {e}"))
}

fn emit_status(app: &AppHandle, status: &str, message: impl Into<String>, accounts_state: Option<AccountsState>) {
    let _ = app.emit(
        MS_AUTH_EVENT,
        MicrosoftAuthStatusEvent {
            status: status.to_owned(),
            message: message.into(),
            accounts_state,
        },
    );
}

fn update(change: impl FnOnce(&mut AccountsState) -> Result<()>) -> Result<AccountsState> {
    let _guard = LOCK.lock().map_err(err)?;
    let path = load_config()?.storage().join("accounts.json");
    let mut state: AccountsState = if path.exists() {
        serde_json::from_slice(&fs::read(&path).map_err(err)?).map_err(err)?
    } else {
        AccountsState::default()
    };
    change(&mut state)?;
    write(&path, &state)?;
    Ok(state)
}

#[tauri::command]
pub fn list_accounts() -> Result<AccountsState> {
    update(|_| Ok(()))
}

fn offline_uuid(name: &str) -> String {
    let mut bytes = md5::compute(format!("OfflinePlayer:{name}").as_bytes()).0;
    bytes[6] = (bytes[6] & 15) | 48;
    bytes[8] = (bytes[8] & 63) | 128;
    let h = format!("{:032x}", u128::from_be_bytes(bytes));
    format!("{}-{}-{}-{}-{}", &h[..8], &h[8..12], &h[12..16], &h[16..20], &h[20..])
}

fn format_minecraft_uuid(raw: &str) -> String {
    let clean = raw.replace('-', "");
    if clean.len() == 32 && clean.bytes().all(|b| b.is_ascii_hexdigit()) {
        format!(
            "{}-{}-{}-{}-{}",
            &clean[..8],
            &clean[8..12],
            &clean[12..16],
            &clean[16..20],
            &clean[20..]
        )
    } else {
        raw.to_owned()
    }
}

fn xsts_error_message(xerr: u64) -> String {
    match xerr {
        2148916233 => "Esta cuenta de Microsoft no tiene un perfil de Xbox Live creado.".into(),
        2148916235 => "Xbox Live no está disponible en tu país o región.".into(),
        2148916236 | 2148916237 => "La cuenta requiere verificación de edad adulta en Xbox.".into(),
        2148916238 => "Cuenta de menor de edad: debe añadirse a una familia en Xbox.".into(),
        _ => format!("Error de autorización XSTS (código {xerr})."),
    }
}

fn is_allowed_external_url(url: &str) -> bool {
    let trimmed = url.trim();
    ["https://www.microsoft.com/link", "https://microsoft.com/link", "https://login.microsoftonline.com/"]
        .iter()
        .any(|prefix| trimmed.starts_with(prefix))
}

#[tauri::command]
pub fn open_external_url(url: String) -> Result<()> {
    let trimmed = url.trim();
    if !is_allowed_external_url(trimmed) {
        return Err("URL externa no permitida".into());
    }
    #[cfg(windows)]
    {
        Command::new("cmd")
            .args(["/C", "start", "", trimmed])
            .spawn()
            .map_err(|e| format!("No se pudo abrir el navegador: {e}"))?;
    }
    #[cfg(not(windows))]
    {
        Command::new("xdg-open")
            .arg(trimmed)
            .spawn()
            .map_err(|e| format!("No se pudo abrir el navegador: {e}"))?;
    }
    Ok(())
}

#[tauri::command]
pub fn add_offline_account(username: String) -> Result<AccountsState> {
    if !(3..=16).contains(&username.len())
        || !username
            .bytes()
            .all(|b| b.is_ascii_alphanumeric() || b == b'_')
    {
        return Err("Usa 3 a 16 letras ASCII, números o _".into());
    }
    update(|s| {
        if s.accounts
            .iter()
            .any(|a| a.account_type == "offline" && a.username.eq_ignore_ascii_case(&username))
        {
            return Err("La cuenta ya existe".into());
        }
        let uuid = offline_uuid(&username);
        s.selected_account_id = Some(uuid.clone());
        s.accounts.push(Account {
            id: uuid.clone(),
            username,
            uuid,
            account_type: "offline".into(),
            access_token: None,
            refresh_token: None,
            expires_at: None,
        });
        Ok(())
    })
}

#[tauri::command]
pub fn remove_account(account_id: String) -> Result<AccountsState> {
    update(|s| {
        let i = s
            .accounts
            .iter()
            .position(|a| a.id == account_id)
            .ok_or("Cuenta inexistente")?;
        s.accounts.remove(i);
        if s.selected_account_id.as_ref() == Some(&account_id) {
            s.selected_account_id = s.accounts.first().map(|a| a.id.clone());
        }
        Ok(())
    })
}

#[tauri::command]
pub fn select_account(account_id: String) -> Result<AccountsState> {
    update(|s| {
        if !s.accounts.iter().any(|a| a.id == account_id) {
            return Err("Cuenta inexistente".into());
        }
        s.selected_account_id = Some(account_id);
        Ok(())
    })
}

async fn exchange_ms_for_minecraft(client: &Client, ms_token: &TokenResponse) -> Result<Account> {
    // 1. Xbox Live (XBL)
    let xbl_payload = json!({
        "Properties": {
            "AuthMethod": "RPS",
            "SiteName": "user.auth.xboxlive.com",
            "RpsTicket": format!("d={}", ms_token.access_token)
        },
        "RelyingParty": "http://auth.xboxlive.com",
        "TokenType": "JWT"
    });
    let xbl_resp = client
        .post(XBL_AUTH_URL)
        .header("Content-Type", "application/json")
        .header("Accept", "application/json")
        .json(&xbl_payload)
        .send()
        .await
        .map_err(|e| format!("Error conectando con Xbox Live: {e}"))?;
    if !xbl_resp.status().is_success() {
        return Err(format!("Xbox Live rechazó el token (HTTP {})", xbl_resp.status()));
    }
    let xbl: XboxTokenResponse = xbl_resp
        .json()
        .await
        .map_err(|e| format!("Respuesta XBL inválida: {e}"))?;
    let uhs = xbl
        .display_claims
        .xui
        .first()
        .map(|x| x.uhs.clone())
        .ok_or("Xbox Live no devolvió UHS")?;

    // 2. XSTS
    let xsts_payload = json!({
        "Properties": {
            "SandboxId": "RETAIL",
            "UserTokens": [xbl.token]
        },
        "RelyingParty": "rp://api.minecraftservices.com/",
        "TokenType": "JWT"
    });
    let xsts_resp = client
        .post(XSTS_AUTH_URL)
        .header("Content-Type", "application/json")
        .header("Accept", "application/json")
        .json(&xsts_payload)
        .send()
        .await
        .map_err(|e| format!("Error conectando con XSTS: {e}"))?;
    if !xsts_resp.status().is_success() {
        let status = xsts_resp.status();
        if let Ok(val) = xsts_resp.json::<Value>().await {
            if let Some(xerr) = val.get("XErr").and_then(|v| v.as_u64()) {
                return Err(xsts_error_message(xerr));
            }
        }
        return Err(format!("XSTS rechazó la autorización (HTTP {status})"));
    }
    let xsts: XboxTokenResponse = xsts_resp
        .json()
        .await
        .map_err(|e| format!("Respuesta XSTS inválida: {e}"))?;
    let xsts_uhs = xsts
        .display_claims
        .xui
        .first()
        .map(|x| x.uhs.as_str())
        .unwrap_or(&uhs);

    // 3. Minecraft Services login_with_xbox
    let mc_payload = json!({
        "identityToken": format!("XBL3.0 x={xsts_uhs};{}", xsts.token)
    });
    let mc_resp = client
        .post(MC_LOGIN_URL)
        .header("Content-Type", "application/json")
        .header("Accept", "application/json")
        .json(&mc_payload)
        .send()
        .await
        .map_err(|e| format!("Error conectando con Minecraft Services: {e}"))?;
    if !mc_resp.status().is_success() {
        let status = mc_resp.status().as_u16();
        let body = mc_resp.text().await.unwrap_or_default();
        eprintln!("[PearHub] Minecraft Services login_with_xbox error (HTTP {status}): {body}");
        return Err(format!(
            "Minecraft Services rechazó el login: {}",
            format_mc_services_error(status, &body)
        ));
    }
    let mc_login: MinecraftLoginResponse = mc_resp
        .json()
        .await
        .map_err(|e| format!("Respuesta de Minecraft Services inválida: {e}"))?;

    // 4. Minecraft Profile (UUID + Username)
    let prof_resp = client
        .get(MC_PROFILE_URL)
        .header("Accept", "application/json")
        .bearer_auth(&mc_login.access_token)
        .send()
        .await
        .map_err(|e| format!("Error obteniendo perfil de Minecraft: {e}"))?;
    if prof_resp.status().as_u16() == 404 {
        return Err("Esta cuenta de Microsoft no posee Minecraft Java Edition.".into());
    }
    if !prof_resp.status().is_success() {
        let status = prof_resp.status().as_u16();
        let body = prof_resp.text().await.unwrap_or_default();
        eprintln!("[PearHub] Minecraft Services profile error (HTTP {status}): {body}");
        return Err(format!(
            "Error consultando perfil Minecraft: {}",
            format_mc_services_error(status, &body)
        ));
    }
    let profile: MinecraftProfileResponse = prof_resp
        .json()
        .await
        .map_err(|e| format!("Perfil de Minecraft inválido: {e}"))?;

    let uuid = format_minecraft_uuid(&profile.id);
    let expires_at = now_unix_secs().saturating_add(mc_login.expires_in);
    Ok(Account {
        id: uuid.clone(),
        username: profile.name,
        uuid,
        account_type: "microsoft".into(),
        access_token: Some(mc_login.access_token),
        refresh_token: ms_token.refresh_token.clone(),
        expires_at: Some(expires_at),
    })
}

fn upsert_microsoft_account(account: Account) -> Result<AccountsState> {
    update(|s| {
        let id = account.id.clone();
        if let Some(existing) = s.accounts.iter_mut().find(|a| a.id == id) {
            let keep_refresh = account
                .refresh_token
                .clone()
                .or_else(|| existing.refresh_token.clone());
            *existing = Account {
                refresh_token: keep_refresh,
                ..account
            };
        } else {
            s.accounts.push(account);
        }
        s.selected_account_id = Some(id);
        Ok(())
    })
}

#[tauri::command]
pub async fn start_microsoft_auth(app: AppHandle) -> Result<MicrosoftAuthInfo> {
    let Some((client_id, _)) = resolve_client_id() else {
        let config_path = microsoft_client_id_path()
            .map(|p| p.to_string_lossy().into_owned())
            .unwrap_or_else(|_| MS_CLIENT_ID_FILE.to_owned());
        let info = build_unconfigured_info(&config_path);
        emit_status(&app, "configuration_required", info.message.clone(), None);
        return Ok(info);
    };

    let client = match http_client() {
        Ok(c) => c,
        Err(e) => {
            emit_status(&app, "error", e.clone(), None);
            return Err(e);
        }
    };
    let body = build_form_body(&[("client_id", &client_id), ("scope", MS_SCOPE)]);
    let resp = match client
        .post(MS_DEVICECODE_URL)
        .header("Content-Type", "application/x-www-form-urlencoded")
        .body(body)
        .send()
        .await
    {
        Ok(r) => r,
        Err(e) => {
            let msg = format!("No se pudo solicitar código de dispositivo a Microsoft: {e}");
            emit_status(&app, "error", msg.clone(), None);
            return Err(msg);
        }
    };
    let status = resp.status();
    let raw_bytes = match resp.bytes().await {
        Ok(b) => b,
        Err(e) => {
            let msg = format!("Error leyendo respuesta devicecode de Microsoft: {e}");
            emit_status(&app, "error", msg.clone(), None);
            return Err(msg);
        }
    };
    if !status.is_success() {
        let detail = String::from_utf8_lossy(&raw_bytes);
        let msg = format!(
            "Microsoft OAuth devicecode falló: {}",
            format_oauth_error(status.as_u16(), &detail)
        );
        emit_status(&app, "error", msg.clone(), None);
        return Err(msg);
    }

    let device = match parse_device_code_response(&raw_bytes) {
        Ok(d) => d,
        Err(e) => {
            emit_status(&app, "error", e.clone(), None);
            return Err(e);
        }
    };

    let my_gen = AUTH_GEN.fetch_add(1, Ordering::SeqCst) + 1;
    let poll_app = app.clone();
    let poll_client = client.clone();
    let poll_client_id = client_id.clone();
    let device_code = device.device_code.clone();
    let mut interval = Duration::from_secs(device.interval.max(3));
    let deadline = now_unix_secs().saturating_add(device.expires_in);

    tauri::async_runtime::spawn(async move {
        emit_status(
            &poll_app,
            "pending",
            "Esperando confirmación en microsoft.com/link...",
            None,
        );
        loop {
            tokio::time::sleep(interval).await;
            if AUTH_GEN.load(Ordering::SeqCst) != my_gen {
                return;
            }
            if now_unix_secs() >= deadline {
                emit_status(&poll_app, "expired", "El código expiró. Intenta nuevamente.", None);
                return;
            }

            let body = build_form_body(&[
                ("grant_type", "urn:ietf:params:oauth:grant-type:device_code"),
                ("client_id", &poll_client_id),
                ("device_code", &device_code),
            ]);
            let token_resp = match poll_client
                .post(MS_TOKEN_URL)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .body(body)
                .send()
                .await
            {
                Ok(r) => r,
                Err(_) => continue,
            };

            let status_code = token_resp.status().as_u16();
            if token_resp.status().is_success() {
                let Ok(ms_token) = token_resp.json::<TokenResponse>().await else {
                    emit_status(&poll_app, "error", "Token OAuth recibido con formato inválido.", None);
                    return;
                };
                emit_status(&poll_app, "exchanging", "Autenticando con Xbox Live y Minecraft...", None);
                match exchange_ms_for_minecraft(&poll_client, &ms_token).await {
                    Ok(account) => {
                        let name = account.username.clone();
                        match upsert_microsoft_account(account) {
                            Ok(new_state) => {
                                emit_status(
                                    &poll_app,
                                    "success",
                                    format!("Sesión iniciada como {name}"),
                                    Some(new_state),
                                );
                            }
                            Err(e) => emit_status(&poll_app, "error", e, None),
                        }
                    }
                    Err(e) => emit_status(&poll_app, "error", e, None),
                }
                return;
            }

            let raw_body = token_resp.text().await.unwrap_or_default();
            let err_body = serde_json::from_str::<TokenErrorResponse>(&raw_body)
                .unwrap_or(TokenErrorResponse {
                    error: None,
                    error_description: None,
                });
            match err_body.error.as_deref() {
                Some("authorization_pending") => {}
                Some("slow_down") => {
                    interval = (interval + Duration::from_secs(5)).min(Duration::from_secs(20));
                }
                Some("access_denied") => {
                    emit_status(
                        &poll_app,
                        "error",
                        format!(
                            "Inicio de sesión denegado por el usuario ({}).",
                            format_oauth_error(status_code, &raw_body)
                        ),
                        None,
                    );
                    return;
                }
                Some("expired_token") => {
                    emit_status(&poll_app, "expired", "El código expiró. Intenta nuevamente.", None);
                    return;
                }
                _ => {
                    emit_status(
                        &poll_app,
                        "error",
                        format!("Error OAuth: {}", format_oauth_error(status_code, &raw_body)),
                        None,
                    );
                    return;
                }
            }
        }
    });

    let copied = copy_to_clipboard(&device.user_code);
    let message = if copied {
        "Código copiado al portapapeles. Pega con Ctrl+V en el navegador para iniciar sesión."
    } else {
        "Abre el enlace e introduce el código para vincular tu cuenta Microsoft."
    };

    Ok(MicrosoftAuthInfo {
        status: "pending".into(),
        verification_uri: Some(device.verification_uri),
        user_code: Some(device.user_code),
        expires_in: Some(device.expires_in),
        message: message.into(),
    })
}

#[tauri::command]
pub fn cancel_microsoft_auth(app: AppHandle) -> Result<()> {
    AUTH_GEN.fetch_add(1, Ordering::SeqCst);
    emit_status(&app, "cancelled", "Inicio de sesión cancelado.", None);
    Ok(())
}

async fn refresh_token_flow(account_id: &str) -> Result<AccountsState> {
    let (client_id, _) = resolve_client_id().ok_or(
        "Configura PEARHUB_MS_CLIENT_ID, microsoft_client_id.txt o AZURE_CLIENT_ID para refrescar la sesión de Microsoft.",
    )?;
    let state = list_accounts()?;
    let target = state
        .accounts
        .into_iter()
        .find(|a| a.id == account_id)
        .ok_or("Cuenta inexistente")?;
    if target.account_type != "microsoft" {
        return list_accounts();
    }
    let refresh_token = target
        .refresh_token
        .ok_or("No hay refresh token guardado; inicia sesión nuevamente.")?;

    let client = http_client()?;
    let body = build_form_body(&[
        ("grant_type", "refresh_token"),
        ("client_id", &client_id),
        ("refresh_token", &refresh_token),
        ("scope", MS_SCOPE),
    ]);
    let resp = client
        .post(MS_TOKEN_URL)
        .header("Content-Type", "application/x-www-form-urlencoded")
        .body(body)
        .send()
        .await
        .map_err(|e| format!("Error refrescando token Microsoft: {e}"))?;
    if !resp.status().is_success() {
        let status = resp.status().as_u16();
        let body = resp.text().await.unwrap_or_default();
        return Err(format!(
            "No se pudo refrescar el token de Microsoft ({}). Vuelve a iniciar sesión.",
            format_oauth_error(status, &body)
        ));
    }
    let mut ms_token: TokenResponse = resp
        .json()
        .await
        .map_err(|e| format!("Respuesta de refresh inválida: {e}"))?;
    if ms_token.refresh_token.is_none() {
        ms_token.refresh_token = Some(refresh_token);
    }

    let updated = exchange_ms_for_minecraft(&client, &ms_token).await?;
    upsert_microsoft_account(updated)
}

#[tauri::command]
pub async fn refresh_microsoft_account(account_id: String) -> Result<AccountsState> {
    refresh_token_flow(&account_id).await
}

pub async fn ensure_fresh_microsoft_account(account: Account) -> Result<Account> {
    if account.account_type != "microsoft" {
        return Ok(account);
    }
    let needs_refresh = match (account.access_token.as_ref(), account.expires_at) {
        (None, _) => true,
        (Some(_), Some(exp)) => now_unix_secs().saturating_add(300) >= exp,
        (Some(_), None) => false,
    };
    if !needs_refresh {
        return Ok(account);
    }
    let refreshed = refresh_token_flow(&account.id).await?;
    refreshed
        .accounts
        .into_iter()
        .find(|a| a.id == account.id)
        .ok_or_else(|| "La cuenta refrescada no se encontró".into())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn steve_uuid() {
        assert_eq!(offline_uuid("Steve"), "5627dd98-e6be-3c21-b8a8-e92344183641");
    }

    #[test]
    fn formats_raw_minecraft_uuid() {
        assert_eq!(
            format_minecraft_uuid("85312dcbc93847f49527dc7321e13cb9"),
            "85312dcb-c938-47f4-9527-dc7321e13cb9"
        );
        assert_eq!(
            format_minecraft_uuid("85312dcb-c938-47f4-9527-dc7321e13cb9"),
            "85312dcb-c938-47f4-9527-dc7321e13cb9"
        );
    }

    #[test]
    fn maps_xsts_error_codes() {
        assert!(xsts_error_message(2148916233).contains("Xbox Live"));
        assert!(xsts_error_message(2148916238).contains("familia"));
        assert!(xsts_error_message(999).contains("999"));
    }

    #[test]
    fn external_url_allowlist_blocks_arbitrary_urls() {
        assert!(is_allowed_external_url("https://www.microsoft.com/link"));
        assert!(is_allowed_external_url("https://microsoft.com/link?otc=1234"));
        assert!(!is_allowed_external_url("http://evil.example/link"));
        assert!(!is_allowed_external_url("cmd.exe /c calc"));
    }

    #[test]
    fn missing_client_id_returns_none_and_no_verification_uri() {
        assert!(resolve_client_id_from(None, None, "", "").is_none());
        assert!(resolve_client_id_from(Some("   "), None, "  ", "  ").is_none());
        let info = build_unconfigured_info("C:\\Users\\test\\AppData\\Roaming\\.pearhub\\microsoft_client_id.txt");
        assert_eq!(info.status, "configuration_required");
        assert!(info.verification_uri.is_none());
        assert!(info.user_code.is_none());
        assert!(info.expires_in.is_none());
        assert!(info.message.contains("PEARHUB_MS_CLIENT_ID"));
        assert!(info.message.contains("microsoft_client_id.txt"));
    }

    #[test]
    fn default_client_id_fallback_is_used_when_others_empty() {
        assert_eq!(
            resolve_client_id_from(None, None, "", DEFAULT_MS_CLIENT_ID),
            Some(("fcb7558c-d416-4c10-b50e-27cfccb0171c".into(), "default"))
        );
        assert_eq!(
            resolve_client_id_from(Some("  "), None, "  ", DEFAULT_MS_CLIENT_ID),
            Some(("fcb7558c-d416-4c10-b50e-27cfccb0171c".into(), "default"))
        );
    }

    #[test]
    fn client_id_reads_file_skipping_comments_and_respects_env_precedence() {
        let tmp = tempfile::NamedTempFile::new().expect("create temp file");
        fs::write(
            tmp.path(),
            "\n# comment line\n   # indented comment\n  11111111-2222-3333-4444-555555555555  \nignored-second-line\n",
        )
        .expect("write temp file");

        assert_eq!(
            resolve_client_id_from(None, Some(tmp.path()), "builtin-id", DEFAULT_MS_CLIENT_ID),
            Some(("11111111-2222-3333-4444-555555555555".into(), "file"))
        );
        assert_eq!(
            resolve_client_id_from(Some("  env-id  "), Some(tmp.path()), "builtin-id", DEFAULT_MS_CLIENT_ID),
            Some(("env-id".into(), "env"))
        );
        assert_eq!(
            resolve_client_id_from(Some("   "), None, "  builtin-id ", DEFAULT_MS_CLIENT_ID),
            Some(("builtin-id".into(), "builtin"))
        );

        fs::write(tmp.path(), "# only comments\n\n").expect("write comments only");
        assert_eq!(
            resolve_client_id_from(None, Some(tmp.path()), "builtin-id", DEFAULT_MS_CLIENT_ID),
            Some(("builtin-id".into(), "builtin"))
        );
        assert_eq!(
            resolve_client_id_from(None, Some(tmp.path()), "", DEFAULT_MS_CLIENT_ID),
            Some(("fcb7558c-d416-4c10-b50e-27cfccb0171c".into(), "default"))
        );
        assert!(resolve_client_id_from(None, Some(tmp.path()), "", "").is_none());
    }

    #[test]
    fn device_code_parser_validates_user_code_and_uri() {
        let valid = br#"{
            "device_code": "dev-123",
            "user_code": " ABCD-EFGH ",
            "verification_uri": "https://www.microsoft.com/link",
            "expires_in": 900,
            "interval": 5
        }"#;
        let parsed = parse_device_code_response(valid).expect("valid devicecode");
        assert_eq!(parsed.device_code, "dev-123");
        assert_eq!(parsed.user_code, "ABCD-EFGH");
        assert_eq!(parsed.verification_uri, "https://www.microsoft.com/link");
        assert_eq!(parsed.interval, 5);

        let empty_code = br#"{
            "device_code": "dev-123",
            "user_code": "   ",
            "verification_uri": "https://www.microsoft.com/link",
            "expires_in": 900
        }"#;
        assert!(parse_device_code_response(empty_code).is_err());

        let bad_uri = br#"{
            "device_code": "dev-123",
            "user_code": "ABCD-EFGH",
            "verification_uri": "https://evil.example/link",
            "expires_in": 900
        }"#;
        assert!(parse_device_code_response(bad_uri).is_err());
    }

    #[test]
    fn format_oauth_error_includes_status_error_and_description() {
        let json_body = r#"{"error":"invalid_client","error_description":"AADSTS700016: Application not found."}"#;
        assert_eq!(
            format_oauth_error(400, json_body),
            "HTTP 400 (invalid_client): AADSTS700016: Application not found."
        );
        assert_eq!(
            format_oauth_error(401, r#"{"error":"unauthorized_client"}"#),
            "HTTP 401 (unauthorized_client)"
        );
        assert_eq!(format_oauth_error(500, "gateway error"), "HTTP 500: gateway error");
        assert_eq!(format_oauth_error(503, "   "), "HTTP 503");
    }

    #[test]
    fn format_mc_services_error_extracts_json_fields() {
        let full = r#"{"error":"FORBIDDEN","errorMessage":"Invalid app registration","path":"/authentication/login_with_xbox"}"#;
        assert_eq!(
            format_mc_services_error(403, full),
            "HTTP 403 (FORBIDDEN) [/authentication/login_with_xbox]: Invalid app registration"
        );
        let mojang_403 = r#"{"path":"/authentication/login_with_xbox","errorMessage":"Invalid app registration, see https://aka.ms/AppRegInfo for more information"}"#;
        assert_eq!(
            format_mc_services_error(403, mojang_403),
            "HTTP 403 [/authentication/login_with_xbox]: Invalid app registration, see https://aka.ms/AppRegInfo for more information"
        );
        assert_eq!(format_mc_services_error(502, "bad gateway"), "HTTP 502: bad gateway");
        assert_eq!(format_mc_services_error(503, "  "), "HTTP 503");
    }
}
