# Changelog — Fruit Wholesale POS (Windows Desktop `.jar`)

All notable changes to **Fruit Wholesale POS (Windows Desktop Edition)** are documented in this file.

---

## [v1.1.4] — 2026-12-13

### ✨ New Features & UI Improvements
- **Custom Themes (Theme Colors & Button Shapes)**:
  - Choose from 8 built-in theme color presets or pick any custom color via the **Custom Color** picker in **Settings** to dynamically theme the sidebar, buttons, highlights, and tables.
  - Customize **Button Shape** across the desktop app (**Square 2px**, **Soft 10px**, **Rounded 16px**, **Pill 24px**).
- **Recent Bills Sorting, Display Limit & Localized Walk-in Name**:
  - Sort **Recent Bills** by **Date**, **Name**, or **Invoice Number** in **Ascending / Descending** order.
  - Shows up to **5** Recent Bills by default; adjust to **5**, **10**, or **20** in **Settings**.
  - Walk-in Customer bills automatically render in your currently active language (`සාමාන්‍ය ගැනුම්කරු` / `Walk-in Customer`).
- **Renamed "Labor Payment" to "Other Payments"**:
  - Updated labels across POS Billing, History, Reports, CSV export, and Receipts to **Other Payments** (`වෙනත් ගෙවීම්`) while preserving full backup compatibility.
- **Configurable Automatic Firebase Sync by Bill Count**:
  - Automatically syncs to Firebase after issuing bills based on your configured interval in **Settings** (**Every 1, 3, 5, or Custom** bills).
- **Inline "Add Vendor" & "Add Fruit Type" Inside Stock In**:
  - Inside **Vendors → Stock In** (on **both** *Vendor Stock* and *Purchased Stock*), click **+ Add Vendor** or **+ Add Fruit Type** to create and auto-select without leaving Stock In.

---

## [v1.1.3] — 2026-12-11

### ✨ New Features
- **Firebase Cloud License Sync & Auto-Restore on Reinstall**:
  - Saves active license keys to Firebase Firestore (`pos_licenses/{deviceId}`) and registers new Free Tier users as **Pending** so they appear immediately in **POS License**.
  - On reinstall or reopen, entering your phone number and clicking **Continue** automatically checks Firebase, verifies your license, and unlocks **Full Access** straight into the app.
- **Automatic Update Check & One-Click JAR Installer**:
  - Automatically checks GitHub Releases on startup and adds a **Check for Updates** button in the left sidebar with release notes, live download progress, and automatic `.jar` install & relaunch.

---

## [v1.1.2] — 2026-12-11 (Initial Windows Desktop Release)

### ✨ Core Desktop Release (Full Feature Parity with Android POS v1.1.2)
- **Zero-Dependency Executable `.jar`**:
  - Runs on any Windows PC with Java 17+ via `FruitWholesalePOS-v1.1.2.jar` or double-clicking `Run-POS.bat`.
  - Uses an **Android-compatible offline JSON backup/restore format**, allowing seamless data transfer between Android and Windows POS.
- **USB Thermal Printing (RAW ESC/POS & Virtual COM Port)**:
  - Added **`USB Thermal Printer (RAW ESC/POS)`** mode alongside **Wi-Fi ESC/POS (TCP/IP)** and **Windows System Printer (GDI)**.
  - Streams raw `GS v 0` monochrome raster bytes + paper feed + auto-cut directly through the Windows USB Print Spooler (`DocFlavor.BYTE_ARRAY.AUTOSENSE`) for crisp 58mm/80mm Sinhala & English receipts with no A4 page clipping.
  - Supports direct USB Virtual COM ports (e.g., `COM3` or `\\localhost\POS80`) and a **Refresh** button to detect newly connected USB printers.
- **Modern Commercial Desktop UI & Full Day / Night Mode**:
  - Custom anti-aliased rounded buttons, elevated KPI cards with colored accent stripes, pill status badges, zebra-striped tables, and full dark/light mode across every screen and dialog.
  - **232px Left Sidebar Navigation Rail** displaying your customizable **Company Logo** (configurable in Settings), shop name, clickable `Full Access / Free Tier` badge, and live clock header.
  - **Global Keyboard Shortcuts**: `F1`–`F6` switch screens, `Ctrl+L` locks the app, and `Enter` on unit price adds directly to the POS cart.
- **POS Billing, Vendors, Stocks & Customers**:
  - **Purchased Stock** & **Vendor Stock** selection on Stock In, **Stocks** tab with filter pills, and **POS Discount** support.
  - Inline **Labor Payment** (with **History**) and **Settle Credit** directly inside POS Billing, plus live **Customer Search** and **Grand Total** summary banner.
  - Live **Search Recent Bills** on Dashboard (auto-updates on credit settlement and removes returned bills).
  - Simplified **Vendors** list (click vendor name to reveal details & actions) and **Customers** credit ledger with KPI summary banner.
- **Reports & Excel CSV Export**:
  - **Daily Sales Report** (click any metric for **Brief History** + thermal **Print Report**), **Commission**, simplified **Vendor Statement** (click for Brief History), **Customer Outstanding**, and **Purchased History**.
  - **One-click `Export CSV (Excel)`** button exports the active report tab with a UTF-8 BOM so Sinhala and English open cleanly in Microsoft Excel.
- **Google Firebase Cloud Backup & Auto-Sync (Full Access)**:
  - Pure-Java Firestore REST v1 backup & restore (`pos_accounts/{uid}`), 100% schema-compatible with **Android POS v1.1.2** and `firestore.rules`.
  - Supports **one-click `google-services.json` import**, **Email & Password Sign-In / Create Account**, **Google Sign-In via System Browser (OAuth 2.0 + PKCE)** for cross-device Android ↔ Windows sync, and debounced **Auto-Sync**.
- **Offline Licensing, PIN Lock & Diagnostics**:
  - **Phone Sign-In & 365-Day Offline SHA-256 License Verification** (compatible with the companion **POS License v1.0.0** app and SMS activation via `+94750750651`).
  - Full **Free Tier** vs. **Full Access** gating, optional 4-digit **PIN App Lock**, and built-in **Logs & Diagnostics** dialog with live level counters (`All / Errors / Warnings / Info`) and `.txt` export.
