<p align="center">
  <img src="pearhub-logo.svg" alt="PearHub logo" width="84" />
</p>

<h1 align="center">PearHub</h1>

<p align="center">
  Ultra-lightweight open-source desktop launcher and performance client for <strong>Minecraft: Java Edition 1.7.10</strong>.
</p>

> **Disclaimer:** Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.

---

## Overview

**PearHub** is a minimalist desktop launcher and optimization client tailored for **Minecraft: Java Edition 1.7.10**, built with **Rust (Tauri v2)**, **TypeScript**, and **Java 8**.

It focuses on reducing FPS drops, frametime stutters, RAM overhead, and network jitter on low-end PCs—with zero bloat (no store, no ads, no news feeds, no cosmetics, no friends list, and no telemetry).

## Goals & Features

- **Low-overhead native launcher:** Compact fixed desktop window (`960x580`) written in Rust/Tauri v2 with Dark/Light mode and low-latency G1GC JVM flags for portable Java 8.
- **Performance & input fixes (100% client-side, fair-play):**
  - `MouseDelayFix` (removes 1-tick raycast lag in `getLook`).
  - `HitDelayFix` (removes false client `leftClickCounter` miss penalties).
  - `RawInput` mouse reading via JInput (bypasses OS acceleration).
  - Netty `TCP_NODELAY` and immediate packet flushing for movement/attack packets.
  - Configurable foliage/particle hiding, chunk update throttling (`LAZY` / `SMOOTH` / `INSTANT`), fog/sky toggles, and entity culling.
  - Automatic chaining for optional **OptiFine 1.7.10 HD U E7** without Forge/FML overhead.
- **Competitive HUD & customization (`Right Shift`):**
  - FPS, CPS (LMB/RMB), Keystrokes (per-key borders & pulse animation), Ping, Coordinates, Armor Status, Potions, Clean Scoreboard, ToggleSprint, Reach Display, Combo Counter, Direction HUD, and Custom Text widgets.
  - Advanced Crosshair Painter (`16x16`, `32x32`, `64x64`, plus parametric styles and presets).
  - Custom `.ttf`/`.otf` fonts plus built-in font presets with clean fallback to Minecraft Vanilla.
  - Responsive Dark/Light theme and JSON profiles.

## Security & Authentication

- PearHub uses the official **Microsoft OAuth 2.0 Device Code flow**:
  1. Requests a temporary device code from `login.microsoftonline.com/consumers/oauth2/v2.0/devicecode` using scope `XboxLive.signin offline_access`.
  2. Copies the code to the clipboard and opens Microsoft's official verification page (`https://www.microsoft.com/link`) in the user's default browser.
  3. Completes the official Xbox Live → XSTS → Minecraft Services (`api.minecraftservices.com`) token exchange after the user signs in directly on Microsoft's website.
- **PearHub never asks for, collects, transmits, or stores user passwords.**
- No third-party authentication servers, no analytics, and no telemetry.
- Local session state (`accounts.json`), configs, and profiles stay strictly on the user's machine under `%APPDATA%\.pearhub\`.
- Note: users can optionally override the Azure AD / Microsoft Entra ID Client ID via `PEARHUB_MS_CLIENT_ID` or `%APPDATA%\.pearhub\microsoft_client_id.txt`.

## Tech Stack

| Component | Technology |
| --- | --- |
| Desktop Launcher Backend | **Rust**, **Tauri v2**, `reqwest`, `tokio` |
| Desktop Launcher Frontend | **TypeScript**, **Vite**, HTML/CSS |
| Minecraft Client | **Java 8**, `net.minecraft.launchwrapper.Launch`, **ASM** hooks (1.7.10) |
| Build Tooling | **Gradle** (Java 8 + SpecialSource), **Cargo**, **npm** |

## Repository Structure

```text
PearHub/
├── pearhub-launcher/       # Tauri v2 desktop launcher (Rust backend + TypeScript UI)
│   ├── src/                # Frontend UI (i18n, theme, accounts, settings, progress)
│   └── src-tauri/          # Rust backend (OAuth Device Code, bootstrapper, JVM launch)
├── pearhub-client/         # Java 8 native 1.7.10 client (tweaker, hooks, HUD, UI, fonts)
└── pearhub-logo.svg        # PearHub minimal logo
```

## Building from Source

### Client (`pearhub-client/`)
Requires JDK 8 (or Gradle toolchain with Java 8).
```powershell
cd pearhub-client
.\gradlew.bat build --no-daemon
```

### Launcher (`pearhub-launcher/`)
Requires Node.js, Rust (`cargo`), and Microsoft Edge WebView2 on Windows.
```powershell
cd pearhub-launcher
npm install
cargo test --manifest-path src-tauri/Cargo.toml
npm run tauri build
```

---

## Resumen en Español

**PearHub** es un launcher y cliente de optimización de código abierto para **Minecraft: Java Edition 1.7.10**, desarrollado con **Rust (Tauri v2)**, **TypeScript** y **Java 8**.

- **Objetivo:** reducir caídas de FPS, consumo de RAM y latencia en PCs de bajos recursos mediante un launcher nativo ultraligero y optimizaciones legales en cliente (input, red TCP y renderizado).
- **Seguridad y autenticación:** usa el flujo oficial **Microsoft OAuth 2.0 Device Code** (`https://www.microsoft.com/link`) → Xbox Live → XSTS → Minecraft Services. **Nunca** solicita, recolecta ni almacena contraseñas de usuarios, y no incluye telemetría ni servidores de autenticación de terceros.
- **Stack tecnológico:** Rust, Tauri v2, TypeScript y Java 8 (`LaunchWrapper` / 1.7.10, compatible opcionalmente con OptiFine HD U E7).
