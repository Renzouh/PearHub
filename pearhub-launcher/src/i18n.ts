import type { Language } from "./types";

export interface Translations {
  play: string;
  launching: string;
  versionSubtext: string;
  statusReady: string;
  statusReadyNoOptifine: string;
  statusAutoInstall: string;
  statusChecking: string;
  statusMissing: string;
  statusLaunched: string;
  statusError: string;
  preparing: string;
  stageJava8: string;
  stageClientJar: string;
  stageLibraries: string;
  stageNatives: string;
  stageAssets: string;
  stagePearhubClient: string;
  stageOptifine: string;
  stageLaunching: string;
  recheck: string;
  noAccount: string;
  accountMenuTitle: string;
  accountOfflineBadge: string;
  accountMicrosoftBadge: string;
  addOfflinePlaceholder: string;
  addOfflineBtn: string;
  addMicrosoftBtn: string;
  removeAccountTitle: string;
  microsoftAuthTitle: string;
  msNotConfiguredTitle: string;
  msNotConfiguredSteps: string;
  copyEnvVarBtn: string;
  openConfigFileBtn: string;
  recheckConfigBtn: string;
  msErrorPrefix: string;
  copyCode: string;
  copied: string;
  openVerificationUrl: string;
  cancelAuth: string;
  refreshTokenTitle: string;
  optifineActive: string;
  optifineOptional: string;
  optifineBackupLabel: string;
  importOptifineManual: string;
  importOptifineBtn: string;
  openModsBtn: string;
  openModsFolder: string;
  settingsTitle: string;
  ramLabel: string;
  ramSystemMax: string;
  launchActionLabel: string;
  actionMinimize: string;
  actionHide: string;
  actionClose: string;
  languageLabel: string;
  themeLabel: string;
  themeDark: string;
  themeLight: string;
  foldersLabel: string;
  openFonts: string;
  openProfiles: string;
  close: string;
  minimizeWindow: string;
  closeWindow: string;
  openSettings: string;
  saved: string;
  selectAccountFirst: string;
  emptyUsernameError: string;
}

const ES: Translations = {
  play: "JUGAR",
  launching: "INICIANDO...",
  versionSubtext: "1.7.10 Native + OptiFine",
  statusReady: "Listo · 1.7.10 Vanilla + PearHub Native + OptiFine",
  statusReadyNoOptifine: "Listo · 1.7.10 Vanilla + PearHub Native",
  statusAutoInstall: "Descarga automática al pulsar JUGAR",
  statusChecking: "Verificando instancia 1.7.10 Native...",
  statusMissing: "Faltan archivos nativos",
  statusLaunched: "Minecraft 1.7.10 Native iniciado",
  statusError: "Error al iniciar",
  preparing: "PREPARANDO...",
  stageJava8: "Descargando Java 8...",
  stageClientJar: "Descargando Minecraft 1.7.10...",
  stageLibraries: "Descargando librerías...",
  stageNatives: "Extrayendo natives...",
  stageAssets: "Descargando assets...",
  stagePearhubClient: "Instalando PearHub Client...",
  stageOptifine: "Descargando OptiFine 1.7.10...",
  stageLaunching: "Iniciando PearHub...",
  recheck: "Reverificar",
  noAccount: "Sin cuenta",
  accountMenuTitle: "Cuentas",
  accountOfflineBadge: "Offline",
  accountMicrosoftBadge: "Microsoft",
  addOfflinePlaceholder: "Nickname (No Premium)",
  addOfflineBtn: "Agregar",
  addMicrosoftBtn: "Iniciar con Microsoft (Premium)",
  removeAccountTitle: "Eliminar cuenta",
  microsoftAuthTitle: "Autenticacion Microsoft",
  msNotConfiguredTitle: "Client ID de Microsoft no configurado",
  msNotConfiguredSteps: "Para activar cuentas Premium, registra una app publica en Azure AD y define la variable PEARHUB_MS_CLIENT_ID o pega el Client ID en el archivo local:",
  copyEnvVarBtn: "Copiar PEARHUB_MS_CLIENT_ID",
  openConfigFileBtn: "Abrir archivo config",
  recheckConfigBtn: "Reverificar",
  msErrorPrefix: "Error Microsoft",
  copyCode: "Copiar codigo",
  copied: "Copiado",
  openVerificationUrl: "Abrir enlace",
  cancelAuth: "Cancelar",
  refreshTokenTitle: "Refrescar token",
  optifineActive: "OptiFine 1.7.10: Activo",
  optifineOptional: "OptiFine 1.7.10: Auto al pulsar JUGAR",
  optifineBackupLabel: "OptiFine (respaldo manual)",
  importOptifineManual: "Importar OptiFine (.jar)",
  importOptifineBtn: "Importar .jar",
  openModsBtn: "Abrir mods/",
  openModsFolder: "Abrir run/mods/",
  settingsTitle: "Configuracion",
  ramLabel: "RAM asignada",
  ramSystemMax: "Sistema",
  launchActionLabel: "Al iniciar el juego",
  actionMinimize: "Minimizar",
  actionHide: "Ocultar",
  actionClose: "Cerrar",
  languageLabel: "Idioma",
  themeLabel: "Apariencia",
  themeDark: "Modo Noche",
  themeLight: "Modo Dia",
  foldersLabel: "Carpetas rapidas",
  openFonts: "Abrir pearhub/fonts/",
  openProfiles: "Abrir pearhub/profiles/",
  close: "Cerrar",
  minimizeWindow: "Minimizar",
  closeWindow: "Cerrar ventana",
  openSettings: "Configuracion",
  saved: "Guardado",
  selectAccountFirst: "Selecciona o agrega una cuenta primero",
  emptyUsernameError: "Escribe un nickname valido (3-16 caracteres)"
};

const EN: Translations = {
  play: "PLAY",
  launching: "LAUNCHING...",
  versionSubtext: "1.7.10 Native + OptiFine",
  statusReady: "Ready · 1.7.10 Vanilla + PearHub Native + OptiFine",
  statusReadyNoOptifine: "Ready · 1.7.10 Vanilla + PearHub Native",
  statusAutoInstall: "Auto-downloads when you press PLAY",
  statusChecking: "Checking 1.7.10 Native instance...",
  statusMissing: "Missing native files",
  statusLaunched: "Minecraft 1.7.10 Native launched",
  statusError: "Launch failed",
  preparing: "PREPARING...",
  stageJava8: "Downloading Java 8...",
  stageClientJar: "Downloading Minecraft 1.7.10...",
  stageLibraries: "Downloading libraries...",
  stageNatives: "Extracting natives...",
  stageAssets: "Downloading assets...",
  stagePearhubClient: "Installing PearHub Client...",
  stageOptifine: "Downloading OptiFine 1.7.10...",
  stageLaunching: "Starting PearHub...",
  recheck: "Recheck",
  noAccount: "No account",
  accountMenuTitle: "Accounts",
  accountOfflineBadge: "Offline",
  accountMicrosoftBadge: "Microsoft",
  addOfflinePlaceholder: "Nickname (Offline)",
  addOfflineBtn: "Add",
  addMicrosoftBtn: "Sign in with Microsoft (Premium)",
  removeAccountTitle: "Remove account",
  microsoftAuthTitle: "Microsoft Authentication",
  msNotConfiguredTitle: "Microsoft Client ID not configured",
  msNotConfiguredSteps: "To enable Premium accounts, register a public app in Azure AD and set PEARHUB_MS_CLIENT_ID or paste the Client ID into the local file:",
  copyEnvVarBtn: "Copy PEARHUB_MS_CLIENT_ID",
  openConfigFileBtn: "Open config file",
  recheckConfigBtn: "Recheck",
  msErrorPrefix: "Microsoft Error",
  copyCode: "Copy code",
  copied: "Copied",
  openVerificationUrl: "Open link",
  cancelAuth: "Cancel",
  refreshTokenTitle: "Refresh token",
  optifineActive: "OptiFine 1.7.10: Active",
  optifineOptional: "OptiFine 1.7.10: Auto on PLAY",
  optifineBackupLabel: "OptiFine (manual backup)",
  importOptifineManual: "Import OptiFine (.jar)",
  importOptifineBtn: "Import .jar",
  openModsBtn: "Open mods/",
  openModsFolder: "Open run/mods/",
  settingsTitle: "Settings",
  ramLabel: "Allocated RAM",
  ramSystemMax: "System",
  launchActionLabel: "On game launch",
  actionMinimize: "Minimize",
  actionHide: "Hide",
  actionClose: "Close",
  languageLabel: "Language",
  themeLabel: "Appearance",
  themeDark: "Dark Mode",
  themeLight: "Light Mode",
  foldersLabel: "Quick folders",
  openFonts: "Open pearhub/fonts/",
  openProfiles: "Open pearhub/profiles/",
  close: "Close",
  minimizeWindow: "Minimize",
  closeWindow: "Close window",
  openSettings: "Settings",
  saved: "Saved",
  selectAccountFirst: "Select or add an account first",
  emptyUsernameError: "Enter a valid nickname (3-16 characters)"
};

export function getTranslations(lang: Language): Translations {
  return lang === "en" ? EN : ES;
}
