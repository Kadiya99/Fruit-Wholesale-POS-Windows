# 🥭 Fruit Wholesale POS — Windows Desktop Edition (`v1.2.1`)

![Version](https://img.shields.io/badge/version-1.2.1-1B7F4B)
![Platform](https://img.shields.io/badge/platform-Windows%20EXE%20%7C%20JAR-0078D6)
![Java](https://img.shields.io/badge/Java-17%2B-ED8B00)
![Languages](https://img.shields.io/badge/UI-%E0%B7%83%E0%B7%92%E0%B6%82%E0%B7%84%E0%B6%BD%20%7C%20English-orange)

Self-contained, **zero-dependency** pure Java 17 desktop edition of **Fruit Wholesale POS (`v1.2.1`)** packaged as both a **native Windows `.exe`** (no Java installation required) and a portable **`.jar`**. Built with full **Sinhala & English** UI, **USB RAW ESC/POS, Wi-Fi ESC/POS & Windows printing**, **Firebase Cloud Sync & Cross-Device Sync with Android POS**, and **asymmetric ECDSA P-256 offline licensing**.

---

## ✨ Key Features

- **Dashboard & Live Recent Bills**: Clickable KPI cards with history popups, customizable Quick Actions, sortable Recent Bills (`5 / 10 / 20 / Today's Full Bills`), automatic settled-credit reconciliation, and automatic removal of returned bills.
- **POS Billing & Returns**:
  - **2-Step Tile Stock Selection**: Clickable **Vendor Tiles → Fruit Type Tiles** (auto-selects automatically when a vendor has only one active stock type).
  - **Quick Add Customer (`+ Add New`)**: Add either a **Temporary Customer** (for this bill only) or a **Permanent Customer** right inside POS Billing.
  - KG & Boxes/Crates billing, **Discount (Rs.)**, Additional Charges *(Full Access)*, **Cash / Bank / Credit / Partial** modes, **Cheque Credit 2-Bill Print** (Customer Copy + Shop Copy with Signature Space), optional **Previous Credit Balance on Bill**, **Non-Stock Quick Bill**, inline **Other Payments** (with Today/All History) & **Settle Credit**, and KG/Box Returns.
- **Vendors, Stocks & Customers**:
  - Simplified click-to-view Vendors list, quick **+ Add Vendor** / **+ Add Fruit Type** in Stock In, smart `VendorName-MM/DD-NN` Batch IDs for **Vendor Stock** and **Purchased Stock** (`PUR-...`, 0% commission).
  - **Split & Editable Vendor Settlements** *(Full Access)*: Settle all stock, split by date, or pick custom items with editable price/commission/qty.
  - **Customers & Old Credit History**: 3-tab customer ledger (**Old Credit**, **Credit Invoices**, **Payments** + Print History), `#OC-...` opening credit entries, and **Remove Customer** *(Full Access)*.
- **Reports & Excel CSV Export** *(Full Access)*:
  - **Daily Sales Report**: Click any metric row for Brief History & thermal report printing — separates **Credit Given** into **Cash Credit** and **Cheque Credit** histories (with Cheque No), plus **Bank Sales**.
  - Commission Breakdown, Vendor Statement, Customer Outstanding, Purchased Stock History, and formula-safe **UTF-8 Excel CSV Export**.
- **Thermal Printing, PNG/PDF Export & Bill Font Size**:
  - Supports **USB RAW ESC/POS** (Print Spooler or validated `COMn`/`LPTn`/`\\host\share` port), **Wi-Fi TCP/IP (`9100`)**, and **Windows System Printers**.
  - Android-matching crisp Sinhala/English receipt renderer with **Share / Save PNG** and pure-Java **Share / Save PDF** on every bill preview.
  - **Interactive Test Print Preview & Bill Size**: Live **Bill Font Size (`80%–140%`)** and **Print Contrast (`0%–100%`)** sliders; app branding footer enabled by default (toggleable for Full Access).
- **Cloud Sync, Cross-Device Sync & Security**:
  - Pre-configured Firebase DB (`fruit-wholesale-pos`) via build-time secret `FIREBASE_API_KEY` (with optional custom `google-services.json` import), **Google Browser OAuth (PKCE)** & Email/Password sign-in, authenticated **Cross-Device Sync** with Android POS, and Android-compatible offline JSON backups.
  - **ECDSA P-256 (`FW3`) Offline Licensing** (100% compatible with **POS License v1.2.1** + automatic 7-day trial), **Admin-Authorized Clear Shop History** (requires POS License approval), salted SHA-256 PIN lock with 5-attempt 30s lockout, NTFS user-only ACLs on `firebase_config.json`, HTTPS-verified GitHub auto-updater, and customizable Dark / **AMOLED** themes *(Full Access)*.

---

## 🚀 Quick Run

- **Native Windows EXE (Recommended — No Java Required):**
  Run `FruitWholesalePOS-1.2.1.exe` (installer) or extract `FruitWholesalePOS-v1.2.1-Windows-Portable-EXE.zip` and launch **`FruitWholesalePOS.exe`**.
- **Portable JAR (Requires Java 17+):**
  Double-click **`Run-POS.bat`** or run:
  ```powershell
  java -Dfile.encoding=UTF-8 -jar FruitWholesalePOS-v1.2.1.jar
  ```

Data is stored locally in `%USERPROFILE%\.fruit_wholesale_pos\pos_data.json`.

---

## 🛠️ Build & Test From Source

### Windows (Builds JAR + Native `.exe` via `jpackage`)
```cmd
build.bat
```

### GitHub Actions CI ([`.github/workflows/build-jar.yml`](.github/workflows/build-jar.yml))
Set Repository Secret `FIREBASE_API_KEY` (Firebase Web/Browser API key) so CI bundles built-in Firebase support into the `.exe` and `.jar` artifacts without storing keys in Git.

See [`CHANGELOG.md`](CHANGELOG.md) for full version history and [`SECURITY.md`](SECURITY.md) for our security policy.
