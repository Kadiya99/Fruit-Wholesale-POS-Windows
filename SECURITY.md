# Security Policy — Fruit Wholesale POS (Windows Desktop)

## Supported Versions

Security fixes and patches are actively provided for the latest release line across both **Windows Desktop (`Fruit-Wholesale-POS-Windows`)** and **Android (`Fruit-Wholesale-POS`)**:

| Version | Supported | Notes |
| --- | :---: | --- |
| `v1.1.4_patch_02` | ✅ Yes | Current release — receives security & bug-fix patches |
| `v1.1.4_patch_01` / `v1.1.4` | ⚠️ Upgrade | Please upgrade to `v1.1.4_patch_02` |
| `< v1.1.4` | ❌ No | End of support; upgrade to the latest release |

---

## Reporting a Vulnerability

If you discover a security vulnerability in **Fruit Wholesale POS** (Windows Desktop `.exe` / `.jar` or Android), please report it responsibly rather than opening a public GitHub issue:

- **GitHub Private Security Advisory (Preferred)**: Use the **Security → Advisories → Report a vulnerability** button on this repository.
- **Direct Contact**: SMS / WhatsApp `+94750750651` with a brief summary and reproduction steps.

### What to Include in Your Report
1. Affected build (**Windows `.exe` Installer**, **Portable `.exe`**, or **`.jar`**) and exact app version (e.g. `v1.1.4_patch_02`).
2. Clear steps to reproduce the issue or proof-of-concept details.
3. Potential impact (e.g. local data exposure, Firebase sync isolation, OAuth redirect handling, updater verification).

### Response Timeline
- **Initial acknowledgement**: Within **48 hours**
- **Status update & triage**: Within **5 business days**
- **Patch release**: Critical issues are prioritized for an immediate patch release (e.g. `v1.1.4_patch_XX`)

---

## Security Architecture & Best Practices

### 1. Offline-First Local Storage
- All POS data is stored locally under `%USERPROFILE%\.fruit_wholesale_pos` and is never uploaded unless you explicitly enable Firebase Cloud Sync or Cross-Device Sync.
- Never commit `firebase_config.json`, `google-services.json`, or `client_secret_*.json` OAuth credentials to public repositories.

### 2. Cloud Isolation & OAuth (Firebase)
- **Private Firebase Backups (`pos_accounts/{uid}`)**: Authenticated via Firebase Email/Password or Google OAuth 2.0 Loopback with PKCE (`http://127.0.0.1:8765/callback`) and isolated per authenticated UID via Firestore Security Rules.
- **Cross-Device Sync (`pos_phone_sync/{phoneKey}`)**: Intended for linking multiple shop devices signed in with the same phone number. Only enable Cross-Device Sync on trusted devices and verify your **Main Device** role in **Settings**.

### 3. Official Releases & Updates
- Always verify updates come from the official GitHub Releases page:
  - Windows: `https://github.com/Kadiya99/Fruit-Wholesale-POS-Windows/releases`
  - Android: `https://github.com/Kadiya99/Fruit-Wholesale-POS/releases`
- Native Windows `.exe` builds are compiled and packaged transparently via GitHub Actions (`windows-latest` + `jpackage`).

### 4. Workstation Protection
- **Full Access** users should enable the built-in **4-Digit PIN App Lock** (`Ctrl+L` shortcut) on shared shop counters.
- Maintain periodic offline JSON backups on an external drive alongside cloud backups.
