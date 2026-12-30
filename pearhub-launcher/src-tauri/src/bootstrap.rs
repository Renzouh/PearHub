use crate::{
    config::{err, load_config, pearhub_home, LauncherConfig},
    instance::{self, InstanceCheckResult},
    Result,
};
use futures_util::StreamExt;
use reqwest::Client;
use serde::{Deserialize, Serialize};
use sha1::{Digest, Sha1};
use std::{
    collections::{HashMap, HashSet},
    fs,
    io::{self, Read},
    path::{Component, Path, PathBuf},
    sync::{
        atomic::{AtomicU64, Ordering},
        Arc, OnceLock,
    },
    time::{Duration, Instant},
};
use tauri::{AppHandle, Emitter};
use tokio::{sync::Semaphore, task::JoinSet};
use zip::ZipArchive;

pub const BOOTSTRAP_EVENT: &str = "bootstrap-progress";
const TEMURIN_JRE8_URL: &str =
    "https://api.adoptium.net/v3/binary/latest/8/ga/windows/x64/jre/hotspot/normal/eclipse?project=jdk";
const MOJANG_MANIFEST_URL: &str =
    "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
const MOJANG_LIBRARIES_BASE: &str = "https://libraries.minecraft.net/";
const MAVEN_CENTRAL_BASE: &str = "https://repo1.maven.org/maven2/";
const MOJANG_RESOURCES_BASE: &str = "https://resources.download.minecraft.net/";

/// Placeholder URL for downloading PearHub Client updates from GitHub Releases.
/// Can be overridden at runtime via the `PEARHUB_CLIENT_URL` environment variable.
pub const PEARHUB_CLIENT_RELEASE_URL: &str =
    "https://github.com/pearhub/pearhub-client/releases/latest/download/pearhub-client-1.0.0.jar";

const CLIENT_JAR_NAME: &str = "pearhub-client-1.0.0.jar";
pub const OPTIFINE_JAR_NAME: &str = "OptiFine_1.7.10_HD_U_E7.jar";
const OPTIFINE_E7_SHA1: &str = "2130d7266224da6a7325051e37444f7e7c19277c";
const OPTIFINE_MIRROR_BMCL: &str = "https://bmclapi2.bangbang93.com/optifine/1.7.10/HD_U/E7";
const OPTIFINE_RELEASE_URL: &str =
    "https://github.com/pearhub/pearhub-client/releases/latest/download/OptiFine_1.7.10_HD_U_E7.jar";

static BOOTSTRAP_LOCK: OnceLock<tokio::sync::Mutex<()>> = OnceLock::new();

#[derive(Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct BootstrapProgress {
    pub stage: String,
    pub current: u64,
    pub total: u64,
    pub percent: u8,
}

#[derive(Deserialize)]
struct VersionManifest {
    versions: Vec<ManifestEntry>,
}

#[derive(Deserialize)]
struct ManifestEntry {
    id: String,
    url: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct VersionMetadata {
    downloads: VersionDownloads,
    asset_index: AssetIndexRef,
    libraries: Vec<LibraryEntry>,
}

#[derive(Deserialize)]
struct VersionDownloads {
    client: DownloadArtifact,
}

#[derive(Deserialize)]
struct DownloadArtifact {
    url: String,
    sha1: Option<String>,
    size: Option<u64>,
    path: Option<String>,
}

#[derive(Deserialize)]
struct AssetIndexRef {
    id: String,
    url: String,
    sha1: Option<String>,
}

#[derive(Deserialize)]
struct LibraryEntry {
    name: Option<String>,
    downloads: Option<LibraryDownloads>,
    rules: Option<Vec<RuleEntry>>,
    natives: Option<HashMap<String, String>>,
}

#[derive(Deserialize)]
struct LibraryDownloads {
    artifact: Option<DownloadArtifact>,
    classifiers: Option<HashMap<String, DownloadArtifact>>,
}

#[derive(Deserialize)]
struct RuleEntry {
    action: String,
    os: Option<RuleOs>,
}

#[derive(Deserialize)]
struct RuleOs {
    name: Option<String>,
    arch: Option<String>,
}

#[derive(Deserialize)]
struct AssetIndex {
    objects: HashMap<String, AssetObject>,
}

#[derive(Deserialize)]
struct AssetObject {
    hash: String,
    size: u64,
}

#[derive(Clone, Debug, PartialEq, Eq)]
struct LibTask {
    rel_path: String,
    urls: Vec<String>,
    sha1: Option<String>,
    size: Option<u64>,
    is_native: bool,
}

fn library_urls(primary_url: &str, rel_path: &str) -> Vec<String> {
    let mut urls = vec![primary_url.to_owned()];
    let clean_rel = rel_path.trim_start_matches('/');
    let maven_url = format!("{MAVEN_CENTRAL_BASE}{clean_rel}");
    if !urls.iter().any(|u| u == &maven_url) {
        urls.push(maven_url);
    }
    urls
}

fn lock() -> &'static tokio::sync::Mutex<()> {
    BOOTSTRAP_LOCK.get_or_init(|| tokio::sync::Mutex::new(()))
}

pub fn emit_progress(app: &AppHandle, stage: &str, current: u64, total: u64) {
    let percent = if total == 0 {
        0
    } else {
        ((current.min(total) as f64 / total as f64) * 100.0).round() as u8
    };
    let _ = app.emit(
        BOOTSTRAP_EVENT,
        BootstrapProgress {
            stage: stage.to_owned(),
            current,
            total,
            percent: percent.min(100),
        },
    );
}

fn build_client() -> Result<Client> {
    Client::builder()
        .user_agent("PearHub-Launcher/1.0.0")
        .connect_timeout(Duration::from_secs(20))
        .timeout(Duration::from_secs(600))
        .build()
        .map_err(|e| format!("No se pudo iniciar cliente HTTP: {e}"))
}

fn sha1_hex(path: &Path) -> Option<String> {
    let mut file = fs::File::open(path).ok()?;
    let mut hasher = Sha1::new();
    let mut buf = [0u8; 64 * 1024];
    loop {
        let n = file.read(&mut buf).ok()?;
        if n == 0 {
            break;
        }
        hasher.update(&buf[..n]);
    }
    let digest = hasher.finalize();
    let mut hex = String::with_capacity(40);
    for b in digest {
        hex.push_str(&format!("{b:02x}"));
    }
    Some(hex)
}

fn matches_sha1(path: &Path, expected: Option<&str>) -> bool {
    if !path.is_file() {
        return false;
    }
    match expected {
        Some(exp) => sha1_hex(path)
            .map(|h| h.eq_ignore_ascii_case(exp))
            .unwrap_or(false),
        None => true,
    }
}

fn matches_size_or_sha1(path: &Path, size: Option<u64>, expected_sha1: Option<&str>) -> bool {
    let Ok(meta) = fs::metadata(path) else {
        return false;
    };
    if !meta.is_file() {
        return false;
    }
    if let Some(expected_size) = size {
        if meta.len() != expected_size {
            return false;
        }
    }
    matches_sha1(path, expected_sha1)
}

fn safe_join(base: &Path, entry_name: &str) -> Option<PathBuf> {
    let normalized = entry_name.replace('\\', "/");
    let mut out = base.to_path_buf();
    for component in Path::new(&normalized).components() {
        match component {
            Component::Normal(part) => out.push(part),
            Component::CurDir => {}
            Component::ParentDir | Component::RootDir | Component::Prefix(_) => return None,
        }
    }
    Some(out)
}

async fn download_bytes_with_retry(client: &Client, url: &str, max_attempts: usize) -> Result<Vec<u8>> {
    let mut last_err = String::new();
    for attempt in 1..=max_attempts {
        match client.get(url).send().await {
            Ok(resp) if resp.status().is_success() => match resp.bytes().await {
                Ok(bytes) => return Ok(bytes.to_vec()),
                Err(e) => last_err = format!("Error leyendo respuesta de {url}: {e}"),
            },
            Ok(resp) => last_err = format!("HTTP {} al descargar {url}", resp.status()),
            Err(e) => last_err = format!("Error de red en {url}: {e}"),
        }
        if attempt < max_attempts {
            tokio::time::sleep(Duration::from_millis(350 * (1u64 << (attempt - 1)))).await;
        }
    }
    Err(last_err)
}

async fn download_file_with_retry<F>(
    client: &Client,
    url: &str,
    dest: &Path,
    expected_sha1: Option<&str>,
    max_attempts: usize,
    mut on_bytes: F,
) -> Result<()>
where
    F: FnMut(u64, u64),
{
    let parent = dest.parent().ok_or("Ruta de destino inválida")?;
    fs::create_dir_all(parent).map_err(err)?;

    let mut last_err = String::new();
    for attempt in 1..=max_attempts {
        let tmp_name = format!(
            ".{}.part-{}-{}",
            dest.file_name().unwrap_or_default().to_string_lossy(),
            std::process::id(),
            attempt
        );
        let tmp_path = parent.join(tmp_name);

        let mut permanent = false;
        let result: Result<()> = async {
            let resp = client
                .get(url)
                .send()
                .await
                .map_err(|e| format!("Error de red en {url}: {e}"))?;
            let status = resp.status();
            if !status.is_success() {
                if matches!(status.as_u16(), 403 | 404 | 410) {
                    permanent = true;
                }
                return Err(format!("HTTP {status} en {url}"));
            }
            let total = resp.content_length().unwrap_or(0);
            let mut downloaded: u64 = 0;
            let mut last_emit = Instant::now();
            let mut file = tokio::fs::File::create(&tmp_path).await.map_err(err)?;
            let mut stream = resp.bytes_stream();
            while let Some(chunk) = stream.next().await {
                let data = chunk.map_err(|e| format!("Stream interrumpido en {url}: {e}"))?;
                tokio::io::AsyncWriteExt::write_all(&mut file, &data)
                    .await
                    .map_err(err)?;
                downloaded += data.len() as u64;
                if last_emit.elapsed() >= Duration::from_millis(80) {
                    on_bytes(downloaded, total);
                    last_emit = Instant::now();
                }
            }
            tokio::io::AsyncWriteExt::flush(&mut file)
                .await
                .map_err(err)?;
            drop(file);
            on_bytes(downloaded, total.max(downloaded));

            if let Some(exp) = expected_sha1 {
                let actual = sha1_hex(&tmp_path).unwrap_or_default();
                if !actual.eq_ignore_ascii_case(exp) {
                    return Err(format!(
                        "SHA-1 mismatch en {url} (esperado {exp}, recibido {actual})"
                    ));
                }
            }

            if dest.exists() {
                let _ = fs::remove_file(dest);
            }
            fs::rename(&tmp_path, dest).map_err(err)?;
            Ok(())
        }
        .await;

        match result {
            Ok(()) => return Ok(()),
            Err(e) => {
                let _ = fs::remove_file(&tmp_path);
                last_err = e;
                if permanent {
                    break;
                }
                if attempt < max_attempts {
                    tokio::time::sleep(Duration::from_millis(400 * (1u64 << (attempt - 1)))).await;
                }
            }
        }
    }
    Err(last_err)
}

async fn download_file_from_mirrors<F>(
    client: &Client,
    urls: &[String],
    dest: &Path,
    expected_sha1: Option<&str>,
    max_attempts: usize,
    mut on_bytes: F,
) -> Result<()>
where
    F: FnMut(u64, u64),
{
    let mut errors = Vec::new();
    for url in urls {
        match download_file_with_retry(client, url, dest, expected_sha1, max_attempts, |d, t| {
            on_bytes(d, t)
        })
        .await
        {
            Ok(()) => return Ok(()),
            Err(e) => errors.push(format!("{url} -> {e}")),
        }
    }
    Err(format!("[{}]", errors.join(" | ")))
}

fn rules_allow_windows(rules: Option<&[RuleEntry]>) -> bool {
    let Some(rules) = rules else {
        return true;
    };
    if rules.is_empty() {
        return true;
    }
    let mut allowed = false;
    for rule in rules {
        let matches = match &rule.os {
            None => true,
            Some(os) => {
                let name_ok = os.name.as_deref().map(|n| n == "windows").unwrap_or(true);
                let arch_ok = os
                    .arch
                    .as_deref()
                    .map(|a| a == "x86_64" || a == "amd64" || a == "64")
                    .unwrap_or(true);
                name_ok && arch_ok
            }
        };
        if matches {
            allowed = rule.action == "allow";
        }
    }
    allowed
}

fn is_overridden_lwjgl(name: Option<&str>) -> bool {
    let Some(name) = name else {
        return false;
    };
    let coords = [
        "org.lwjgl.lwjgl:lwjgl:",
        "org.lwjgl.lwjgl:lwjgl_util:",
        "org.lwjgl.lwjgl:lwjgl-platform:",
    ];
    coords.iter().any(|prefix| name.starts_with(prefix))
        && !name.contains("2.9.4-nightly-20150209")
}

fn required_override_libraries() -> Vec<LibTask> {
    let lw = "net/minecraft/launchwrapper/1.12/launchwrapper-1.12.jar";
    let asm = "org/ow2/asm/asm-debug-all/5.0.3/asm-debug-all-5.0.3.jar";
    let lwjgl = "org/lwjgl/lwjgl/lwjgl/2.9.4-nightly-20150209/lwjgl-2.9.4-nightly-20150209.jar";
    let lwjgl_util =
        "org/lwjgl/lwjgl/lwjgl_util/2.9.4-nightly-20150209/lwjgl_util-2.9.4-nightly-20150209.jar";
    let lwjgl_natives = "org/lwjgl/lwjgl/lwjgl-platform/2.9.4-nightly-20150209/lwjgl-platform-2.9.4-nightly-20150209-natives-windows.jar";

    vec![
        LibTask {
            rel_path: lw.into(),
            urls: library_urls(&format!("{MOJANG_LIBRARIES_BASE}{lw}"), lw),
            sha1: Some("111e7bea9c968cdb3d06ef4632bf7ff0824d0f36".into()),
            size: Some(32999),
            is_native: false,
        },
        LibTask {
            rel_path: asm.into(),
            urls: vec![
                format!("{MAVEN_CENTRAL_BASE}{asm}"),
                format!("{MOJANG_LIBRARIES_BASE}{asm}"),
            ],
            sha1: Some("f9e364ae2a66ce2a543012a4668856e84e5dab74".into()),
            size: Some(378662),
            is_native: false,
        },
        LibTask {
            rel_path: lwjgl.into(),
            urls: library_urls(&format!("{MOJANG_LIBRARIES_BASE}{lwjgl}"), lwjgl),
            sha1: Some("697517568c68e78ae0b4544145af031c81082dfe".into()),
            size: Some(1_047_168),
            is_native: false,
        },
        LibTask {
            rel_path: lwjgl_util.into(),
            urls: library_urls(&format!("{MOJANG_LIBRARIES_BASE}{lwjgl_util}"), lwjgl_util),
            sha1: Some("d51a7c040a721d13efdfbd34f8b257b2df882ad0".into()),
            size: Some(173_887),
            is_native: false,
        },
        LibTask {
            rel_path: lwjgl_natives.into(),
            urls: library_urls(
                &format!("{MOJANG_LIBRARIES_BASE}{lwjgl_natives}"),
                lwjgl_natives,
            ),
            sha1: Some("b84d5102b9dbfabfeb5e43c7e2828d98a7fc80e0".into()),
            size: Some(613_748),
            is_native: true,
        },
    ]
}

fn collect_libraries(metadata: &VersionMetadata) -> Vec<LibTask> {
    let mut seen = HashSet::new();
    let mut tasks = Vec::new();

    let mut push_unique = |task: LibTask| {
        if seen.insert(task.rel_path.clone()) {
            tasks.push(task);
        }
    };

    for lib in &metadata.libraries {
        if !rules_allow_windows(lib.rules.as_deref()) {
            continue;
        }
        if is_overridden_lwjgl(lib.name.as_deref()) {
            continue;
        }
        let Some(downloads) = &lib.downloads else {
            continue;
        };
        if let Some(artifact) = &downloads.artifact {
            if let Some(rel) = &artifact.path {
                push_unique(LibTask {
                    rel_path: rel.clone(),
                    urls: library_urls(&artifact.url, rel),
                    sha1: artifact.sha1.clone(),
                    size: artifact.size,
                    is_native: false,
                });
            }
        }
        if let (Some(natives), Some(classifiers)) = (&lib.natives, &downloads.classifiers) {
            if let Some(raw_key) = natives.get("windows") {
                let key = raw_key.replace("${arch}", "64");
                if let Some(native_art) = classifiers.get(&key) {
                    if let Some(rel) = &native_art.path {
                        push_unique(LibTask {
                            rel_path: rel.clone(),
                            urls: library_urls(&native_art.url, rel),
                            sha1: native_art.sha1.clone(),
                            size: native_art.size,
                            is_native: true,
                        });
                    }
                }
            }
        }
    }

    for extra in required_override_libraries() {
        push_unique(extra);
    }

    tasks
}

fn extract_jre_zip(zip_path: &Path, dest_dir: &Path) -> Result<()> {
    let file = fs::File::open(zip_path).map_err(err)?;
    let mut archive = ZipArchive::new(file).map_err(|e| format!("Zip de Java 8 inválido: {e}"))?;

    if dest_dir.exists() {
        fs::remove_dir_all(dest_dir).map_err(err)?;
    }
    fs::create_dir_all(dest_dir).map_err(err)?;

    for i in 0..archive.len() {
        let mut entry = archive.by_index(i).map_err(err)?;
        let raw_name = entry.name().replace('\\', "/");
        let trimmed = raw_name.trim_start_matches('/');
        // Strip Temurin's single top-level directory (e.g. jdk8uXXX-jre/)
        let rel = match trimmed.split_once('/') {
            Some((_, rest)) if !rest.is_empty() => rest,
            _ => continue,
        };
        let Some(out_path) = safe_join(dest_dir, rel) else {
            continue;
        };
        if entry.is_dir() || raw_name.ends_with('/') {
            fs::create_dir_all(&out_path).map_err(err)?;
        } else {
            if let Some(parent) = out_path.parent() {
                fs::create_dir_all(parent).map_err(err)?;
            }
            let mut out = fs::File::create(&out_path).map_err(err)?;
            io::copy(&mut entry, &mut out).map_err(err)?;
        }
    }
    Ok(())
}

async fn ensure_java8(app: &AppHandle, client: &Client) -> Result<()> {
    if instance::find_portable_java().is_some() {
        return Ok(());
    }
    let runtime_root = pearhub_home()?.join("runtime");
    fs::create_dir_all(&runtime_root).map_err(err)?;
    let target = runtime_root.join("java8");
    let staging = runtime_root.join(format!(".java8-staging-{}", std::process::id()));
    let zip_path = runtime_root.join(format!("temurin-jre8-{}.zip", std::process::id()));

    emit_progress(app, "java8", 0, 100);
    let dl_result = download_file_with_retry(client, TEMURIN_JRE8_URL, &zip_path, None, 3, |done, total| {
        let pct = if total > 0 {
            ((done as f64 / total as f64) * 85.0).round() as u64
        } else {
            0
        };
        emit_progress(app, "java8", pct.min(85), 100);
    })
    .await;

    if let Err(e) = dl_result {
        let _ = fs::remove_file(&zip_path);
        return Err(format!("No se pudo descargar Java 8 portable (Temurin): {e}"));
    }

    emit_progress(app, "java8", 88, 100);
    let zip_clone = zip_path.clone();
    let staging_clone = staging.clone();
    let extract_res = tokio::task::spawn_blocking(move || extract_jre_zip(&zip_clone, &staging_clone))
        .await
        .map_err(|e| format!("Error extrayendo Java 8: {e}"))?;
    let _ = fs::remove_file(&zip_path);

    if let Err(e) = extract_res {
        let _ = fs::remove_dir_all(&staging);
        return Err(e);
    }

    let javaw = staging.join("bin/javaw.exe");
    if !javaw.is_file() {
        let _ = fs::remove_dir_all(&staging);
        return Err("El archivo extraído de Temurin JRE 8 no contiene bin/javaw.exe".into());
    }

    if target.exists() {
        fs::remove_dir_all(&target).map_err(err)?;
    }
    fs::rename(&staging, &target).map_err(err)?;
    emit_progress(app, "java8", 100, 100);
    Ok(())
}

async fn ensure_vanilla_client(
    app: &AppHandle,
    client: &Client,
    root: &Path,
) -> Result<VersionMetadata> {
    let meta_path = root.join("versions/1.7.10/1.7.10.json");
    let client_jar = instance::minecraft(root);

    let metadata: VersionMetadata = match download_bytes_with_retry(client, MOJANG_MANIFEST_URL, 3).await {
        Ok(manifest_bytes) => {
            let manifest: VersionManifest = serde_json::from_slice(&manifest_bytes)
                .map_err(|e| format!("Manifest de Mojang inválido: {e}"))?;
            let entry = manifest
                .versions
                .into_iter()
                .find(|v| v.id == "1.7.10")
                .ok_or("Minecraft 1.7.10 no encontrado en el manifest de Mojang")?;
            let meta_bytes = download_bytes_with_retry(client, &entry.url, 3).await?;
            let parsed: VersionMetadata = serde_json::from_slice(&meta_bytes)
                .map_err(|e| format!("Metadata de 1.7.10 inválida: {e}"))?;
            if let Some(parent) = meta_path.parent() {
                fs::create_dir_all(parent).map_err(err)?;
            }
            fs::write(&meta_path, &meta_bytes).map_err(err)?;
            parsed
        }
        Err(network_err) => {
            if meta_path.is_file() {
                let cached = fs::read(&meta_path).map_err(err)?;
                serde_json::from_slice(&cached)
                    .map_err(|e| format!("Metadata local de 1.7.10 corrupta: {e}"))?
            } else {
                return Err(format!("Sin conexión a Mojang: {network_err}"));
            }
        }
    };

    let client_dl = &metadata.downloads.client;
    if !matches_size_or_sha1(&client_jar, client_dl.size, client_dl.sha1.as_deref()) {
        emit_progress(app, "client_jar", 0, client_dl.size.unwrap_or(100));
        download_file_with_retry(
            client,
            &client_dl.url,
            &client_jar,
            client_dl.sha1.as_deref(),
            4,
            |done, total| {
                emit_progress(app, "client_jar", done, total.max(done));
            },
        )
        .await
        .map_err(|e| format!("Error descargando Minecraft 1.7.10.jar: {e}"))?;
        emit_progress(app, "client_jar", 100, 100);
    }

    Ok(metadata)
}

async fn ensure_libraries(
    app: &AppHandle,
    client: &Client,
    root: &Path,
    metadata: &VersionMetadata,
) -> Result<Vec<PathBuf>> {
    let tasks = collect_libraries(metadata);
    let libs_dir = root.join("libraries");
    fs::create_dir_all(&libs_dir).map_err(err)?;

    let mut native_jars = Vec::new();
    let mut missing = Vec::new();
    for task in tasks {
        let dest = libs_dir.join(&task.rel_path);
        if task.is_native {
            native_jars.push(dest.clone());
        }
        if !matches_size_or_sha1(&dest, task.size, task.sha1.as_deref()) {
            missing.push((task, dest));
        }
    }

    if !missing.is_empty() {
        let total = missing.len() as u64;
        let done = Arc::new(AtomicU64::new(0));
        let sem = Arc::new(Semaphore::new(6));
        emit_progress(app, "libraries", 0, total);

        let mut set = JoinSet::new();
        for (task, dest) in missing {
            let client = client.clone();
            let app = app.clone();
            let done = Arc::clone(&done);
            let sem = Arc::clone(&sem);
            set.spawn(async move {
                let _permit = sem.acquire_owned().await.map_err(err)?;
                download_file_from_mirrors(
                    &client,
                    &task.urls,
                    &dest,
                    task.sha1.as_deref(),
                    4,
                    |_, _| {},
                )
                .await
                .map_err(|e| format!("Error descargando librería {}: {e}", task.rel_path))?;
                let count = done.fetch_add(1, Ordering::Relaxed) + 1;
                emit_progress(&app, "libraries", count, total);
                Ok::<(), String>(())
            });
        }

        while let Some(res) = set.join_next().await {
            res.map_err(|e| format!("Fallo interno descargando librerías: {e}"))??;
        }
    }

    Ok(native_jars)
}

fn extract_dlls_from_jars(native_jars: &[PathBuf], natives_dir: &Path) -> Result<()> {
    fs::create_dir_all(natives_dir).map_err(err)?;
    for jar_path in native_jars {
        if !jar_path.is_file() {
            continue;
        }
        let file = fs::File::open(jar_path).map_err(err)?;
        let mut archive =
            ZipArchive::new(file).map_err(|e| format!("Native JAR inválido {}: {e}", jar_path.display()))?;
        for i in 0..archive.len() {
            let mut entry = archive.by_index(i).map_err(err)?;
            let raw_name = entry.name().replace('\\', "/");
            if entry.is_dir() || raw_name.starts_with("META-INF/") {
                continue;
            }
            if !raw_name.to_ascii_lowercase().ends_with(".dll") {
                continue;
            }
            let Some(file_name) = Path::new(&raw_name).file_name() else {
                continue;
            };
            let out_path = natives_dir.join(file_name);
            let mut out = fs::File::create(&out_path).map_err(err)?;
            io::copy(&mut entry, &mut out).map_err(err)?;
        }
    }
    Ok(())
}

async fn ensure_natives(app: &AppHandle, root: &Path, native_jars: Vec<PathBuf>) -> Result<()> {
    let natives_dir = root.join("natives");
    let has_lwjgl = natives_dir.join("lwjgl64.dll").is_file() || natives_dir.join("lwjgl.dll").is_file();
    if has_lwjgl {
        return Ok(());
    }
    emit_progress(app, "natives", 0, 100);
    tokio::task::spawn_blocking(move || extract_dlls_from_jars(&native_jars, &natives_dir))
        .await
        .map_err(|e| format!("Error extrayendo natives: {e}"))??;
    emit_progress(app, "natives", 100, 100);
    Ok(())
}

async fn ensure_assets(
    app: &AppHandle,
    client: &Client,
    root: &Path,
    metadata: &VersionMetadata,
) -> Result<()> {
    let index_ref = &metadata.asset_index;
    let index_path = root
        .join("assets/indexes")
        .join(format!("{}.json", index_ref.id));
    if !matches_sha1(&index_path, index_ref.sha1.as_deref()) {
        emit_progress(app, "assets", 0, 100);
        download_file_with_retry(
            client,
            &index_ref.url,
            &index_path,
            index_ref.sha1.as_deref(),
            4,
            |_, _| {},
        )
        .await
        .map_err(|e| format!("Error descargando índice de assets {}: {e}", index_ref.id))?;
    }

    let index_bytes = fs::read(&index_path).map_err(err)?;
    let asset_index: AssetIndex = serde_json::from_slice(&index_bytes)
        .map_err(|e| format!("Índice de assets inválido: {e}"))?;

    let objects_dir = root.join("assets/objects");
    fs::create_dir_all(&objects_dir).map_err(err)?;

    let mut seen = HashSet::new();
    let mut missing = Vec::new();
    for obj in asset_index.objects.values() {
        if obj.hash.len() < 2 || !seen.insert(obj.hash.clone()) {
            continue;
        }
        let prefix = &obj.hash[..2];
        let dest = objects_dir.join(prefix).join(&obj.hash);
        if fs::metadata(&dest)
            .map(|m| m.is_file() && m.len() == obj.size)
            .unwrap_or(false)
        {
            continue;
        }
        missing.push((obj.hash.clone(), dest));
    }

    if !missing.is_empty() {
        let total = missing.len() as u64;
        let done = Arc::new(AtomicU64::new(0));
        let last_emit_ms = Arc::new(AtomicU64::new(0));
        let start = Instant::now();
        let sem = Arc::new(Semaphore::new(16));
        emit_progress(app, "assets", 0, total);

        let mut set = JoinSet::new();
        for (hash, dest) in missing {
            let client = client.clone();
            let app = app.clone();
            let done = Arc::clone(&done);
            let last_emit_ms = Arc::clone(&last_emit_ms);
            let sem = Arc::clone(&sem);
            set.spawn(async move {
                let _permit = sem.acquire_owned().await.map_err(err)?;
                let url = format!("{MOJANG_RESOURCES_BASE}{}/{}", &hash[..2], hash);
                download_file_with_retry(&client, &url, &dest, Some(&hash), 4, |_, _| {})
                    .await
                    .map_err(|e| format!("Error descargando asset {hash}: {e}"))?;
                let count = done.fetch_add(1, Ordering::Relaxed) + 1;
                let now_ms = start.elapsed().as_millis() as u64;
                let prev = last_emit_ms.load(Ordering::Relaxed);
                if count == total || now_ms.saturating_sub(prev) >= 80 {
                    last_emit_ms.store(now_ms, Ordering::Relaxed);
                    emit_progress(&app, "assets", count, total);
                }
                Ok::<(), String>(())
            });
        }

        while let Some(res) = set.join_next().await {
            res.map_err(|e| format!("Fallo interno descargando assets: {e}"))??;
        }
    }

    Ok(())
}

fn find_local_pearhub_client(root: &Path) -> Option<PathBuf> {
    let mut candidates = Vec::new();
    candidates.push(root.join("pearhub").join(CLIENT_JAR_NAME));
    candidates.push(root.join(CLIENT_JAR_NAME));

    if let Ok(exe) = std::env::current_exe() {
        if let Some(exe_dir) = exe.parent() {
            candidates.push(exe_dir.join(CLIENT_JAR_NAME));
            candidates.push(exe_dir.join("resources").join(CLIENT_JAR_NAME));
            for ancestor in exe_dir.ancestors().take(6) {
                candidates.push(ancestor.join("pearhub-client/build/libs").join(CLIENT_JAR_NAME));
            }
        }
    }

    if let Ok(cwd) = std::env::current_dir() {
        for ancestor in cwd.ancestors().take(4) {
            candidates.push(ancestor.join("pearhub-client/build/libs").join(CLIENT_JAR_NAME));
        }
    }

    candidates.into_iter().find(|p| p.is_file())
}

async fn ensure_pearhub_client(app: &AppHandle, client: &Client, root: &Path) -> Result<()> {
    let mods_dir = root.join("mods");
    fs::create_dir_all(&mods_dir).map_err(err)?;
    let target = mods_dir.join(CLIENT_JAR_NAME);
    if target.is_file() {
        return Ok(());
    }

    emit_progress(app, "pearhub_client", 0, 100);
    if let Some(local_src) = find_local_pearhub_client(root) {
        fs::copy(&local_src, &target).map_err(|e| {
            format!(
                "No se pudo copiar {} hacia {}: {e}",
                local_src.display(),
                target.display()
            )
        })?;
        emit_progress(app, "pearhub_client", 100, 100);
        return Ok(());
    }

    let url = std::env::var("PEARHUB_CLIENT_URL")
        .ok()
        .filter(|v| !v.trim().is_empty())
        .unwrap_or_else(|| PEARHUB_CLIENT_RELEASE_URL.to_owned());

    download_file_with_retry(client, &url, &target, None, 3, |done, total| {
        emit_progress(app, "pearhub_client", done, total.max(done));
    })
    .await
    .map_err(|e| {
        format!(
            "No se encontró {CLIENT_JAR_NAME} local ni pudo descargarse desde {url}: {e}"
        )
    })?;
    emit_progress(app, "pearhub_client", 100, 100);
    Ok(())
}

fn import_minecraft_settings_from(mc_dir: &Path, root: &Path) -> usize {
    if !mc_dir.is_dir() {
        return 0;
    }
    let _ = fs::create_dir_all(root);
    let mut copied = 0;
    for file in ["options.txt", "optionsof.txt", "servers.dat"] {
        let src = mc_dir.join(file);
        let dst = root.join(file);
        if src.is_file() && !dst.exists() {
            if fs::copy(&src, &dst).is_ok() {
                copied += 1;
            }
        }
    }
    copied
}

pub fn import_minecraft_settings(root: &Path) {
    if let Some(data_dir) = dirs::data_dir() {
        let mc_dir = data_dir.join(".minecraft");
        let _ = import_minecraft_settings_from(&mc_dir, root);
    }
}

pub(crate) fn is_valid_optifine_jar(path: &Path) -> bool {
    let Ok(file) = fs::File::open(path) else {
        return false;
    };
    let Ok(mut archive) = ZipArchive::new(file) else {
        return false;
    };
    let found = archive.by_name("optifine/OptiFineTweaker.class").is_ok();
    found
}

fn scan_optifine_in_dir(dir: &Path) -> Option<PathBuf> {
    if !dir.is_dir() {
        return None;
    }
    let exact = dir.join(OPTIFINE_JAR_NAME);
    if exact.is_file() && is_valid_optifine_jar(&exact) {
        return Some(exact);
    }
    if let Ok(entries) = fs::read_dir(dir) {
        for entry in entries.flatten() {
            let p = entry.path();
            if p.is_file() {
                let n = p
                    .file_name()
                    .unwrap_or_default()
                    .to_string_lossy()
                    .to_lowercase();
                if n.contains("optifine")
                    && n.contains("1.7.10")
                    && n.ends_with(".jar")
                    && is_valid_optifine_jar(&p)
                {
                    return Some(p);
                }
            }
        }
    }
    None
}

fn find_local_optifine(root: &Path) -> Option<PathBuf> {
    if let Ok(env_path) = std::env::var("PEARHUB_OPTIFINE_PATH") {
        let trimmed = env_path.trim();
        if !trimmed.is_empty() {
            let p = PathBuf::from(trimmed);
            if p.is_file() && is_valid_optifine_jar(&p) {
                return Some(p);
            }
        }
    }

    let mut exact_candidates = vec![
        root.join("pearhub").join(OPTIFINE_JAR_NAME),
        root.join(OPTIFINE_JAR_NAME),
    ];
    if let Ok(home) = pearhub_home() {
        exact_candidates.push(home.join("mods").join(OPTIFINE_JAR_NAME));
    }
    if let Ok(exe) = std::env::current_exe() {
        if let Some(exe_dir) = exe.parent() {
            exact_candidates.push(exe_dir.join("mods").join(OPTIFINE_JAR_NAME));
            exact_candidates.push(exe_dir.join("resources").join(OPTIFINE_JAR_NAME));
        }
    }
    if let Some(found) = exact_candidates
        .into_iter()
        .find(|p| p.is_file() && is_valid_optifine_jar(p))
    {
        return Some(found);
    }

    let mut scan_dirs = Vec::new();
    if let Some(data_dir) = dirs::data_dir() {
        let mc = data_dir.join(".minecraft");
        scan_dirs.push(mc.join("mods"));
        scan_dirs.push(mc.join("libraries/optifine/OptiFine/1.7.10_HD_U_E7"));
    }
    if let Some(downloads) = dirs::download_dir() {
        scan_dirs.push(downloads);
    } else if let Some(home) = dirs::home_dir() {
        scan_dirs.push(home.join("Downloads"));
    }
    for dir in scan_dirs {
        if let Some(found) = scan_optifine_in_dir(&dir) {
            return Some(found);
        }
    }
    None
}

fn optifine_urls() -> Vec<(String, Option<&'static str>)> {
    let mut urls = Vec::new();
    if let Ok(custom) = std::env::var("PEARHUB_OPTIFINE_URL") {
        let trimmed = custom.trim();
        if !trimmed.is_empty() {
            urls.push((trimmed.to_owned(), None));
        }
    }
    urls.push((OPTIFINE_MIRROR_BMCL.to_owned(), Some(OPTIFINE_E7_SHA1)));
    urls.push((OPTIFINE_RELEASE_URL.to_owned(), Some(OPTIFINE_E7_SHA1)));
    urls
}

async fn ensure_optifine(app: &AppHandle, client: &Client, root: &Path) {
    let mods_dir = root.join("mods");
    let _ = fs::create_dir_all(&mods_dir);
    if scan_optifine_in_dir(&mods_dir).is_some() {
        return;
    }

    let target = mods_dir.join(OPTIFINE_JAR_NAME);
    emit_progress(app, "optifine", 0, 100);

    if let Some(local_src) = find_local_optifine(root) {
        let tmp = mods_dir.join(format!("{OPTIFINE_JAR_NAME}.tmp"));
        if fs::copy(&local_src, &tmp).is_ok() && is_valid_optifine_jar(&tmp) {
            let _ = fs::rename(&tmp, &target);
            emit_progress(app, "optifine", 100, 100);
            return;
        }
        let _ = fs::remove_file(&tmp);
    }

    for (url, sha1) in optifine_urls() {
        let ok = download_file_with_retry(client, &url, &target, sha1, 3, |done, total| {
            emit_progress(app, "optifine", done, total.max(done));
        })
        .await
        .is_ok();
        if ok && is_valid_optifine_jar(&target) {
            emit_progress(app, "optifine", 100, 100);
            return;
        }
        if target.exists() {
            let _ = fs::remove_file(&target);
        }
    }

    // Non-blocking fallback: if offline or mirrors unavailable, launch vanilla 1.7.10 + PearHub.
    emit_progress(app, "optifine", 100, 100);
}

pub async fn ensure_ready(app: &AppHandle, cfg: &LauncherConfig) -> Result<()> {
    let _guard = lock().lock().await;
    let root = cfg.root();
    let _ = fs::create_dir_all(&root);
    import_minecraft_settings(&root);
    let client = build_client()?;

    ensure_java8(app, &client).await?;
    let metadata = ensure_vanilla_client(app, &client, &root).await?;
    let native_jars = ensure_libraries(app, &client, &root, &metadata).await?;
    ensure_natives(app, &root, native_jars).await?;

    let (assets_res, client_res, _) = tokio::join!(
        ensure_assets(app, &client, &root, &metadata),
        ensure_pearhub_client(app, &client, &root),
        ensure_optifine(app, &client, &root)
    );
    assets_res?;
    client_res?;

    Ok(())
}

#[tauri::command]
pub async fn prepare_instance(app: AppHandle) -> Result<InstanceCheckResult> {
    let cfg = load_config()?;
    ensure_ready(&app, &cfg).await?;
    Ok(instance::check(&cfg))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn windows_rules_allow_and_disallow() {
        let allow_win = [RuleEntry {
            action: "allow".into(),
            os: Some(RuleOs {
                name: Some("windows".into()),
                arch: Some("64".into()),
            }),
        }];
        assert!(rules_allow_windows(Some(&allow_win)));

        let disallow_linux = [
            RuleEntry {
                action: "allow".into(),
                os: None,
            },
            RuleEntry {
                action: "disallow".into(),
                os: Some(RuleOs {
                    name: Some("linux".into()),
                    arch: None,
                }),
            },
        ];
        assert!(rules_allow_windows(Some(&disallow_linux)));

        let osx_only = [RuleEntry {
            action: "allow".into(),
            os: Some(RuleOs {
                name: Some("osx".into()),
                arch: None,
            }),
        }];
        assert!(!rules_allow_windows(Some(&osx_only)));
    }

    #[test]
    fn safe_join_blocks_zip_slip() {
        let base = Path::new("C:/pearhub/runtime/java8");
        assert!(safe_join(base, "bin/javaw.exe").is_some());
        assert!(safe_join(base, "../evil.exe").is_none());
        assert!(safe_join(base, "/abs/path.dll").is_none());
        assert!(safe_join(base, "bin/../../escape").is_none());
    }

    #[test]
    fn overrides_replace_legacy_lwjgl_without_duplicates() {
        let meta = VersionMetadata {
            downloads: VersionDownloads {
                client: DownloadArtifact {
                    url: "https://example.com/client.jar".into(),
                    sha1: None,
                    size: None,
                    path: None,
                },
            },
            asset_index: AssetIndexRef {
                id: "1.7.10".into(),
                url: "https://example.com/index.json".into(),
                sha1: None,
            },
            libraries: vec![
                LibraryEntry {
                    name: Some("org.lwjgl.lwjgl:lwjgl:2.9.1".into()),
                    downloads: Some(LibraryDownloads {
                        artifact: Some(DownloadArtifact {
                            url: "https://example.com/old.jar".into(),
                            sha1: None,
                            size: None,
                            path: Some("org/lwjgl/lwjgl/lwjgl/2.9.1/lwjgl-2.9.1.jar".into()),
                        }),
                        classifiers: None,
                    }),
                    rules: None,
                    natives: None,
                },
                LibraryEntry {
                    name: Some("org.lwjgl.lwjgl:lwjgl-platform:2.9.1".into()),
                    downloads: Some(LibraryDownloads {
                        artifact: None,
                        classifiers: Some(HashMap::from([(
                            "natives-windows".into(),
                            DownloadArtifact {
                                url: "https://example.com/old-natives.jar".into(),
                                sha1: None,
                                size: None,
                                path: Some(
                                    "org/lwjgl/lwjgl/lwjgl-platform/2.9.1/lwjgl-platform-2.9.1-natives-windows.jar"
                                        .into(),
                                ),
                            },
                        )])),
                    }),
                    rules: None,
                    natives: Some(HashMap::from([("windows".into(), "natives-windows".into())])),
                },
            ],
        };

        let collected = collect_libraries(&meta);
        assert!(!collected.iter().any(|l| l.rel_path.contains("2.9.1")));
        assert_eq!(
            collected
                .iter()
                .filter(|l| l.rel_path.contains("lwjgl-2.9.4-nightly-20150209.jar"))
                .count(),
            1
        );
        assert!(collected.iter().any(|l| l.rel_path.contains("launchwrapper-1.12.jar")));
        assert!(collected.iter().any(|l| l.rel_path.contains("asm-debug-all-5.0.3.jar")));
        assert!(collected.iter().any(|l| l.is_native && l.rel_path.contains("2.9.4-nightly-20150209")));
    }

    #[test]
    fn library_urls_adds_maven_central_fallback() {
        let rel = "net/minecraft/launchwrapper/1.12/launchwrapper-1.12.jar";
        let primary = format!("{MOJANG_LIBRARIES_BASE}{rel}");
        let urls = library_urls(&primary, rel);
        assert_eq!(urls.len(), 2);
        assert_eq!(urls[0], primary);
        assert_eq!(urls[1], format!("{MAVEN_CENTRAL_BASE}{rel}"));
    }

    #[test]
    fn asm_override_uses_maven_central_mirror() {
        let libs = required_override_libraries();
        let asm = libs
            .iter()
            .find(|l| l.rel_path.contains("asm-debug-all-5.0.3.jar"))
            .unwrap();
        assert_eq!(
            asm.urls[0],
            "https://repo1.maven.org/maven2/org/ow2/asm/asm-debug-all/5.0.3/asm-debug-all-5.0.3.jar"
        );
        assert_eq!(
            asm.urls[1],
            "https://libraries.minecraft.net/org/ow2/asm/asm-debug-all/5.0.3/asm-debug-all-5.0.3.jar"
        );
    }

    #[test]
    fn imports_missing_minecraft_settings_without_overwriting() {
        let tmp = tempfile::tempdir().unwrap();
        let mc_dir = tmp.path().join(".minecraft");
        let run_dir = tmp.path().join("run");
        fs::create_dir_all(&mc_dir).unwrap();
        fs::create_dir_all(&run_dir).unwrap();

        fs::write(mc_dir.join("options.txt"), b"fov:1.0").unwrap();
        fs::write(mc_dir.join("optionsof.txt"), b"ofFogType:3").unwrap();
        fs::write(mc_dir.join("servers.dat"), b"servers-data").unwrap();
        fs::write(run_dir.join("options.txt"), b"custom-existing").unwrap();

        let copied = import_minecraft_settings_from(&mc_dir, &run_dir);
        assert_eq!(copied, 2);
        assert_eq!(
            fs::read(run_dir.join("options.txt")).unwrap(),
            b"custom-existing"
        );
        assert_eq!(
            fs::read(run_dir.join("optionsof.txt")).unwrap(),
            b"ofFogType:3"
        );
        assert_eq!(
            fs::read(run_dir.join("servers.dat")).unwrap(),
            b"servers-data"
        );
    }

    #[test]
    fn import_settings_ignores_missing_dot_minecraft() {
        let tmp = tempfile::tempdir().unwrap();
        let missing = tmp.path().join("nonexistent-mc");
        let run_dir = tmp.path().join("run");
        assert_eq!(import_minecraft_settings_from(&missing, &run_dir), 0);
    }

    fn write_test_zip(path: &Path, entry_name: &str) {
        use std::io::Write;
        let file = fs::File::create(path).unwrap();
        let mut zip = zip::ZipWriter::new(file);
        zip.start_file(entry_name, zip::write::SimpleFileOptions::default())
            .unwrap();
        zip.write_all(b"\xCA\xFE\xBA\xBE").unwrap();
        zip.finish().unwrap();
    }

    #[test]
    fn is_valid_optifine_jar_checks_tweaker_entry() {
        let tmp = tempfile::tempdir().unwrap();
        let valid = tmp.path().join("OptiFine_1.7.10_HD_U_E7.jar");
        let wrong_zip = tmp.path().join("other.jar");
        let plain = tmp.path().join("html.jar");

        write_test_zip(&valid, "optifine/OptiFineTweaker.class");
        write_test_zip(&wrong_zip, "META-INF/MANIFEST.MF");
        fs::write(&plain, b"<html>not a jar</html>").unwrap();

        assert!(is_valid_optifine_jar(&valid));
        assert!(!is_valid_optifine_jar(&wrong_zip));
        assert!(!is_valid_optifine_jar(&plain));
    }

    #[test]
    fn optifine_urls_includes_bmcl_mirror_and_sha1() {
        let urls = optifine_urls();
        assert!(urls
            .iter()
            .any(|(u, sha)| u == OPTIFINE_MIRROR_BMCL && *sha == Some(OPTIFINE_E7_SHA1)));
        assert!(urls
            .iter()
            .any(|(u, sha)| u == OPTIFINE_RELEASE_URL && *sha == Some(OPTIFINE_E7_SHA1)));
    }

    #[test]
    fn find_local_optifine_in_dir_detects_valid_jar() {
        let tmp = tempfile::tempdir().unwrap();
        let bad = tmp.path().join("OptiFine_1.7.10_HD_U_E7.jar");
        fs::write(&bad, b"corrupt").unwrap();
        assert!(scan_optifine_in_dir(tmp.path()).is_none());

        let alt = tmp.path().join("my-optifine-1.7.10-e7.jar");
        write_test_zip(&alt, "optifine/OptiFineTweaker.class");
        assert_eq!(scan_optifine_in_dir(tmp.path()), Some(alt));
    }
}
