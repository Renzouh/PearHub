import "./styles.css";
import pearhubLogoUrl from "./assets/pearhub-logo.svg";
import { getTranslations } from "./i18n";
import {
  addOfflineAccount,
  cancelMicrosoftAuth,
  checkInstanceFiles,
  closeWindow,
  importOptifineJar,
  launchGame,
  listAccounts,
  loadConfig,
  minimizeWindow,
  onBootstrapProgress,
  onMicrosoftAuthStatus,
  openExternalUrl,
  openFolder,
  refreshMicrosoftAccount,
  removeAccount,
  saveConfig,
  selectAccount,
  startMicrosoftAuth
} from "./tauri";
import type {
  Account,
  AccountsState,
  BootstrapProgress,
  InstanceCheckResult,
  Language,
  LaunchAction,
  LauncherConfig,
  MicrosoftAuthInfo,
  MicrosoftAuthStatusEvent,
  ThemeMode
} from "./types";

interface AppState {
  config: LauncherConfig;
  accountsState: AccountsState;
  instanceCheck: InstanceCheckResult | null;
  checkingInstance: boolean;
  launching: boolean;
  bootstrapProgress: BootstrapProgress | null;
  accountMenuOpen: boolean;
  accountError: string;
  msAuthInfo: MicrosoftAuthInfo | null;
  msAuthStatus: MicrosoftAuthStatusEvent | null;
  msAuthLoading: boolean;
  refreshingAccountId: string | null;
  statusOverride: { tone: "ok" | "warn" | "error"; text: string } | null;
  settingsSavedNote: string;
  copiedCode: boolean;
}

const state: AppState = {
  config: {
    ramMb: 2048,
    maxSystemRamMb: 8192,
    launchAction: "minimize",
    language: "es",
    theme: "dark",
    javaPath: "",
    gameDir: ""
  },
  accountsState: {
    selectedAccountId: null,
    accounts: []
  },
  instanceCheck: null,
  checkingInstance: true,
  launching: false,
  bootstrapProgress: null,
  accountMenuOpen: false,
  accountError: "",
  msAuthInfo: null,
  msAuthStatus: null,
  msAuthLoading: false,
  refreshingAccountId: null,
  statusOverride: null,
  settingsSavedNote: "",
  copiedCode: false
};

let saveTimer: number | null = null;

function escapeHtml(raw: string): string {
  return raw
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

function getSelectedAccount(): Account | null {
  const { selectedAccountId, accounts } = state.accountsState;
  if (!accounts.length) {
    return null;
  }
  return accounts.find((a) => a.id === selectedAccountId) ?? accounts[0] ?? null;
}

function formatRam(mb: number): string {
  const gb = (mb / 1024).toFixed(mb % 1024 === 0 ? 0 : 1);
  return `${mb} MB (${gb} GB)`;
}

function applyThemeAndLang(): void {
  const root = document.documentElement;
  root.setAttribute("data-theme", state.config.theme);
  root.setAttribute("lang", state.config.language);
}

function formatStageText(progress: BootstrapProgress | null): string {
  const t = getTranslations(state.config.language);
  if (!progress) {
    return t.versionSubtext;
  }
  const labelMap: Record<string, string> = {
    java8: t.stageJava8,
    client_jar: t.stageClientJar,
    libraries: t.stageLibraries,
    natives: t.stageNatives,
    assets: t.stageAssets,
    pearhub_client: t.stagePearhubClient,
    optifine: t.stageOptifine,
    launching: t.stageLaunching
  };
  const label = labelMap[progress.stage] ?? t.stageLaunching;
  if (progress.stage === "launching" || progress.total === 0) {
    return label;
  }
  return `${label} ${Math.min(100, Math.max(0, Math.round(progress.percent)))}%`;
}

function computeStatus(): { tone: "ok" | "warn" | "error"; text: string; showRecheck: boolean } {
  const t = getTranslations(state.config.language);
  if (state.launching && state.bootstrapProgress) {
    return { tone: "ok", text: formatStageText(state.bootstrapProgress), showRecheck: false };
  }
  if (state.statusOverride) {
    return { tone: state.statusOverride.tone, text: state.statusOverride.text, showRecheck: true };
  }
  if (state.checkingInstance) {
    return { tone: "ok", text: t.statusChecking, showRecheck: false };
  }
  const check = state.instanceCheck;
  if (!check) {
    return { tone: "ok", text: t.statusAutoInstall, showRecheck: false };
  }
  if (check.ready) {
    const readyText = check.optifineFound ? t.statusReady : t.statusReadyNoOptifine;
    return { tone: "ok", text: readyText, showRecheck: false };
  }
  return { tone: "ok", text: t.statusAutoInstall, showRecheck: false };
}

function renderShell(): void {
  const app = document.getElementById("app");
  if (!app) {
    return;
  }

  const t = getTranslations(state.config.language);
  const activeAccount = getSelectedAccount();
  const status = computeStatus();
  const maxRam = Math.max(2048, Math.floor((state.config.maxSystemRamMb || 8192) / 256) * 256);
  const currentRam = Math.min(maxRam, Math.max(1024, state.config.ramMb));

  const accountsHtml = state.accountsState.accounts
    .map((acc) => {
      const isActive = activeAccount?.id === acc.id;
      const badge = acc.accountType === "microsoft" ? t.accountMicrosoftBadge : t.accountOfflineBadge;
      const initial = (acc.username.trim()[0] ?? "P").toUpperCase();
      return `
        <div class="account-row ${isActive ? "active" : ""}">
          <button type="button" class="account-select-btn" data-select-account="${escapeHtml(acc.id)}">
            <span class="avatar-badge">${escapeHtml(initial)}</span>
            <span class="account-meta">
              <span class="account-name">${escapeHtml(acc.username)}</span>
              <span class="account-type-tag">${escapeHtml(badge)}</span>
            </span>
          </button>
          ${
            acc.accountType === "microsoft"
              ? `
                <button
                  type="button"
                  class="icon-refresh-btn"
                  data-refresh-account="${escapeHtml(acc.id)}"
                  title="${escapeHtml(t.refreshTokenTitle)}"
                  aria-label="${escapeHtml(t.refreshTokenTitle)}"
                  ${state.refreshingAccountId === acc.id ? "disabled" : ""}
                >
                  <svg viewBox="0 0 24 24" width="13" height="13" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                    <path d="M21 12a9 9 0 1 1-2.64-6.36"/>
                    <path d="M21 3v6h-6"/>
                  </svg>
                </button>
              `
              : ""
          }
          <button
            type="button"
            class="icon-delete-btn"
            data-remove-account="${escapeHtml(acc.id)}"
            title="${escapeHtml(t.removeAccountTitle)}"
            aria-label="${escapeHtml(t.removeAccountTitle)}"
          >
            <svg viewBox="0 0 24 24" width="14" height="14" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
              <path d="M18 6L6 18M6 6l12 12"/>
            </svg>
          </button>
        </div>
      `;
    })
    .join("");

  const terminalMsStatuses = ["error", "expired", "cancelled", "success", "configuration_required"];
  const msStatusCode = state.msAuthStatus?.status ?? "";
  const isTerminalMsStatus = terminalMsStatuses.includes(msStatusCode);
  const validUserCode = state.msAuthInfo?.userCode?.trim() ?? "";
  const validVerificationUri = state.msAuthInfo?.verificationUri?.trim() ?? "";
  const canShowDeviceCode =
    state.msAuthInfo?.status === "pending" && Boolean(validUserCode) && !isTerminalMsStatus;
  const canOpenMsUrl = canShowDeviceCode && Boolean(validVerificationUri);
  const isMsPolling =
    state.msAuthInfo?.status === "pending" &&
    (!state.msAuthStatus || msStatusCode === "pending" || msStatusCode === "exchanging");
  const isMsError = msStatusCode === "error" || msStatusCode === "expired" || msStatusCode === "configuration_required";

  let msAuthHtml = "";
  if (state.msAuthInfo || state.msAuthStatus) {
    const rawMsg = state.msAuthStatus?.message ?? state.msAuthInfo?.message ?? "";
    const displayMsg =
      msStatusCode === "error" && rawMsg && !rawMsg.toLowerCase().includes("error")
        ? `${t.msErrorPrefix}: ${rawMsg}`
        : rawMsg;
    msAuthHtml = `
      <div class="ms-auth-box${isMsError ? " is-error" : ""}" role="status">
        <strong>${escapeHtml(t.microsoftAuthTitle)}</strong>
        <span>${escapeHtml(displayMsg)}</span>
        ${
          canShowDeviceCode
            ? `<div class="ms-auth-code-row"><span class="ms-auth-code">${escapeHtml(validUserCode)}</span></div>`
            : ""
        }
        <div class="ms-auth-actions">
          ${
            canShowDeviceCode
              ? `<button type="button" class="ms-copy-btn" id="copyMsCodeBtn">${escapeHtml(
                  state.copiedCode ? t.copied : t.copyCode
                )}</button>`
              : ""
          }
          ${
            canOpenMsUrl
              ? `<button type="button" class="ms-copy-btn accent" id="openMsUrlBtn">${escapeHtml(
                  t.openVerificationUrl
                )}</button>`
              : ""
          }
          ${
            isMsPolling
              ? `<button type="button" class="ms-copy-btn danger" id="cancelMsAuthBtn">${escapeHtml(
                  t.cancelAuth
                )}</button>`
              : ""
          }
        </div>
      </div>
    `;
  }

  const activeInitial = activeAccount ? (activeAccount.username.trim()[0] ?? "P").toUpperCase() : "?";
  const activeName = activeAccount ? activeAccount.username : t.noAccount;

  const dialogWasOpen = (document.getElementById("settingsDialog") as HTMLDialogElement | null)?.open ?? false;

  app.innerHTML = `
    <div class="window-shell">
      <aside class="sidebar" aria-label="PearHub">
        <div class="brand-mark" title="PearHub">
          <img src="${pearhubLogoUrl}" alt="PearHub" />
        </div>
        <button
          type="button"
          class="sidebar-btn"
          id="openSettingsBtn"
          title="${escapeHtml(t.openSettings)}"
          aria-label="${escapeHtml(t.openSettings)}"
        >
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round">
            <circle cx="12" cy="12" r="3"/>
            <path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9c.26.6.85 1 1.51 1H21a2 2 0 1 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1Z"/>
          </svg>
        </button>
      </aside>

      <div class="main-area">
        <header class="topbar" data-tauri-drag-region>
          <div class="brand-title" data-tauri-drag-region>
            <strong>PEARHUB</strong>
            <span>CLIENT</span>
          </div>

          <div class="topbar-controls">
            <div class="account-anchor" id="accountAnchor">
              <button
                type="button"
                class="account-pill"
                id="accountToggleBtn"
                aria-haspopup="true"
                aria-expanded="${state.accountMenuOpen ? "true" : "false"}"
              >
                <span class="avatar-badge">${escapeHtml(activeInitial)}</span>
                <span>${escapeHtml(activeName)}</span>
                <svg class="chevron" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round">
                  <path d="m6 9 6 6 6-6"/>
                </svg>
              </button>

              <div class="account-dropdown" id="accountDropdown" ${state.accountMenuOpen ? "" : "hidden"}>
                <div class="dropdown-header">
                  <span>${escapeHtml(t.accountMenuTitle)}</span>
                  <span>${state.accountsState.accounts.length}</span>
                </div>

                ${accountsHtml ? `<div class="account-list">${accountsHtml}</div>` : ""}

                <form class="offline-form" id="offlineAccountForm">
                  <input
                    type="text"
                    id="offlineUsernameInput"
                    class="text-input"
                    maxlength="16"
                    autocomplete="off"
                    placeholder="${escapeHtml(t.addOfflinePlaceholder)}"
                  />
                  <button type="submit" class="btn-small">${escapeHtml(t.addOfflineBtn)}</button>
                </form>

                ${state.accountError ? `<p class="inline-error">${escapeHtml(state.accountError)}</p>` : ""}

                <button type="button" class="btn-microsoft" id="microsoftAuthBtn" ${state.msAuthLoading ? "disabled" : ""}>
                  <svg viewBox="0 0 21 21" width="14" height="14" aria-hidden="true">
                    <rect x="1" y="1" width="9" height="9" fill="#f25022"/>
                    <rect x="11" y="1" width="9" height="9" fill="#7fba00"/>
                    <rect x="1" y="11" width="9" height="9" fill="#00a4ef"/>
                    <rect x="11" y="11" width="9" height="9" fill="#ffb900"/>
                  </svg>
                  <span>${escapeHtml(t.addMicrosoftBtn)}</span>
                </button>

                ${msAuthHtml}
              </div>
            </div>

            <div class="window-controls">
              <button
                type="button"
                class="win-btn"
                id="minimizeBtn"
                title="${escapeHtml(t.minimizeWindow)}"
                aria-label="${escapeHtml(t.minimizeWindow)}"
              >
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
                  <path d="M5 12h14"/>
                </svg>
              </button>
              <button
                type="button"
                class="win-btn close"
                id="closeBtn"
                title="${escapeHtml(t.closeWindow)}"
                aria-label="${escapeHtml(t.closeWindow)}"
              >
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
                  <path d="M18 6 6 18M6 6l12 12"/>
                </svg>
              </button>
            </div>
          </div>
        </header>

        <main class="hero">
          <div class="play-stack">
            <button type="button" class="play-btn" id="playBtn" ${state.launching ? "disabled" : ""}>
              <span class="play-btn-label" id="playBtnLabel">${escapeHtml(
                state.launching
                  ? state.bootstrapProgress && state.bootstrapProgress.stage !== "launching"
                    ? t.preparing
                    : t.launching
                  : t.play
              )}</span>
              <span class="play-btn-sub" id="playBtnSub">${escapeHtml(
                state.launching && state.bootstrapProgress
                  ? formatStageText(state.bootstrapProgress)
                  : t.versionSubtext
              )}</span>
            </button>
          </div>

          ${
            state.launching
              ? `
                <div class="bootstrap-progress-wrap">
                  <progress
                    id="bootstrapProgressBar"
                    class="bootstrap-progress"
                    max="100"
                    ${
                      state.bootstrapProgress && state.bootstrapProgress.total > 0
                        ? `value="${Math.min(100, Math.max(0, Math.round(state.bootstrapProgress.percent)))}"`
                        : ""
                    }
                    aria-label="${escapeHtml(status.text)}"
                  ></progress>
                  <div class="status-pill" role="status" aria-live="polite">
                    <span class="status-dot"></span>
                    <span class="status-text" id="statusText" title="${escapeHtml(status.text)}">${escapeHtml(status.text)}</span>
                  </div>
                </div>
              `
              : `
                <div class="status-pill${status.tone === "error" ? " is-error" : ""}" role="status" aria-live="polite">
                  <span class="status-dot ${status.tone === "warn" ? "warn" : status.tone === "error" ? "error" : ""}"></span>
                  <span class="status-text" id="statusText" title="${escapeHtml(status.text)}">${escapeHtml(status.text)}</span>
                  ${
                    status.showRecheck
                      ? `<button type="button" class="status-action" id="recheckBtn">${escapeHtml(t.recheck)}</button>`
                      : ""
                  }
                </div>
              `
          }
          <div class="optifine-pill" role="status">
            <span class="status-dot ${state.instanceCheck?.optifineFound ? "" : "muted"}"></span>
            <span class="optifine-label">${escapeHtml(
              state.instanceCheck?.optifineFound ? t.optifineActive : t.optifineOptional
            )}</span>
          </div>
        </main>
      </div>
    </div>

    <dialog class="settings-dialog" id="settingsDialog" aria-labelledby="settingsTitle">
      <div class="dialog-header">
        <h2 id="settingsTitle">${escapeHtml(t.settingsTitle)}</h2>
        <button type="button" class="win-btn" id="closeSettingsIconBtn" aria-label="${escapeHtml(t.close)}">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
            <path d="M18 6 6 18M6 6l12 12"/>
          </svg>
        </button>
      </div>

      <div class="dialog-body">
        <div class="setting-group">
          <div class="setting-label-row">
            <label for="ramSlider">${escapeHtml(t.ramLabel)}</label>
            <span class="setting-value" id="ramValueLabel">${escapeHtml(formatRam(currentRam))}</span>
          </div>
          <input
            id="ramSlider"
            class="range-slider"
            type="range"
            min="1024"
            max="${maxRam}"
            step="256"
            value="${currentRam}"
          />
          <div class="ram-meta">
            <span>1 GB</span>
            <span>${escapeHtml(t.ramSystemMax)}: ${escapeHtml(formatRam(maxRam))}</span>
          </div>
        </div>

        <div class="setting-group">
          <div class="setting-label-row">
            <span>${escapeHtml(t.launchActionLabel)}</span>
          </div>
          <div class="segmented" role="group" aria-label="${escapeHtml(t.launchActionLabel)}">
            ${renderSegment("launchAction", "minimize", t.actionMinimize, state.config.launchAction === "minimize")}
            ${renderSegment("launchAction", "hide", t.actionHide, state.config.launchAction === "hide")}
            ${renderSegment("launchAction", "close", t.actionClose, state.config.launchAction === "close")}
          </div>
        </div>

        <div class="setting-group">
          <div class="setting-label-row">
            <span>${escapeHtml(t.languageLabel)}</span>
          </div>
          <div class="segmented" role="group" aria-label="${escapeHtml(t.languageLabel)}">
            ${renderSegment("language", "es", "Espa\u00f1ol", state.config.language === "es")}
            ${renderSegment("language", "en", "English", state.config.language === "en")}
          </div>
        </div>

        <div class="setting-group">
          <div class="setting-label-row">
            <span>${escapeHtml(t.themeLabel)}</span>
          </div>
          <div class="segmented" role="group" aria-label="${escapeHtml(t.themeLabel)}">
            ${renderSegment("theme", "dark", t.themeDark, state.config.theme === "dark")}
            ${renderSegment("theme", "light", t.themeLight, state.config.theme === "light")}
          </div>
        </div>

        <div class="setting-group">
          <div class="setting-label-row">
            <span>${escapeHtml(t.foldersLabel)}</span>
          </div>
          <div class="folder-grid">
            <button type="button" class="folder-btn" data-open-folder="fonts">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                <path d="M22 19a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5l2 3h9a2 2 0 0 1 2 2z"/>
              </svg>
              <span>${escapeHtml(t.openFonts)}</span>
            </button>
            <button type="button" class="folder-btn" data-open-folder="profiles">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                <path d="M22 19a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5l2 3h9a2 2 0 0 1 2 2z"/>
              </svg>
              <span>${escapeHtml(t.openProfiles)}</span>
            </button>
            <button type="button" class="folder-btn" data-open-folder="mods">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                <path d="M22 19a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5l2 3h9a2 2 0 0 1 2 2z"/>
              </svg>
              <span>${escapeHtml(t.openModsFolder)}</span>
            </button>
            <button type="button" class="folder-btn" id="importOptifineBtn" title="${escapeHtml(t.optifineBackupLabel)}">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                <path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/>
                <polyline points="17 8 12 3 7 8"/>
                <line x1="12" y1="3" x2="12" y2="15"/>
              </svg>
              <span>${escapeHtml(t.importOptifineManual)}</span>
            </button>
          </div>
        </div>
      </div>

      <div class="dialog-footer">
        <span class="save-indicator" id="saveIndicator">${escapeHtml(state.settingsSavedNote)}</span>
        <button type="button" class="btn-small" id="closeSettingsBtn">${escapeHtml(t.close)}</button>
      </div>
    </dialog>
  `;

  bindEvents();

  if (dialogWasOpen) {
    const dialog = document.getElementById("settingsDialog") as HTMLDialogElement | null;
    if (dialog && !dialog.open) {
      dialog.showModal();
    }
  }
}

function renderSegment(group: string, value: string, label: string, active: boolean): string {
  return `
    <button
      type="button"
      class="segmented-btn"
      data-setting-group="${escapeHtml(group)}"
      data-setting-value="${escapeHtml(value)}"
      aria-pressed="${active ? "true" : "false"}"
    >
      ${escapeHtml(label)}
    </button>
  `;
}

function bindEvents(): void {
  document.getElementById("minimizeBtn")?.addEventListener("click", () => {
    void minimizeWindow();
  });

  document.getElementById("closeBtn")?.addEventListener("click", () => {
    void closeWindow();
  });

  document.getElementById("openSettingsBtn")?.addEventListener("click", () => {
    state.accountMenuOpen = false;
    state.settingsSavedNote = "";
    const dialog = document.getElementById("settingsDialog") as HTMLDialogElement | null;
    if (dialog && !dialog.open) {
      dialog.showModal();
    }
  });

  const dialog = document.getElementById("settingsDialog") as HTMLDialogElement | null;
  const closeDialog = (): void => {
    if (dialog?.open) {
      dialog.close();
    }
  };
  document.getElementById("closeSettingsBtn")?.addEventListener("click", closeDialog);
  document.getElementById("closeSettingsIconBtn")?.addEventListener("click", closeDialog);
  dialog?.addEventListener("click", (ev) => {
    // Light-dismiss on backdrop click
    if (ev.target === dialog) {
      dialog.close();
    }
  });

  // Account dropdown toggle
  document.getElementById("accountToggleBtn")?.addEventListener("click", (ev) => {
    ev.stopPropagation();
    state.accountMenuOpen = !state.accountMenuOpen;
    state.accountError = "";
    renderShell();
  });

  // Select account
  document.querySelectorAll<HTMLButtonElement>("[data-select-account]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      const id = btn.dataset.selectAccount;
      if (!id) return;
      try {
        state.accountsState = await selectAccount(id);
        state.accountError = "";
        state.accountMenuOpen = false;
        renderShell();
      } catch (err) {
        state.accountError = String(err);
        renderShell();
      }
    });
  });

  // Refresh Microsoft account token
  document.querySelectorAll<HTMLButtonElement>("[data-refresh-account]").forEach((btn) => {
    btn.addEventListener("click", async (ev) => {
      ev.stopPropagation();
      const id = btn.dataset.refreshAccount;
      if (!id) return;
      state.refreshingAccountId = id;
      state.accountError = "";
      renderShell();
      try {
        state.accountsState = await refreshMicrosoftAccount(id);
      } catch (err) {
        state.accountError = String(err);
      } finally {
        state.refreshingAccountId = null;
        renderShell();
      }
    });
  });

  // Remove account
  document.querySelectorAll<HTMLButtonElement>("[data-remove-account]").forEach((btn) => {
    btn.addEventListener("click", async (ev) => {
      ev.stopPropagation();
      const id = btn.dataset.removeAccount;
      if (!id) return;
      try {
        state.accountsState = await removeAccount(id);
        state.accountError = "";
        renderShell();
      } catch (err) {
        state.accountError = String(err);
        renderShell();
      }
    });
  });

  // Add offline account
  document.getElementById("offlineAccountForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const input = document.getElementById("offlineUsernameInput") as HTMLInputElement | null;
    const username = input?.value.trim() ?? "";
    const t = getTranslations(state.config.language);
    if (username.length < 3 || username.length > 16 || !/^[a-zA-Z0-9_]+$/.test(username)) {
      state.accountError = t.emptyUsernameError;
      renderShell();
      return;
    }
    try {
      state.accountsState = await addOfflineAccount(username);
      state.accountError = "";
      renderShell();
    } catch (err) {
      state.accountError = String(err);
      renderShell();
    }
  });

  // Start Microsoft auth (copies user_code automatically and opens verification_uri)
  document.getElementById("microsoftAuthBtn")?.addEventListener("click", async () => {
    state.msAuthLoading = true;
    state.msAuthInfo = null;
    state.msAuthStatus = null;
    state.copiedCode = false;
    state.accountError = "";
    renderShell();
    try {
      const info = await startMicrosoftAuth();
      state.msAuthInfo = info;
      const code = info.userCode?.trim() ?? "";
      const uri = info.verificationUri?.trim() ?? "";
      if (info.status === "pending" && code && uri) {
        try {
          await navigator.clipboard.writeText(code);
          state.copiedCode = true;
        } catch {
          // Backend clip.exe copy already attempted
          state.copiedCode = info.message.toLowerCase().includes("portapapeles");
        }
        state.msAuthLoading = false;
        renderShell();
        try {
          await openExternalUrl(uri);
        } catch (err) {
          state.accountError = String(err);
          renderShell();
        }
        return;
      }
      if (info.status === "configuration_required") {
        state.msAuthStatus = { status: "configuration_required", message: info.message };
      }
    } catch (err) {
      state.msAuthInfo = null;
      state.msAuthStatus = { status: "error", message: String(err) };
    } finally {
      state.msAuthLoading = false;
      renderShell();
    }
  });

  document.getElementById("copyMsCodeBtn")?.addEventListener("click", async () => {
    const code = state.msAuthInfo?.userCode?.trim();
    if (!code) return;
    try {
      await navigator.clipboard.writeText(code);
      state.copiedCode = true;
      renderShell();
    } catch {
      // Clipboard unavailable in restricted context
    }
  });

  document.getElementById("openMsUrlBtn")?.addEventListener("click", async () => {
    const uri = state.msAuthInfo?.verificationUri?.trim();
    const code = state.msAuthInfo?.userCode?.trim();
    if (state.msAuthInfo?.status !== "pending" || !uri || !code) {
      return;
    }
    try {
      await navigator.clipboard.writeText(code);
      state.copiedCode = true;
    } catch {
      // Ignore clipboard failure
    }
    try {
      await openExternalUrl(uri);
    } catch (err) {
      state.accountError = String(err);
    }
    renderShell();
  });

  document.getElementById("cancelMsAuthBtn")?.addEventListener("click", async () => {
    try {
      await cancelMicrosoftAuth();
    } catch (err) {
      state.accountError = String(err);
    }
    state.msAuthInfo = null;
    state.msAuthStatus = { status: "cancelled", message: "Inicio de sesión cancelado." };
    renderShell();
  });

  // OptiFine manual backup import inside settings modal
  document.getElementById("importOptifineBtn")?.addEventListener("click", async () => {
    const t = getTranslations(state.config.language);
    try {
      state.instanceCheck = await importOptifineJar();
      state.statusOverride = null;
      state.settingsSavedNote = state.instanceCheck.optifineFound ? t.optifineActive : t.saved;
      renderShell();
    } catch (err) {
      state.settingsSavedNote = String(err);
      state.statusOverride = { tone: "error", text: String(err) };
      renderShell();
    }
  });

  // Launch game
  document.getElementById("playBtn")?.addEventListener("click", () => {
    void handleLaunch();
  });

  // Recheck instance files
  document.getElementById("recheckBtn")?.addEventListener("click", () => {
    state.statusOverride = null;
    void refreshInstanceCheck();
  });

  // RAM slider
  const ramSlider = document.getElementById("ramSlider") as HTMLInputElement | null;
  ramSlider?.addEventListener("input", () => {
    const val = Number(ramSlider.value);
    state.config.ramMb = val;
    const label = document.getElementById("ramValueLabel");
    if (label) {
      label.textContent = formatRam(val);
    }
    schedulePersistConfig();
  });

  // Segmented settings (launchAction, language, theme)
  document.querySelectorAll<HTMLButtonElement>("[data-setting-group]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const group = btn.dataset.settingGroup;
      const value = btn.dataset.settingValue;
      if (!group || !value) return;

      if (group === "launchAction") {
        state.config.launchAction = value as LaunchAction;
      } else if (group === "language") {
        state.config.language = value as Language;
      } else if (group === "theme") {
        state.config.theme = value as ThemeMode;
      }
      applyThemeAndLang();
      void persistConfigNow();
      renderShell();
    });
  });

  // Folder shortcut buttons
  document.querySelectorAll<HTMLButtonElement>("[data-open-folder]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const folder = btn.dataset.openFolder as "fonts" | "profiles" | "mods" | undefined;
      if (folder) {
        void openFolder(folder);
      }
    });
  });
}

function schedulePersistConfig(): void {
  if (saveTimer !== null) {
    window.clearTimeout(saveTimer);
  }
  saveTimer = window.setTimeout(() => {
    saveTimer = null;
    void persistConfigNow();
  }, 180);
}

async function persistConfigNow(): Promise<void> {
  try {
    state.config = await saveConfig(state.config);
    applyThemeAndLang();
    state.settingsSavedNote = getTranslations(state.config.language).saved;
    const indicator = document.getElementById("saveIndicator");
    if (indicator) {
      indicator.textContent = state.settingsSavedNote;
    }
  } catch (err) {
    state.settingsSavedNote = String(err);
  }
}

async function refreshInstanceCheck(): Promise<void> {
  state.checkingInstance = true;
  renderShell();
  try {
    state.instanceCheck = await checkInstanceFiles();
  } catch (err) {
    state.statusOverride = { tone: "error", text: String(err) };
  } finally {
    state.checkingInstance = false;
    renderShell();
  }
}

function updateProgressUI(): void {
  const progress = state.bootstrapProgress;
  if (!state.launching || !progress) {
    return;
  }
  const t = getTranslations(state.config.language);
  const labelText = formatStageText(progress);

  const btnLabel = document.getElementById("playBtnLabel");
  if (btnLabel) {
    btnLabel.textContent = progress.stage === "launching" ? t.launching : t.preparing;
  }
  const btnSub = document.getElementById("playBtnSub");
  if (btnSub) {
    btnSub.textContent = labelText;
  }
  const statusText = document.getElementById("statusText");
  if (statusText) {
    statusText.textContent = labelText;
    statusText.title = labelText;
  }
  const bar = document.getElementById("bootstrapProgressBar") as HTMLProgressElement | null;
  if (bar) {
    bar.setAttribute("aria-label", labelText);
    if (progress.total > 0) {
      bar.value = Math.min(100, Math.max(0, Math.round(progress.percent)));
    } else {
      bar.removeAttribute("value");
    }
  }
}

async function handleLaunch(): Promise<void> {
  const t = getTranslations(state.config.language);
  const activeAccount = getSelectedAccount();
  if (!activeAccount) {
    state.accountMenuOpen = true;
    state.accountError = t.selectAccountFirst;
    renderShell();
    return;
  }

  state.launching = true;
  state.bootstrapProgress = { stage: "launching", current: 0, total: 0, percent: 0 };
  state.statusOverride = null;
  renderShell();

  try {
    const result = await launchGame();
    if (result.launched) {
      const pidText = result.pid ? ` (PID ${result.pid})` : "";
      state.statusOverride = { tone: "ok", text: `${t.statusLaunched}${pidText}` };
      try {
        state.instanceCheck = await checkInstanceFiles();
      } catch {
        // Keep launched status even if follow-up check fails
      }
    } else {
      state.statusOverride = { tone: "warn", text: t.statusError };
    }
  } catch (err) {
    state.statusOverride = { tone: "error", text: `${t.statusError}: ${String(err)}` };
  } finally {
    state.launching = false;
    state.bootstrapProgress = null;
    renderShell();
  }
}

// Global Escape & outside-click dismissal for the account dropdown
document.addEventListener("click", (ev) => {
  if (!state.accountMenuOpen) return;
  const anchor = document.getElementById("accountAnchor");
  if (anchor && !anchor.contains(ev.target as Node)) {
    state.accountMenuOpen = false;
    renderShell();
  }
});

document.addEventListener("keydown", (ev) => {
  if (ev.key === "Escape" && state.accountMenuOpen) {
    state.accountMenuOpen = false;
    renderShell();
  }
});

async function bootstrap(): Promise<void> {
  await onBootstrapProgress((progress) => {
    state.bootstrapProgress = progress;
    if (state.launching) {
      updateProgressUI();
    }
  });
  await onMicrosoftAuthStatus((event) => {
    state.msAuthStatus = event;
    if (event.accountsState) {
      state.accountsState = event.accountsState;
    }
    renderShell();
  });
  try {
    const [cfg, accounts] = await Promise.all([loadConfig(), listAccounts()]);
    state.config = cfg;
    state.accountsState = accounts;
    applyThemeAndLang();
  } catch (err) {
    state.statusOverride = { tone: "error", text: String(err) };
  }
  renderShell();
  await refreshInstanceCheck();
}

void bootstrap();
