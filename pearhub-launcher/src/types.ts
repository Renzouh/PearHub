export type LaunchAction = "minimize" | "hide" | "close";
export type Language = "es" | "en";
export type ThemeMode = "dark" | "light";
export type AccountType = "offline" | "microsoft";
export type FolderKind = "fonts" | "profiles" | "crosshairs" | "mods" | "root";

export interface LauncherConfig {
  ramMb: number;
  maxSystemRamMb: number;
  launchAction: LaunchAction;
  language: Language;
  theme: ThemeMode;
  javaPath: string;
  gameDir: string;
}

export interface Account {
  id: string;
  username: string;
  uuid: string;
  accountType: AccountType;
  accessToken?: string | null;
  refreshToken?: string | null;
  expiresAt?: number | null;
}

export interface AccountsState {
  selectedAccountId: string | null;
  accounts: Account[];
}

export interface MicrosoftAuthConfig {
  configured: boolean;
  source: "env" | "file" | "builtin" | "default" | "none";
  configFilePath: string;
  envVarName: string;
}

export interface MicrosoftAuthInfo {
  status: string;
  verificationUri?: string | null;
  userCode?: string | null;
  expiresIn?: number | null;
  message: string;
}

export interface MicrosoftAuthStatusEvent {
  status: string;
  message: string;
  accountsState?: AccountsState | null;
}

export interface InstanceCheckResult {
  ready: boolean;
  java8Path: string | null;
  java8Found: boolean;
  vanillaFound: boolean;
  librariesFound: boolean;
  launchWrapperFound: boolean;
  optifineFound: boolean;
  optifinePath: string;
  clientJarFound: boolean;
  clientJarPath: string;
  instanceDir: string;
  missingItems: string[];
}

export interface LaunchResult {
  launched: boolean;
  pid: number | null;
  commandPreview: string;
  actionApplied: string;
}

export interface BootstrapProgress {
  stage: string;
  current: number;
  total: number;
  percent: number;
}
