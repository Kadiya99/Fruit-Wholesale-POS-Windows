# 🥭 Fruit Wholesale POS — Windows Desktop Edition (`v1.2.5`)

![Version](https://img.shields.io/badge/version-1.2.5-1B7F4B)
![Platform](https://img.shields.io/badge/platform-Windows%20EXE%20%7C%20JAR-0078D6)
![Java](https://img.shields.io/badge/Java-17%2B-ED8B00)
![Languages](https://img.shields.io/badge/UI-%E0%B7%83%E0%B7%92%E0%B6%82%E0%B7%84%E0%B6%BD%20%7C%20English-orange)
![License](https://img.shields.io/badge/license-Proprietary%20(All%20Rights%20Reserved)-red)

Self-contained, **zero-dependency** pure Java 17 desktop edition of **Fruit Wholesale POS (`v1.2.5`)** packaged as both a **native Windows `.exe`** (with seamless in-place upgrades and no Java installation required) and a portable **`.jar`**. Built with full **Sinhala & English** UI, **Simple & Classic POS Billing modes**, **USB RAW ESC/POS, Wi-Fi ESC/POS & Windows printing**, **Firebase Cloud Sync & Cross-Device Sync with Android POS**, and **asymmetric ECDSA P-256 offline licensing**.

---

## ✨ Key Features

- **Dashboard, Live Recent Bills & Multi-Target Exit Backup (`v1.2.5`)**: Clickable KPI cards with history popups, responsive auto-wrapping Quick Actions (with direct **Other Payments** & **Settle Credit** windows), sortable Recent Bills (`5 / 10 / 20 / Today's Full Bills`), automatic settled-credit reconciliation, automatic removal of returned bills, and **Exit Confirmation → Backup & Exit** opening a dedicated window with **Backup to Drive**, **Backup to Local**, and **Sync Firebase**.
- **POS Billing (`Simple Mode` & `Classic Mode`) & Returns**:
  - **3-Button Quick Bar (`v1.2.5`)**: **Other Payments** (**Vendors Labor Charge** [vendors with stocks only, auto-added to Vendor Settlement] & **Others**), **Non-Stock Bills** (with **History**, **Select Date**, Reprint & **Remove from History**), and **Settle Credit** (dedicated searchable window showing **only customers with an outstanding balance**).
  - **Simple Mode POS Billing (`v1.2.2` – `v1.2.5`)**: Switchable toggle in POS Billing featuring **Auto-Select Single Stock**, a **Select Batch** popup (**Vendor Tiles → Fruit Type Tiles**, auto-selecting when a vendor has 1 stock type), **Price By** defaulting to **Per KG**, an **Additional Charges** popup (Labor Fee, **Other Charge**, Discount), and a **Pay Now** popup with **4 Payment Mode Tiles** (`Cash`, `Bank` *[Full Access]*, `Credit`, `Partial`) + **Select Customer**.
  - **Quick Add Customer (`+ Add New`)**: Add either a **Temporary Customer** (for this bill only) or a **Permanent Customer** right inside POS Billing.
  - KG & Boxes/Crates billing, **Discount (Rs.)**, Additional Charges *(Full Access)*, **Cheque Credit 2-Bill Print** *(Full Access — Customer Copy + Shop Copy with Signature Space)*, optional **Previous Credit Balance on Bill**, and KG/Box Returns.
- **Desktop Notifications (`v1.2.2`)**:
  - Native Windows system-tray notification whenever a bill is released.
  - Startup reminder notification & alert dialog when a Full Access license is expiring within **≤ 3 days**.
- **Vendors, Stocks & Customers**:
  - Simplified click-to-view Vendors list with **Other Charges** (Cash deducts from Cash in Hand & adds to Other Payments; Bank logs as Bank Other Payment) whenever the vendor has stock, **Stock In** with interactive **Fruit Type Tiles + Quality Selection**, quick **+ Add Vendor** / **+ Add Fruit Type**, and smart `VendorName-MM/DD-NN` Batch IDs for **Vendor Stock** and **Purchased Stock** (`PUR-...`, 0% commission).
  - **Clear Stock (`Add as Damage` or `Remove`) & Damage Stock on Vendor Settlement (`v1.2.3`)**: Clear leftover stock as **Damage** (automatically itemized on the **Vendor Settlement Bill**) or **Remove** directly.
  - **Split, Editable & Cash/Bank Vendor Settlements (`v1.2.4`)** *(Full Access)*: Auto-includes unsettled **Vendors Labor Charges**, settles all/by-date/custom items with editable price/commission/qty, and lets you settle via **Cash** (auto-deducts from Cash in Hand & adds to Other Payments) or **Bank**.
  - **Customers & Old Credit History**: 3-tab customer ledger (**Old Credit** *[Full Access]*, **Credit Invoices**, **Payments** + Print History), `#OC-...` opening credit entries *(Full Access)*, and **Remove Customer** *(Full Access)*.
- **Reports & Excel CSV Export** *(Full Access)*:
  - **Daily Sales Report — Color-Coded Credit/Partial Status, Sold Items & Prices + Every Bill Printable (`v1.2.4`)**: In **Today's Sales Brief History**, Credit & Partial customer invoices highlight in **Red** if unpaid today and **Blue** if paid. Printing **Today's Sale** includes the itemized **Sold Items & Prices** breakdown. Click any `[PRINT]` row to open its full Print/Share Preview. Separates **Credit Given** into **Cash Credit** and **Cheque Credit** histories (with Cheque No), plus **Bank Sales**.
  - Commission Breakdown, Vendor Statement, Customer Outstanding, Purchased Stock History, and formula-safe **UTF-8 Excel CSV Export**.
- **Thermal Printing, Company Logo Share Header & Bill Font Size**:
  - Supports **USB RAW ESC/POS** (Print Spooler or validated `COMn`/`LPTn`/`\\host\share` port), **Wi-Fi TCP/IP (`9100`)**, and **Windows System Printers**.
  - **Share / Save PNG** and pure-Java **Share / Save PDF** use your color **Company Logo** as the receipt header, while the B&W **Thermal Print Header Image** *(Full Access only)* is used exclusively for printing.
  - **Interactive Test Print Preview & Bill Size**: Live **Bill Font Size (`80%–140%`)** and **Print Contrast (`0%–100%`)** sliders; app branding footer enabled by default (toggleable for Full Access).
- **Cloud Sync, Cross-Device Sync & Security**:
  - Pre-configured Firebase DB (`fruit-wholesale-pos`) via build-time secret `FIREBASE_API_KEY` (with optional custom `google-services.json` import), **Google Browser OAuth (PKCE)** & Email/Password sign-in, authenticated **Cross-Device Sync** with Android POS, and Android-compatible offline JSON backups with **Phone Number OR Firebase UID ownership verification** on restore.
  - **ECDSA P-256 (`FW3`) Offline Licensing** (100% compatible with **POS License** + automatic 7-day trial), **Admin-Authorized Clear Shop History** *(Full Access, requires POS License approval)*, salted SHA-256 PIN lock with 5-attempt 30s lockout, NTFS user-only ACLs on `firebase_config.json`, HTTPS-verified GitHub auto-updater, and customizable Dark / **AMOLED** themes *(Full Access)*.

---

## 🚀 Quick Run

- **Native Windows EXE (Recommended — No Java Required, Supports In-Place Updates):**
  Run `FruitWholesalePOS-1.2.5.exe` (installer) or extract `FruitWholesalePOS-v1.2.5-Windows-Portable-EXE.zip` and launch **`FruitWholesalePOS.exe`**.
- **Portable JAR (Requires Java 17+):**
  Double-click **`Run-POS.bat`** or run:
  ```powershell
  java -Dfile.encoding=UTF-8 -jar FruitWholesalePOS-v1.2.5.jar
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

---

## 📄 License & Policy

- **License**: Proprietary — All Rights Reserved. See [`LICENSE`](LICENSE).
- **Changelog**: See [`CHANGELOG.md`](CHANGELOG.md).
- **Security**: See [`SECURITY.md`](SECURITY.md).
- **Author & Commercial Licensing**: Harshana (`Kadiya99`) — `+94 75 075 0651`
