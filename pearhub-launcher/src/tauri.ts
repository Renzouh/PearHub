import { invoke } from "@tauri-apps/api/core";
import { listen } from "@tauri-apps/api/event";
import { getCurrentWindow } from "@tauri-apps/api/window";
import type {
  AccountsState,
  BootstrapProgress,
  FolderKind,
  InstanceCheckResult,
  LauncherConfig,
  LaunchResult,
  MicrosoftAuthConfig,
  MicrosoftAuthInfo,
  MicrosoftAuthStatusEvent
} from "./types";

const previewProgressListeners = new Set<(progress: BootstrapProgress) => void>();

function emitPreviewProgress(progress: BootstrapProgress): void {
  previewProgressListeners.forEach((listener) => listener(progress));
}

function isTauriRuntime(): boolean {
  return typeof window !== "undefined" && "__TAURI_INTERNALS__" in window;
}

// In-memory preview state used ONLY when previewing outside Tauri WebView2 (e.g. browser dev)
let previewConfig: LauncherConfig = {
  ramMb: 2048,
  maxSystemRamMb: 16384,
  launchAction: "minimize",
  language: "es",
  theme: "dark",
  javaPath: "",
  gameDir: "run"
};

let previewAccounts: AccountsState = {
  selectedAccountId: "offline-preview",
  accounts: [
    {
      id: "offline-preview",
      username: "PearPlayer",
      uuid: "00000000-0000-3000-8000-000000000001",
      accountType: "offline",
      accessToken: null,
      refreshToken: null,
      expiresAt: null
    }
  ]
};

export async function loadConfig(): Promise<LauncherConfig> {
  if (!isTauriRuntime()) {
    return { ...previewConfig };
  }
  return invoke<LauncherConfig>("load_config");
}

export async function saveConfig(config: LauncherConfig): Promise<LauncherConfig> {
  if (!isTauriRuntime()) {
    previewConfig = { ...config };
    return { ...previewConfig };
  }
  return invoke<LauncherConfig>("save_config", { config });
}

export async function listAccounts(): Promise<AccountsState> {
  if (!isTauriRuntime()) {
    return {
      selectedAccountId: previewAccounts.selectedAccountId,
      accounts: previewAccounts.accounts.map((a) => ({ ...a }))
    };
  }
  return invoke<AccountsState>("list_accounts");
}

export async function addOfflineAccount(username: string): Promise<AccountsState> {
  if (!isTauriRuntime()) {
    const id = `offline-${Date.now()}`;
    previewAccounts.accounts.push({
      id,
      username,
      uuid: `00000000-0000-3000-8000-${String(Date.now()).slice(-12)}`,
      accountType: "offline",
      accessToken: null,
      refreshToken: null,
      expiresAt: null
    });
    previewAccounts.selectedAccountId = id;
    return listAccounts();
  }
  return invoke<AccountsState>("add_offline_account", { username });
}

export async function removeAccount(accountId: string): Promise<AccountsState> {
  if (!isTauriRuntime()) {
    previewAccounts.accounts = previewAccounts.accounts.filter((a) => a.id !== accountId);
    if (previewAccounts.selectedAccountId === accountId) {
      previewAccounts.selectedAccountId = previewAccounts.accounts[0]?.id ?? null;
    }
    return listAccounts();
  }
  return invoke<AccountsState>("remove_account", { accountId });
}

export async function selectAccount(accountId: string): Promise<AccountsState> {
  if (!isTauriRuntime()) {
    previewAccounts.selectedAccountId = accountId;
    return listAccounts();
  }
  return invoke<AccountsState>("select_account", { accountId });
}

export async function getMicrosoftAuthConfig(): Promise<MicrosoftAuthConfig> {
  if (!isTauriRuntime()) {
    return {
      configured: true,
      source: "default",
      configFilePath: "%APPDATA%\\.pearhub\\microsoft_client_id.txt",
      envVarName: "PEARHUB_MS_CLIENT_ID"
    };
  }
  return invoke<MicrosoftAuthConfig>("get_microsoft_auth_config");
}

export async function openMicrosoftConfig(): Promise<string> {
  if (!isTauriRuntime()) {
    return "%APPDATA%\\.pearhub\\microsoft_client_id.txt";
  }
  return invoke<string>("open_microsoft_config");
}

export async function startMicrosoftAuth(): Promise<MicrosoftAuthInfo> {
  if (!isTauriRuntime()) {
    return {
      status: "configuration_required",
      verificationUri: null,
      userCode: null,
      expiresIn: null,
      message: "Modo vista previa: configura PEARHUB_MS_CLIENT_ID o microsoft_client_id.txt."
    };
  }
  return invoke<MicrosoftAuthInfo>("start_microsoft_auth");
}

export async function cancelMicrosoftAuth(): Promise<void> {
  if (!isTauriRuntime()) {
    return;
  }
  await invoke<void>("cancel_microsoft_auth");
}

export async function refreshMicrosoftAccount(accountId: string): Promise<AccountsState> {
  if (!isTauriRuntime()) {
    return listAccounts();
  }
  return invoke<AccountsState>("refresh_microsoft_account", { accountId });
}

export async function openExternalUrl(url: string): Promise<void> {
  if (!isTauriRuntime()) {
    window.open(url, "_blank", "noopener,noreferrer");
    return;
  }
  await invoke<void>("open_external_url", { url });
}

export async function onMicrosoftAuthStatus(
  handler: (event: MicrosoftAuthStatusEvent) => void
): Promise<() => void> {
  if (!isTauriRuntime()) {
    return () => {};
  }
  return listen<MicrosoftAuthStatusEvent>("ms-auth-status", (event) => {
    handler(event.payload);
  });
}

export async function importOptifineJar(): Promise<InstanceCheckResult> {
  if (!isTauriRuntime()) {
    return checkInstanceFiles();
  }
  return invoke<InstanceCheckResult>("import_optifine_jar");
}

export async function openFolder(folder: FolderKind): Promise<void> {
  if (!isTauriRuntime()) {
    return;
  }
  await invoke<void>("open_folder", { folder });
}

export async function checkInstanceFiles(): Promise<InstanceCheckResult> {
  if (!isTauriRuntime()) {
    return {
      ready: true,
      java8Path: "C:\\Program Files\\Zulu\\zulu-8\\bin\\javaw.exe",
      java8Found: true,
      vanillaFound: true,
      librariesFound: true,
      launchWrapperFound: true,
      optifineFound: true,
      optifinePath: "pearhub/OptiFine_1.7.10_HD_U_E7.jar",
      clientJarFound: true,
      clientJarPath: "pearhub/pearhub-client-1.0.0.jar",
      instanceDir: "run",
      missingItems: []
    };
  }
  return invoke<InstanceCheckResult>("check_instance_files");
}

export async function onBootstrapProgress(
  handler: (progress: BootstrapProgress) => void
): Promise<() => void> {
  if (!isTauriRuntime()) {
    previewProgressListeners.add(handler);
    return () => {
      previewProgressListeners.delete(handler);
    };
  }
  return listen<BootstrapProgress>("bootstrap-progress", (event) => {
    handler(event.payload);
  });
}

export async function launchGame(): Promise<LaunchResult> {
  if (!isTauriRuntime()) {
    const stages: Array<[string, number]> = [
      ["java8", 45],
      ["java8", 100],
      ["libraries", 80],
      ["assets", 100],
      ["launching", 100]
    ];
    for (const [stage, percent] of stages) {
      emitPreviewProgress({ stage, current: percent, total: 100, percent });
      await new Promise((resolve) => window.setTimeout(resolve, 260));
    }
    return {
      launched: true,
      pid: 1710,
      commandPreview:
        "javaw -Xmx2048M -cp mods/pearhub-client-1.0.0.jar;1.7.10.jar net.minecraft.launchwrapper.Launch --tweakClass com.pearhub.loader.PearHubTweaker",
      actionApplied: previewConfig.launchAction
    };
  }
  return invoke<LaunchResult>("launch_game");
}

export async function minimizeWindow(): Promise<void> {
  if (!isTauriRuntime()) {
    return;
  }
  await getCurrentWindow().minimize();
}

export async function closeWindow(): Promise<void> {
  if (!isTauriRuntime()) {
    return;
  }
  await getCurrentWindow().close();
}
