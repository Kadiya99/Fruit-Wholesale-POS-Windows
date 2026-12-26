# Security Policy — Fruit Wholesale POS (Windows Desktop)

## Supported Versions

Security fixes and patches are actively provided for the latest release line across **Windows Desktop (`Fruit-Wholesale-POS-Windows`)**, **Android (`Fruit-Wholesale-POS`)**, and **POS License Admin (`POS-license-`)**:

| Version | Supported | Notes |
| --- | :---: | --- |
| `v1.2.5` | ✅ Yes | Current release — ECDSA P-256 licensing, offline backup Phone/UID verification, multi-target Exit Backup (Drive/Local/Firebase), in-place Windows `.exe` upgrades |
| `v1.2.0` – `v1.2.4` | ⚠️ Upgrade | Please upgrade to `v1.2.5` for multi-destination Exit Backup, Non-Stock Bills cloud sync & fixed Windows in-place `.exe` upgrades |
| `< v1.2.0` | ❌ No | End of support; legacy symmetric licensing & older cloud rules — upgrade immediately |

---

## Reporting a Vulnerability

If you discover a security vulnerability in **Fruit Wholesale POS** (Windows Desktop `.exe` / `.jar` or Android), please report it responsibly rather than opening a public GitHub issue:

- **GitHub Private Security Advisory (Preferred)**: Use the **Security → Advisories → Report a vulnerability** button on this repository.
- **Direct Contact**: SMS / WhatsApp `+94750750651` with a brief summary and reproduction steps.

### What to Include in Your Report
1. Affected build (**Windows `.exe` Installer**, **Portable `.exe`**, or **`.jar`**) and exact app version (e.g. `v1.2.5`).
2. Clear steps to reproduce the issue or proof-of-concept details.
3. Potential impact (e.g. local data exposure, Firebase sync isolation, backup ownership bypass, OAuth redirect handling, updater verification).

### Response Timeline
- **Initial acknowledgement**: Within **48 hours**
- **Status update & triage**: Within **5 business days**
- **Patch release**: Critical issues are prioritized for an immediate patch release

---

## Security Architecture & Controls (`v1.2.5`)

### 1. Asymmetric ECDSA P-256 Offline Licensing (`FW3`)
- License keys are signed with **ECDSA P-256 (`NIST P-256` / `SHA-256`)** and bound to the workstation's unique Device ID and expiration date.
- The Windows client bundles **only the public key** for offline verification via Java 17 `java.security.Signature` (`SHA256withECDSA`), maintaining 100% parity with Android.
- Startup cloud sync enforces admin revocations and alerts users with a desktop notification & reminder dialog when a Full Access license is expiring within **3 days**.

### 2. Offline Backup Ownership Verification & Safe Exit (`v1.2.2` – `v1.2.3`)
- Offline JSON backups embed normalized **Phone Number** (`backup_owner_phone_normalized`) and **Firebase Auth UID** (`backup_owner_uid`) metadata (100% compatible with Android POS `v1.2.5`).
- Restoring an offline JSON backup checks **both Phone Number and Firebase UID** and proceeds **only if at least one matches** the active shop account.
- **Exit Confirmation with Multi-Target Backup Window (`v1.2.3` – `v1.2.5`)**: Closing the desktop window prompts confirmation with **Backup & Exit**, opening a dedicated window offering **Backup to Drive**, **Backup to Local**, and **Sync Firebase** before exit.
- **Vendor Damage Stock & Cash/Bank Settlement Audit Trail (`v1.2.3` – `v1.2.4`)**: Clearing unsold stock as **Damage** preserves damaged KG/boxes and reason in `pos_data.json` (schema `v9`), Vendor Labor Charges auto-link on settlement without double-deduction, and Cash vs. Bank settlement/other-charge tracking isolates physical **Cash in Hand** accurately.
- **Non-Stock Bills History Isolation & Cloud Sync (`v1.2.4` – `v1.2.5`)**: Standalone Non-Stock Bills are stored separately from official sales/stock records with date filtering, manual removal, and authenticated Firebase / Cross-Device Sync.
- Local secrets (`app_lock_pin`, `app_lock_enabled`, `license_key`, `usb_port_path`) are excluded from exported backups and preserved across restores.

### 3. Local Storage, OAuth & Cloud Isolation
- **Restricted File Permissions**: Local POS data is stored under `%USERPROFILE%\.fruit_wholesale_pos`. Sensitive `firebase_config.json` tokens are protected with owner-only **Windows NTFS ACLs** (`AclFileAttributeView`) / POSIX `0600` permissions.
- **Private Firebase Backups (`pos_accounts/{uid}`)**: Authenticated via Firebase Email/Password or Google OAuth 2.0 Loopback with PKCE (`http://127.0.0.1:8765/callback`, HTML-escaped callback pages to prevent reflected XSS) and isolated per UID via Firestore Security Rules.
- **Authenticated Cross-Device Sync (`pos_phone_sync/{phoneKey}`)**: Enforces Firebase Authentication and room-owner UID validation across Android & Windows devices.
- **Admin-Authorized Clear Shop Sales History (`pos_clear_requests/{deviceId}`)**: Restricted to Full Access accounts and requires explicit approval from the **POS License** admin app.
- **Secrets Hygiene**: `firebase_defaults.properties`, `firebase_config.json`, `google-services.json`, and `client_secret_*.json` are excluded from version control and injected only via CI secrets.

### 4. Workstation & Hardware Protections
- **Salted SHA-256 PIN App Lock (`Ctrl+L`)**: PINs are hashed with random salts (`sha256_pin:<salt>:<digest>`) and protected by a **5-attempt / 30-second lockout**.
- **USB Port Path Validation**: Direct thermal printer writes strictly allow only `COMn`, `LPTn`, `\\.\COMn`, `\\.\LPTn`, or `\\host\share` paths, preventing arbitrary file overwrites.
- **Hardened In-Place Auto-Updater (`v1.2.5`)**: Strictly verifies HTTPS GitHub release hosts, restricts downloads to `.exe`/`.jar` assets, and uses a permanent Windows Installer Upgrade UUID (`--win-upgrade-uuid`) for seamless in-place `.exe` upgrades without touching `%USERPROFILE%\.fruit_wholesale_pos`.
- **CSV & Branding Safety**: CSV exports guard against Excel formula injection (`=`, `+`, `-`, `@`), and restored branding images enforce extension allowlisting (`.png`, `.jpg`, `.jpeg`, `.webp`) and canonical path containment.
- **Official Releases**: Always download builds from:
  - Windows: `https://github.com/Kadiya99/Fruit-Wholesale-POS-Windows/releases`
  - Android: `https://github.com/Kadiya99/Fruit-Wholesale-POS/releases`
