# T_Agent

![Build status](https://img.shields.io/github/actions/workflow/status/ad2581504-tech/T_Agent/ci.yml?style=for-the-badge&logo=githubactions&logoColor=white&label=CI) ![GitHub stars](https://img.shields.io/github/stars/ad2581504-tech/T_Agent?style=for-the-badge&logo=github) ![GitHub forks](https://img.shields.io/github/forks/ad2581504-tech/T_Agent?style=for-the-badge&logo=github) ![GitHub issues](https://img.shields.io/github/issues/ad2581504-tech/T_Agent?style=for-the-badge&logo=github) ![Last commit](https://img.shields.io/github/last-commit/ad2581504-tech/T_Agent?style=for-the-badge&logo=github) ![License](https://img.shields.io/badge/license-LICENSE-green?style=for-the-badge)

## 📑 Table of Contents

- [Description](#description)
- [Tech Stack](#tech-stack)
- [Quick Start](#quick-start)
- [Environment Variables](#environment-variables)
- [Key Dependencies](#key-dependencies)
- [Available Scripts](#available-scripts)
- [Project Structure](#project-structure)
- [Development Setup](#development-setup)
- [Contributors](#contributors)
- [Contributing](#contributing)
- [License](#license)

## 📝 Description

T_Agent — a mobile app built with Android (Native), Java (Gradle), Kotlin, React, Rust, TypeScript, Vite.

## 🛠️ Tech Stack

![Android (Native)](https://img.shields.io/badge/Android%20(Native)-3DDC84?style=for-the-badge&logo=android&logoColor=white) ![Java (Gradle)](https://img.shields.io/badge/Java%20(Gradle)-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white) ![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white) ![React](https://img.shields.io/badge/React-61DAFB?style=for-the-badge&logo=react&logoColor=white) ![Rust](https://img.shields.io/badge/Rust-000000?style=for-the-badge&logo=rust&logoColor=white) ![TypeScript](https://img.shields.io/badge/TypeScript-3178C6?style=for-the-badge&logo=typescript&logoColor=white) ![Vite](https://img.shields.io/badge/Vite-646CFF?style=for-the-badge&logo=vite&logoColor=white)

## ⚡ Quick Start

```bash

# 1. Clone the repository
git clone https://github.com/ad2581504-tech/T_Agent.git

# 2. Install dependencies
npm install

# 3. Configure environment
cp .env.example .env   # then fill in the values

# 4. Start the dev server
npm run dev
```

## 🔑 Environment Variables

The following environment variables are required (see `.env.example`):

```bash
NIM_API_KEY=
NIM_MODEL=
NIM_BASE_URL=
```

## 📦 Key Dependencies

```
@fluentui/react-components: ^9.75.3
@fluentui/react-icons: ^2.0.347
@tauri-apps/api: ^2.0.0
@yogesharc/thinking-orbs: 0.1.2
react: ^18.3.1
react-dom: ^18.3.1
```

## 🚀 Available Scripts

- **dev** — `npm run dev`
- **build** — `npm run build`
- **preview** — `npm run preview`
- **build** — `cargo build`
- **run** — `cargo run`
- **test** — `cargo test`

## 📁 Project Structure

```
.
├── .env.example
├── CHANGELOG.md
├── CONTRIBUTING.md
├── Cargo.lock
├── Cargo.toml
├── LICENSE
├── MSI_INSTRUCTIONS_WINDOWS.txt
├── T_Agent_Launch.bat
├── T_Agent_Launch.ps1
├── agent-bench
│   ├── Cargo.toml
│   └── src
│       ├── lib.rs
│       └── main.rs
├── agent-core
│   ├── Cargo.toml
│   └── src
│       ├── action_executor.rs
│       ├── apps.rs
│       ├── audit.rs
│       ├── budget.rs
│       ├── error.rs
│       ├── failover.rs
│       ├── fastpath.rs
│       ├── grounder.rs
│       ├── guard_model.rs
│       ├── json_extract.rs
│       ├── lib.rs
│       ├── overlay_renderer.rs
│       ├── permission.rs
│       ├── planner.rs
│       ├── provider.rs
│       ├── redaction.rs
│       ├── risk.rs
│       ├── runtime.rs
│       ├── screen_parser.rs
│       ├── secrets.rs
│       ├── som.rs
│       ├── terminology.rs
│       ├── types.rs
│       └── verifier.rs
├── agent-providers-nim
│   ├── Cargo.toml
│   └── src
│       ├── client.rs
│       ├── diagnose.rs
│       ├── lib.rs
│       ├── pricing.rs
│       └── tts.rs
├── agent-windows
│   ├── Cargo.toml
│   ├── examples
│   │   └── overlay_preview.rs
│   └── src
│       ├── capture
│       │   ├── dxgi.rs
│       │   ├── gdi.rs
│       │   └── mod.rs
│       ├── hotkey.rs
│       ├── input
│       │   ├── executor.rs
│       │   └── mod.rs
│       ├── lib.rs
│       ├── mock.rs
│       ├── overlay
│       │   ├── mod.rs
│       │   ├── renderer.rs
│       │   └── window.rs
│       ├── secrets
│       │   ├── keyring_impl.rs
│       │   └── mod.rs
│       └── uia
│           └── mod.rs
├── araştırma_özeti.md
├── assets
│   ├── app-icon.svg
│   └── terminology_tr.json
├── bench
│   └── tr-winbench.json
├── docs
│   └── design-system.md
├── ekran_goruntusu_plani.md
├── frontend
│   ├── index.html
│   ├── package.json
│   ├── public
│   │   ├── cursor.svg
│   │   └── favicon.svg
│   ├── src
│   │   ├── App.tsx
│   │   ├── Orb.tsx
│   │   ├── assets
│   │   │   └── fonts
│   │   │       ├── AtkinsonHyperlegibleNext.woff2
│   │   │       ├── GoogleSansFlex.woff2
│   │   │       ├── OFL-AtkinsonHyperlegibleNext.txt
│   │   │       └── OFL-GoogleSansFlex.txt
│   │   ├── index.css
│   │   ├── main.tsx
│   │   ├── theme.ts
│   │   └── voice.ts
│   ├── tsconfig.json
│   └── vite.config.ts
├── kalite_kontrol_listesi.md
├── kaynak_matrisi.md
├── rapor_taslagi.md
├── release-notes
│   ├── windows-v0.3.0.md
│   ├── windows-v0.3.1.md
│   ├── windows-v0.3.2.md
│   ├── windows-v0.3.3.md
│   ├── windows-v0.3.4.md
│   ├── windows-v0.3.5.md
│   ├── windows-v0.3.6.md
│   ├── windows-v0.4.0.md
│   ├── windows-v0.5.0.md
│   ├── windows-v0.6.0.md
│   ├── windows-v0.7.0.md
│   ├── windows-v0.8.0.md
│   └── windows-v0.9.0.md
├── src-tauri
│   ├── Cargo.toml
│   ├── build.rs
│   ├── capabilities
│   │   └── default.json
│   ├── icons
│   │   ├── icon.ico
│   │   └── icon.png
│   ├── src
│   │   ├── commands.rs
│   │   ├── ipc.rs
│   │   ├── lib.rs
│   │   ├── main.rs
│   │   └── state.rs
│   └── tauri.conf.json
└── tam_rapor.md
```

## 🛠️ Development Setup

### Node.js / JavaScript
1. Install Node.js (v18+ recommended)
2. Install dependencies: `npm install` (or `yarn` / `pnpm install` / `bun install`)
3. Start the dev server: see the **Quick Start** above

### Rust
1. Install Rust via [rustup](https://rustup.rs/)
2. `cargo build && cargo run`

## 👥 Contributors

Thanks to everyone who has contributed to this project:

<p align="left">
<a href="https://github.com/claude" title="claude"><img src="https://avatars.githubusercontent.com/u/81847?v=4&s=64" width="64" height="64" alt="claude" style="border-radius:50%" /></a>
<a href="https://github.com/salihasafkeklikci0-alt" title="salihasafkeklikci0-alt"><img src="https://avatars.githubusercontent.com/u/249350668?v=4&s=64" width="64" height="64" alt="salihasafkeklikci0-alt" style="border-radius:50%" /></a>
<a href="https://github.com/ad2581504-tech" title="ad2581504-tech"><img src="https://avatars.githubusercontent.com/u/359761103?v=4&s=64" width="64" height="64" alt="ad2581504-tech" style="border-radius:50%" /></a>
<a href="https://github.com/kekli" title="kekli"><img src="https://avatars.githubusercontent.com/u/7422482?v=4&s=64" width="64" height="64" alt="kekli" style="border-radius:50%" /></a>
</p>

[See the full list of contributors →](https://github.com/ad2581504-tech/T_Agent/graphs/contributors)

## 👥 Contributing

Contributions are welcome! Here's the standard flow:

1. **Fork** the repository
2. **Clone** your fork: `git clone https://github.com/ad2581504-tech/T_Agent.git`
3. **Branch**: `git checkout -b feature/your-feature`
4. **Commit**: `git commit -m 'feat: add some feature'`
5. **Push**: `git push origin feature/your-feature`
6. **Open** a pull request

Please follow the existing code style and include tests for new behavior where applicable.

## 📜 License

This project is licensed under the **LICENSE** License.

---

<div align="center">

[![Made with ReadmeBuddy](https://img.shields.io/badge/Made%20with-ReadmeBuddy-8B5CFF?style=for-the-badge&logo=markdown&logoColor=white)](https://readmebuddy.com)

</div>
