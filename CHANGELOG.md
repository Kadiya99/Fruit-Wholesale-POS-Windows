# Changelog — Fruit Wholesale POS (Windows Desktop `.jar`)

All notable changes to **Fruit Wholesale POS (Windows Desktop Edition)** are documented in this file.

---

## [v1.2.5] — 2026-12-26

### ✨ New Features & Improvements
- **POS Billing — 3-Button Action Bar (`Other Payments` / `Non-Stock Bills` / `Settle Credit`)**:
  - Displays **Other Payments**, **Non-Stock Bills**, and **Settle Credit** cleanly in the POS Billing top bar with automatic multi-row wrapping.
- **Settle Credit — Dedicated Outstanding Customers Window**:
  - Clicking **Settle Credit** (in POS Billing or Dashboard Quick Actions) opens a searchable modal window displaying **only customers with an outstanding balance** along with inline Paid Amount, Notes, and Receipt Preview.
- **Exit Confirmation → Multi-Target Backup Window (`Backup to Drive` / `Backup to Local` / `Sync Firebase`)**:
  - Clicking **Backup & Exit** opens a dedicated **Backup Before Exit** window with **Backup to Drive** (auto-detects Google Drive Desktop folder or exports + opens Google Drive), **Backup to Local**, and **Sync Firebase** buttons.
- **Windows `.exe` Installer In-Place Update Fix (`--win-upgrade-uuid`)**:
  - Configured a permanent Windows Installer Upgrade UUID in `jpackage` so updating via future `.exe` installers upgrades seamlessly in-place instead of reporting *"folder already exists"* (while keeping `%USERPROFILE%\.fruit_wholesale_pos` shop data safe).

### 🐛 UI & Cloud Sync Fixes
- **Fixed Dashboard Quick Actions Misalignment / Clipping**: Replaced standard `FlowLayout` with a custom width-aware `WrapLayout` inside `BorderLayout` so all Quick Action rows align cleanly and never clip.
- **Fixed Dashboard Recent Bills Header Overlap**: Separated the `Recent Bills` title above the filter/search controls so `"Today Full"` never overlaps the title.
- **Fixed Customers Tab Tip Overlapping Footer Buttons**: Stacked the double-click Tip cleanly above the wrapped action buttons (`Edit`, `Remove`, `+ Add Old Credit`, `Credit Ledger`, `Settle Credit`).
- **Eliminated Missing-Glyph Boxes (`□`)**: Replaced unsupported Unicode glyphs (`★`, `●`, `↑`, `↓`, `▾`, `✓`, `⚡`) with crisp vector dropdown arrows and universal labels across Windows dark/light/AMOLED themes.
- **Non-Stock Bills Cloud Sync**: Added `non_stock_bills` to `FirebaseSyncService.TABLES` so Non-Stock Bills History syncs across Firebase & Cross-Device Sync.
- **Updated `SECURITY.md` & `README.md`** to `v1.2.5`.

---

## [v1.2.4] — 2026-12-22

### ✨ New Features & Improvements
- **POS Billing — Replace "Settle Credit" with "Non-Stock Bills" + Non-Stock Bills History**:
  - Replaced **Settle Credit** in POS Billing with **Non-Stock Bills**.
  - Added **Non-Stock Bills History** (stored separately from sales/stock/invoices) with **Select Date** filtering, **Preview / Reprint**, and **Remove from History**.
- **Stock In — Fruit Type Tiles & Quality Selection**:
  - Upgraded **Stock In** to show interactive **Fruit Type Tiles** (with search & `+ Add Fruit Type`) and a **Quality Selection** row (`Standard`, `Grade A`, `Grade B`, `Grade C`, `Ripe`, `Raw`) underneath; quality tags show on Stocks rows.
- **Vendors — Vendor "Other Charges"**:
  - Whenever a selected vendor has stock, an **Other Charges** button (with Note & **Cash / Bank** selection) appears: **Cash** deducts from **Cash in Hand** and adds to **Other Payments**; **Bank** logs as a Bank Other Payment.
- **Other Payments — `Vendors Labor Charge` vs `Others`**:
  - Added **`Vendors Labor Charge`** (lists only vendors who have stocks and auto-loads into their next **Vendor Settlement**) vs **`Others`** in **Other Payments**, with **Cash / Bank** support.
- **Vendor Settlement — `Cash` or `Bank` Settlement Option**:
  - Added **Cash** vs **Bank** payment option in **Vendor Settlement**: **Cash** automatically deducts from **Cash in Hand** and records in **Other Payments**; **Bank** settles without touching Cash in Hand.
- **Reports → Today's Sales Brief History — Red/Blue Credit & Partial Status**:
  - Invoices for **Credit** and **Partial** customers display in **Red** when unpaid today and in **Blue** when paid.

### 🔐 Security & Documentation
- Updated `SECURITY.md`, `README.md`, `build.bat`, and GitHub Actions workflow to `v1.2.4`.

---

## [v1.2.3] — 2026-12-19

### ✨ New Features & Improvements
- **Clear Stock (`Add as Damage` or `Remove`) & Damage Stock on Vendor Settlement**:
  - Replaced "Close Selected Lot" in **Vendors → Stocks** with **Clear Stock (Damage / Remove)** allowing leftover stock to be recorded as **Damage** (with optional reason) or **Removed**.
  - Unsettled Vendor **Damage Stock** is automatically attached on settlement and printed in a dedicated **DAMAGE STOCK / නාස්ති තොග** section on the **Vendor Settlement Bill**.
- **Today's Sale Report Print — Sold Items & Prices**:
  - Printing **Today's Sale** in **Reports** (as well as Daily Sales Brief History) now includes an itemized **Sold Items & Prices** breakdown.
- **Rename Transport Charge → Other Charge**:
  - Renamed **Transport Charge / ප්‍රවාහන ගාස්තු** to **Other Charge / වෙනත් ගාස්තු** across POS Billing and printed receipts.
- **Auto-Select Single Active Stock in POS Billing**:
  - When only **1** active stock batch exists, POS Billing automatically selects it.
- **Exit Confirmation with Backup Before Exit**:
  - Closing the desktop window now shows an **Exit Confirmation** dialog with **Backup Before Exit** (saves a timestamped JSON backup before exiting), **Exit**, and **Cancel**.

### 🐛 Navigation Fixes
- **Fixed "Other Payments" Quick Action Redirect**:
  - Clicking **Other Payments** in Dashboard Quick Actions now opens the **Other Payments** dialog directly instead of only switching to POS Billing.

### 🔐 Security & Documentation
- Updated `SECURITY.md`, `README.md`, `build.bat`, and GitHub Actions workflow to `v1.2.3`.

---

## [v1.2.2] — 2026-12-17

### ✨ New Features & Improvements
- **Simple Mode POS Billing (`Simple Mode` / `Classic` toggle in POS Billing)**:
  - Click **Select Batch** to open a clean **Vendor Tiles → Fruit Type Tiles** popup (auto-selects when a vendor has only 1 stock type).
  - **Price By (`Per KG` / `Per Box`)** defaults to **Per KG** automatically.
  - **Additional Charges popup box** for Labor Fee (Pro), Transport Fee (Pro), and Discount.
  - **Pay Now popup box** featuring **4 Payment Mode Tiles** (`Cash`, `Bank` [Pro], `Credit` [+ Cheque if Pro], `Partial`), **Select Customer** (with Search, `+ Add New` Temporary/Permanent & optional Previous Balance), Paid Amount, Notes, Save & Preview / Save & Print.
- **Desktop Notifications (Bill Release & 3-Day License Expiry Reminder)**:
  - Native Windows system-tray notifications fire when a bill is released and remind Full Access users on startup (tray alert + warning dialog) when their license expires within **≤ 3 days**.
- **Other Payments — Print From History Only**:
  - Recording an **Other Payment** saves cleanly without auto-opening the print preview; open **Other Payments History** (click **Print** or double-click a row) to preview/print vouchers.
- **Reports — Every Bill Opens Print Output**:
  - Every bill, credit payment, return, other payment, and past vendor settlement inside Reports Brief History is now directly clickable (`[PRINT]`) to open its full Print/Share Preview (including both Customer Copy & Shop Signature Copy for Cheque bills).
- **Company Logo Header for Shared Bills / B&W Header for Printing Only**:
  - **Share / Save PNG** and **Share / Save PDF** now render the color **Company Logo** as the receipt header, while the B&W **Thermal Print Header Image** is used exclusively for printing (Full Access only).

### 🔐 Security & Full Access Enforcement
- **Offline Backup Ownership Check (Phone Number OR Firebase UID)**:
  - Exported offline JSON backups embed normalized **Phone Number** and **Firebase Auth UID** (100% compatible with Android `v1.2.2`). Restoring an offline JSON backup checks both and restores **only if at least one matches** the active account.
- **Full Access Gating**:
  - Restricted **Old Credit History**, **Cheque Payments**, **Clear Shop Sale History**, and **Thermal Print Header Image** to **Full Access** users across both UI and `DataStore` / `ReceiptPrinter`.
- **Updated `SECURITY.md`**: Documented `v1.2.2` security architecture and controls.

---

## [v1.2.1] — 2026-12-16

### ✨ New Features & Improvements
- **Admin-Authorized Clear Shop Sales History (Settings + POS License Approval)**:
  - Added **Clear Shop Sales History** in Settings — sends an approval request to **POS License** (triggering an admin notification alert) and only allows clearing once approved by Admin. Preserves Vendors, Customers, Fruit Catalog, Settings & License.
- **2 Bill Share / Save Methods (PNG & PDF)**:
  - Receipt preview dialogs now support both **Share / Save PNG** and pure-Java **Share / Save PDF** alongside Print.
- **Live Bill Font Size Slider in Test Print Preview**:
  - Upgraded **Test Print Preview & Bill Size** dialog with live **Bill Font Size (80% – 140%)** and **Print Contrast (0% – 100%)** sliders that re-render live and apply to all printed receipts.
- **App Branding Enabled by Default**:
  - App branding footer enabled by default (`showBrandingFooter = true`, toggleable for Full Access users).
- **Separate Cash Credit & Cheque Credit History in Daily Sales Reports**:
  - Daily Sales Report splits **Credit Given** into **Cash Credit** and **Cheque Credit** rows, separate brief histories (with Cheque No), and separate breakdown lines in printed reports.
- **POS Billing Tile-Based Vendor → Fruit Selector (Auto-Select)**:
  - Upgraded POS Billing stock selection to visual 2-step **Vendor Tiles → Fruit Type Tiles**; if a vendor has only one active stock type, it is automatically selected immediately.
- **Quick Add New Customer in POS Billing (Temporary or Permanent)**:
  - Added **+ Add New** next to the Customer selector in POS Billing supporting **Temporary Customer (This Bill Only)** and **Permanent Customer (Save to Customers)**.
- **Remove Customer Option (Full Access Only)**:
  - Added a Full Access **Remove** customer button in the Customers panel (detaches past bills so historical reports stay intact).

---

## [v1.2.0] — 2026-12-16

### 🔐 Major Security Hardening
- **Asymmetric ECDSA P-256 Offline License Keys (`FW3`)**:
  - Upgraded `LicenseEngine` to verify **ECDSA P-256** (`SHA256withECDSAinP1363Format`) `FW3` keys using only the embedded public key (100% cross-compatible with `POS License` & Android POS).
  - Auto-trials now use `TRIAL-YYYYMMDD-...` keys strictly capped to ≤ 7 days, with backward compatibility for active v1/v2 keys through `2027-12-16`.
- **Authenticated Cross-Device Sync & Hardened Firestore Rules**:
  - Cross-Device Sync now requires Firebase sign-in, sends `Authorization: Bearer <idToken>` on every request, and binds rooms to `owner_uid` so no other account can access or overwrite your shop data.
- **Salted SHA-256 App Lock PINs, Lockout & Backup Exclusion**:
  - 4-digit App Lock PINs are stored as salted SHA-256 hashes (auto-migrating legacy plaintext PINs on unlock), stripped from all exported backups, and protected by a **30-second cooldown after 5 wrong attempts**.
- **Updater, USB Port, OAuth, Token ACL, Image & CSV Hardening**:
  - Auto-updater enforces HTTPS GitHub download hosts, sanitizes filenames, verifies path containment, and blocks unsafe batch shell metacharacters before generating `.bat` restart scripts.
  - Restricted direct USB raw port writes strictly to `COMn`, `LPTn`, `\\.\COMn`, `\\.\LPTn`, or `\\host\share` and stripped `usb_port_path` from backups.
  - HTML-escaped local OAuth callback responses to prevent reflected HTML/XSS.
  - Restricted `firebase_config.json` permissions to the current Windows user (NTFS ACL / POSIX `0600`).
  - Whitelisted branding image extensions strictly to `.png`, `.jpg`, `.jpeg`, and `.webp`.
  - Neutralized CSV formula injection (`=`, `+`, `-`, `@`, `\t`, `\r`) in exported Excel reports.
  - Moved built-in `FIREBASE_API_KEY` out of source code into build-time `firebase_defaults.properties` (GitHub Secret).

### ✨ New Features & Improvements
- **Today's Payments Filter in Other Payments History**: Added a **Today / All** toggle in Other Payments History with live filtered totals.
- **CI/CD Upgrade**: Upgraded GitHub Actions workflow to Node 24 (`actions/checkout@v6`, `actions/setup-java@v5`, `actions/upload-artifact@v6`).

---

## [v1.1.6] — 2026-12-15

### ✨ New Features & Improvements
- **Built-in Firebase DB Pre-Configured (No Manual `google-services.json` Import Needed)**:
  - Pre-configured Windows POS with the active Firebase database (`fruit-wholesale-pos`) out of the box — ready for Firebase Sign-In, Cloud Sync, and Cross-Device Sync immediately without importing `google-services.json` manually (custom override & reset remain available in Settings).
- **Cheque Payment Option under Credit Billing (2-Bill Print + Shop Copy Signature Space)**:
  - When **Credit** payment is selected in POS Billing, check **Cheque Payment** (plus optional Cheque No / Bank).
  - Automatically prints/previews **2 bills**: **Customer Copy** and **Shop Copy** (with a dedicated **Customer Signature** space between the end of the bill and the receipt footer).
- **Old Credit History in Customers & Credit Log**:
  - Added **Old Credit History** button and **+ Add Old Credit** dialog (`#OC-1001` with amount, date, and notes), plus an upgraded 3-tab customer ledger (**Old Credit**, **Credit Invoices**, **Payments**) with **Print History**.
- **Optional Customer Credit Balance on Bill**:
  - When a customer with an outstanding balance is selected in POS Billing, check **"Include Old Credit on Bill"** (optional) to print **Previous Credit Balance** and **Total Outstanding Balance** directly on the bill.

### 🐛 Bug Fixes & Code Audit Improvements
- **Cross-Device Sync Coverage**: Adding/editing customers, updating/closing stock batches, and recording Old Credit entries now automatically trigger Cross-Device Sync pushes and include `old_credit_entries` in JSON/Firebase backups.

---

## [v1.1.5] — 2026-12-14

### ✨ New Features & Improvements
- **Split Vendor Bill in Vendor Settlement**:
  - Split any vendor settlement by **All Unsettled Stock**, **Stock Date**, or **Custom Stock Selection** checkboxes, leaving unselected items unsettled for a separate bill (compatible with **Keep Current / Edit**).
- **Non-Stock Bill Print Option**:
  - Added **Non-Stock Quick Bill** dialog (from POS Billing & Dashboard Quick Actions) with editable **Item Name**, **Quantity**, **Price**, and **Box Count** rows — prints directly with **no invoice number** and zero impact on stock or sales records.
- **Bank Payment Mode & Bank Details (Full Access Only)**:
  - Added **Bank** payment mode in POS Billing (Full Access only), **Bank Sales** row & brief history in Daily Sales Reports, and **Bank Details** settings (`Bank Name`, `Account Holder`, `Account Number`, `Branch`, `Always Print on Bills`).
- **First-Launch User Agreement Dialog**:
  - Added mandatory **User Agreement & Terms of Use** confirmation dialog on first launch, plus a **User Agreement** viewer button in Settings.
- **Recent Bills: Today's Full Bills Mode**:
  - Added a one-click **Today Full** toggle in Dashboard Recent Bills and a **Today's Full Bills** option in Settings (`5 / 10 / 20 / Today's Full Bills`).
- **Smart Batch ID Format (`VendorName-MM/DD-NN`)**:
  - Stock In auto-generates Batch IDs as `VendorName-MM/DD-NN` (e.g., `UG-12/14-03`) and auto-updates when switching or adding a Vendor.
- **Expanded Quick Actions Edit Mode**:
  - Expanded customizable Dashboard Quick Actions in Settings to 12 options (adding **Non-Stock Bill**, **Other Payments**, **Add Vendor**, **Add Customer**, **Settings**, and **Sync Now**).
- **Receipt Footer Rules (Free Tier vs Full Access)**:
  - Custom receipt footer is now strictly **Full Access only**; **Free Tier** bills always print `Fruit Wholesale POS by Harshana` / `Contact +94750750651`. **Full Access** users can toggle this branding footer on/off in Settings.
- **Complex v2 Offline License Keys**:
  - Upgraded `LicenseEngine` to high-entropy **v2 keys** (`FW2-YYYYMMDD-XXXX-XXXX-XXXX-XXXX-CC`) with full backward compatibility for existing v1 keys.

### 🐛 Bug Fixes
- **Same-Day Credit Settlement Accounting**: Credit given and settled on the same day now moves automatically from **Credit Given** into **Cash Sales** without double-counting **Cash in Hand**.
- **2nd Phone Number Cross-Device Sync Fix**: Shop profile changes (including multiple phone numbers, bank details, and footers) now sync reliably between Android and Windows via Cross-Device Sync.
- **GitHub Patch Update Checker Fix**: Switched updater from `/releases/latest` to `/releases?per_page=15` with `Cache-Control: no-cache` so patch releases (e.g. `v1.1.4_patch_02` → `v1.1.4_patch_03` → `v1.1.5`) are always detected.

---

## [v1.1.4_patch_02] — 2026-12-13

### ✨ New Features & Improvements
- **Native Windows `.exe` Application & Installer**:
  - Packaged as a native Windows **`FruitWholesalePOS.exe`** (via `jpackage` with embedded runtime — no separate Java installation required) with the new multi-resolution **Fruit POS** `.ico` logo, plus GitHub Actions automatic `.exe` installer build.
- **New Official App Logo**:
  - Applied the new **Fruit POS Wholesale System** logo to the Windows `.exe` icon, window titlebar/taskbar icon, and sidebar default branding.
- **Android-Style Thermal Bill Layout on Windows**:
  - Upgraded `ReceiptPrinter` to match the Android POS bill design pixel-for-pixel: crisp **4-column tabular item layout** (`Item | Qty | Price | Total`) with word-wrapping, double-line top/bottom dividers, dashed section dividers, bold centered customer name, styled footer, and full itemized Vendor Settlement receipts.
- **Vendor Settlement Editing (`Keep Current` or `Edit`)**:
  - Choose **Keep Current** or **Edit** during Vendor Settlement to modify **Stock (Kg/Boxes)**, **Stock Price (Rs.)**, and **Commission (Rs.)** with live recalculation.
- **Clickable Dashboard Tiles (Brief History & Print)**:
  - Click **Today's Sales**, **Today's Commission**, **Cash in Hand**, or **Total Outstanding** tiles on the Dashboard to view and print their detailed history.
- **Vendor Settlement Quick Action + Quick Actions Edit Mode**:
  - Added **Vendor Settlement** button to Dashboard Quick Actions and a **Quick Actions Edit Mode** section in **Settings**.
- **GitHub Releases Link in Check for Updates**:
  - Added an **Open GitHub Releases** button directly inside **Check for Updates** (and `.exe` update download support).
- **Themes Exclusive to Full Access**:
  - All Theme options (**Day / Dark / AMOLED**, **Theme Colors**, and **Button Shapes**) are now strictly restricted to **Full Access** users.
- **Security Policy (`SECURITY.md`)**:
  - Added official `SECURITY.md` documenting supported versions, responsible vulnerability reporting, offline storage, Firebase OAuth/PKCE isolation, and workstation PIN protection.

---

## [v1.1.4_patch_01] — 2026-12-13

### ✨ New Features
- **Cross-Device Sync (Same Phone Number — 2 Android, 2 Windows, or Android + Windows)**:
  - Added **Cross-Device Sync** in **Settings → Online Backups & Cloud Sync** (Full Access).
  - Devices signed in with the **same phone number** automatically sync their complete POS database across Android and Windows via Firebase (`pos_phone_sync/{phone}`).
  - First device becomes the **Main Device** automatically; linking another device pulls the Main Device's database automatically while preserving its own local USB/Wi-Fi printer and theme settings.
  - Added **Set as Main Device** and **Sync Devices Now** buttons in Settings, plus automatic 30-second background polling for changes from other linked devices.
- **AMOLED Pure Black Theme**:
  - Added **AMOLED (Pure Black)** theme mode in **Settings → Appearance** and the top-bar theme toggle (**Day → Dark → AMOLED**) with `#000000` backgrounds and crisp high-contrast dark surfaces.

### 🐛 Bug Fixes & Code Audit
- Fixed `AppUpdateService.compareVersions` to accurately parse `_patch_XX` version tags (`1.1.4 < 1.1.4_patch_01 < 1.1.5`).
- Unified top-bar secondary button styling through `UiTheme.secondaryFill/Hover` so AMOLED colors stay consistent across every screen.
- Preserved local device license, Main Device role, and printer configuration during cross-device pulls.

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
